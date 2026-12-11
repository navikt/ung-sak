package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.event.Event;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.søknad.JsonUtils;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.PapirsøknadMottattEvent;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingDokumentMottattEvent;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingStatusEvent;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class PapirinnsendingOppgaveObserverTest {
    private static final JournalpostId ORIGINAL = new JournalpostId("123456");
    private static final JournalpostId STRUKTURERT = new JournalpostId("987654");
    private static final AktørId AKTØR = new AktørId("1234567890123");
    private static final LocalDateTime MOTTATT = LocalDateTime.of(2026, 4, 20, 10, 0);
    private final AktivitetspengerPapirsøknadRepository repository = mock(AktivitetspengerPapirsøknadRepository.class);
    @SuppressWarnings("unchecked")
    private final Event<PapirinnsendingStatusEvent> events = mock(Event.class);
    private final PapirinnsendingOppgaveObserver observer = new PapirinnsendingOppgaveObserver(repository, events);

    @Test
    void skal_opprette_aapen_oppgave_uten_sak_og_ikke_duplisere_ved_ny_journalhendelse() {
        var original = original();
        observer.mottattOriginal(new PapirsøknadMottattEvent(original));

        var captor = ArgumentCaptor.forClass(AktivitetspengerPapirsøknad.class);
        verify(repository).lagre(captor.capture());
        var r = captor.getValue();
        assertThat(r.getFagsakId()).isNull();
        assertThat(r.getStartdato()).isNull();
        assertThat(r.getAktørId()).isEqualTo(AKTØR);
        assertThat(r.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        assertThat(r.getStatus()).isEqualTo(
            no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus.VENTER_PÅ_JOURNALFØRING);
        verify(events).fire(new PapirinnsendingStatusEvent(r, Hendelse.OPPRETTET));

        when(repository.finn(ORIGINAL)).thenReturn(Optional.of(r));
        observer.mottattOriginal(new PapirsøknadMottattEvent(original));

        verify(repository, times(1)).lagre(any());
        verifyNoMoreInteractions(events);
    }

    @Test
    void skal_lukke_først_ved_mottak_og_bare_publisere_lukking_en_gang() {
        var r = arkivert();
        assertThat(r.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        when(repository.finnSøknadId(r.getId().toString())).thenReturn(Optional.of(r));
        var event = mottatt(r, 10L);

        observer.mottattStrukturert(event);
        observer.mottattStrukturert(event);

        assertThat(r.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
        verify(events).fire(new PapirinnsendingStatusEvent(r, Hendelse.LUKKET));
        verify(repository, times(1)).lagre(r);
    }

    @Test
    void skal_ikke_lukke_ved_mottak_på_feil_sak() {
        var r = arkivert();
        when(repository.finnSøknadId(r.getId().toString())).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> observer.mottattStrukturert(mottatt(r, 20L)))
            .isInstanceOf(IllegalStateException.class);
        assertThat(r.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        verifyNoInteractions(events);
    }

    private static AktivitetspengerPapirsøknad arkivert() {
        var r = new AktivitetspengerPapirsøknad(AKTØR, ORIGINAL, MOTTATT);
        r.knyttTilSak(10L, LocalDate.of(2026, 5, 1));
        r.journalført();
        r.sendInn("{}", MOTTATT.plusDays(5));
        r.arkivert(STRUKTURERT);
        return r;
    }

    private static PapirinnsendingDokumentMottattEvent mottatt(AktivitetspengerPapirsøknad r, Long fagsakId) {
        var søknad = PapirsøknadMapper.map(r, PersonIdent.fra("14430175875"),
            AktivitetspengerPapirsøknadTjenesteTest.opplysninger());
        return new PapirinnsendingDokumentMottattEvent(fagsakId, STRUKTURERT, JsonUtils.toString(søknad));
    }

    private static JournalpostInfo original() {
        var info = new JournalpostInfo();
        info.setJournalpostId(ORIGINAL.getVerdi());
        info.setIdent(AKTØR);
        info.setType("I");
        info.setTema(Tema.AVP);
        info.setKanal(Kanal.SKAN_IM);
        info.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        info.setJournalstatus(Journalstatus.MOTTATT);
        info.setMottattTidspunkt(MOTTATT);
        return info;
    }
}
