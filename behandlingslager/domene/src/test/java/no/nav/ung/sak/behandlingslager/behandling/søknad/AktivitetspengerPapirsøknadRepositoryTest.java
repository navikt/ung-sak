package no.nav.ung.sak.behandlingslager.behandling.søknad;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class AktivitetspengerPapirsøknadRepositoryTest {

    @Inject
    private EntityManager entityManager;

    @Test
    void skal_lagre_oppgave_uten_sak_og_beholde_id_og_opprettet_ved_sakstilknytning() {
        var repository = new AktivitetspengerPapirsøknadRepository(entityManager);
        var original = new JournalpostId("654321");
        var aktør = AktørId.dummy();
        var oppgave = new AktivitetspengerPapirsøknad(aktør, original, LocalDateTime.of(2026, 4, 20, 10, 0));
        var id = oppgave.getId();
        assertThat(oppgave.getOpprettetTidspunkt()).isNull();
        oppgave.nesteEventVersjon();
        repository.lagre(oppgave);
        entityManager.clear();

        var lagret = repository.finnSøknadId(id.toString()).orElseThrow();
        assertThat(lagret.getFagsakId()).isNull();
        assertThat(lagret.getStartdato()).isNull();
        assertThat(lagret.getAktørId()).isEqualTo(aktør);
        assertThat(lagret.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.AAPEN);
        var opprettet = lagret.getOpprettetTidspunkt();
        assertThat(opprettet).isNotNull();
        assertThat(lagret.nesteEventVersjon()).isEqualTo(2);
        var fagsak = Fagsak.opprettNy(FagsakYtelseType.AKTIVITETSPENGER, aktør);
        new FagsakRepository(entityManager).opprettNy(fagsak);
        lagret.knyttTilSak(fagsak.getId(), LocalDate.of(2026, 5, 1));
        repository.lagre(lagret);
        entityManager.clear();

        assertThat(repository.finn(original).orElseThrow().getId()).isEqualTo(id);
        assertThat(repository.finn(id, false).orElseThrow().getFagsakId()).isEqualTo(fagsak.getId());
        assertThat(repository.finn(id, false).orElseThrow().getOpprettetTidspunkt()).isEqualTo(opprettet);
    }

    @Test
    void skal_bevare_innsendt_status_og_journalpostkobling_uten_skjemasvar() {
        var fagsak = Fagsak.opprettNy(FagsakYtelseType.AKTIVITETSPENGER, AktørId.dummy());
        new FagsakRepository(entityManager).opprettNy(fagsak);
        var repository = new AktivitetspengerPapirsøknadRepository(entityManager);
        var mottatt = LocalDateTime.of(2026, 4, 20, 10, 0);
        var original = new JournalpostId("123456");
        var registrering = new AktivitetspengerPapirsøknad(fagsak.getId(), original, LocalDate.of(2026, 5, 1), mottatt);
        registrering.journalført();
        var strukturert = new JournalpostId("987654");
        registrering.sendInn(mottatt.plusDays(10), strukturert);
        repository.lagre(registrering);
        var id = registrering.getId();
        var fagsakId = fagsak.getId();
        entityManager.clear();

        var lagret = repository.finn(id, true).orElseThrow();

        assertThat(lagret.getOpprettetTidspunkt()).isNotNull();
        assertThat(lagret.getInnsendtTidspunkt()).isEqualTo(mottatt.plusDays(10));
        assertThat(lagret.getMottattTidspunkt()).isEqualTo(mottatt);
        assertThat(lagret.getStatus()).isEqualTo(PapirsøknadStatus.INNSENDT);
        assertThat(lagret.getOppgavestatus()).isEqualTo(PapirinnsendingOppgavestatus.LUKKET);
        assertThat(lagret.getStrukturertJournalpostId()).isEqualTo(strukturert);
        assertThat(repository.finn(original)).isPresent();
        assertThat(repository.hentForFagsak(fagsakId)).extracting(AktivitetspengerPapirsøknad::getId).containsExactly(id);
        assertThatThrownBy(() -> lagret.sendInn(mottatt.plusDays(11), strukturert)).isInstanceOf(IllegalStateException.class);
        assertThat(lagret.getInnsendtTidspunkt()).isEqualTo(mottatt.plusDays(10));
        assertThat(entityManager.createNativeQuery("""
                select count(*) from information_schema.columns
                where table_schema = current_schema() and table_name = 'avp_papirsoknad' and column_name = 'opplysninger'
                """, Long.class).getSingleResult()).isEqualTo(0L);
    }
}
