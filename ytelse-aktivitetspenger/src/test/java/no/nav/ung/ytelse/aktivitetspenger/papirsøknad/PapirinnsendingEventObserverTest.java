package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.søknad.JsonUtils;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingStatusEvent;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PapirinnsendingEventObserverTest {
    @Test
    void skal_lagre_uforanderlige_eventer_med_stabil_nøkkel_og_stigende_versjon_uten_fagsakevent() {
        var tasks = mock(ProsessTaskTjeneste.class);
        var fagsaker = mock(FagsakRepository.class);
        var observer = new PapirinnsendingEventObserver(tasks, fagsaker);
        var r = new AktivitetspengerPapirsøknad(new AktørId("1234567890123"), new JournalpostId("123456"),
            LocalDateTime.of(2026, 4, 20, 10, 0));
        var opprettet = r.getOpprettetTidspunkt();

        observer.statusEndret(new PapirinnsendingStatusEvent(r, Hendelse.OPPRETTET));
        r.knyttTilSak(10L, LocalDate.of(2026, 5, 1));
        var sak = mock(Fagsak.class);
        when(sak.getSaksnummer()).thenReturn(new Saksnummer("12345"));
        when(fagsaker.finnEksaktFagsak(10L)).thenReturn(sak);
        observer.statusEndret(new PapirinnsendingStatusEvent(r, Hendelse.OPPDATERT));
        r.journalført();
        r.sendInn("{}", LocalDateTime.of(2026, 4, 25, 10, 0));
        r.arkivert(new JournalpostId("987654"));
        r.lukkOppgave();
        observer.statusEndret(new PapirinnsendingStatusEvent(r, Hendelse.LUKKET));

        var captor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(tasks, times(3)).lagre(captor.capture());
        var første = captor.getAllValues().getFirst();
        var andre = captor.getAllValues().get(1);
        var dto = JsonUtils.fromString(første.getPayloadAsString(), UngSakPapirinnsendingEventDto.class);
        var oppdatert = JsonUtils.fromString(andre.getPayloadAsString(), UngSakPapirinnsendingEventDto.class);
        assertThat(dto.eksternId()).isEqualTo(r.getId());
        assertThat(dto.saksnummer()).isNull();
        assertThat(dto.aktørId()).isEqualTo("1234567890123");
        assertThat(dto.status()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        assertThat(dto.ventestatus().påVent()).isFalse();
        assertThat(dto.opprettet()).isEqualTo(opprettet);
        assertThat(dto.versjon()).isEqualTo(1);
        assertThat(oppdatert.versjon()).isEqualTo(2);
        assertThat(oppdatert.saksnummer()).isEqualTo("12345");
        assertThat(oppdatert.opprettet()).isEqualTo(opprettet);
        assertThat(første.getGruppe()).isEqualTo(andre.getGruppe());
        assertThat(første.getSekvens()).isLessThan(andre.getSekvens());
        assertThat(første.getPropertyValue(PubliserPapirinnsendingEventTask.EKSTERN_ID)).isEqualTo(r.getId().toString());
        assertThat(dto.toString()).doesNotContain("1234567890123");
        var lukket = JsonUtils.fromString(captor.getAllValues().getLast().getPayloadAsString(),
            UngSakPapirinnsendingEventDto.class);
        assertThat(lukket.status()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
        assertThat(lukket.eventHendelse()).isEqualTo(Hendelse.LUKKET);
        assertThat(lukket.versjon()).isEqualTo(3);
        assertThat(lukket.eksternId()).isEqualTo(dto.eksternId());
        assertThat(lukket.opprettet()).isEqualTo(dto.opprettet());
    }
}
