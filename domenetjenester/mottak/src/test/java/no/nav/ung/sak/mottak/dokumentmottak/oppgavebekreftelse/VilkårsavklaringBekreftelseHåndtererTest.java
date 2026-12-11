package no.nav.ung.sak.mottak.dokumentmottak.oppgavebekreftelse;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.k9.oppgave.OppgaveBekreftelse;
import no.nav.k9.oppgave.bekreftelse.ung.bistand.BistandsbehovAvklaringBekreftelse;
import no.nav.k9.søknad.felles.Versjon;
import no.nav.k9.søknad.felles.personopplysninger.Søker;
import no.nav.k9.søknad.felles.type.NorskIdentitetsnummer;
import no.nav.k9.søknad.felles.type.SøknadId;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.varsel.EtterlysningStatus;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.etterlysning.VilkårsavklaringPåVentTjeneste;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class VilkårsavklaringBekreftelseHåndtererTest {

    @Inject
    private EntityManager em;
    private EtterlysningRepository etterlysningRepository;
    private MottatteDokumentRepository mottatteDokumentRepository;
    private VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste;
    private GenerellOppgaveBekreftelseHåndterer håndterer;

    private Behandling behandling;
    private UUID oppgaveId;

    @BeforeEach
    void setup() {
        etterlysningRepository = new EtterlysningRepository(em);
        mottatteDokumentRepository = new MottatteDokumentRepository(em);
        vilkårsavklaringPåVentTjeneste = mock(VilkårsavklaringPåVentTjeneste.class);
        håndterer = new GenerellOppgaveBekreftelseHåndterer(mottatteDokumentRepository, etterlysningRepository,
            new UttalelseRepository(em), new BehandlingRepository(em), vilkårsavklaringPåVentTjeneste);

        behandling = TestScenarioBuilder.builderMedSøknad().medBehandlingType(BehandlingType.REVURDERING).lagre(em);
        oppgaveId = UUID.randomUUID();
    }

    @Test
    void svar_på_vilkårsavklaring_lukker_åpent_faktaaksjonspunkt() {
        var etterlysning = lagVentendeEtterlysning();

        håndterer.håndter(lagBekreftelse());
        em.flush();

        assertThat(etterlysningRepository.hentEtterlysning(etterlysning.getId()).getStatus()).isEqualTo(EtterlysningStatus.MOTTATT_SVAR);
        verify(vilkårsavklaringPåVentTjeneste).lukkÅpentFaktaaksjonspunkt(
            argThat(b -> b.getId().equals(behandling.getId())), eq(EtterlysningType.UTTALELSE_BISTAND));
    }

    @Test
    void svar_på_etterlysning_som_ikke_venter_lukker_ikke_faktaaksjonspunkt() {
        var etterlysning = lagVentendeEtterlysning();
        etterlysning.setSkalAvbrytes();
        etterlysningRepository.lagre(etterlysning);
        em.flush();

        håndterer.håndter(lagBekreftelse());

        verify(vilkårsavklaringPåVentTjeneste, never()).lukkÅpentFaktaaksjonspunkt(any(), any());
    }

    private Etterlysning lagVentendeEtterlysning() {
        var etterlysning = Etterlysning.opprettForType(
            behandling.getId(),
            UUID.randomUUID(),
            oppgaveId,
            DatoIntervallEntitet.fra(LocalDate.now(), LocalDate.now()),
            EtterlysningType.UTTALELSE_BISTAND);
        etterlysning.vent(LocalDateTime.now().plusDays(1));
        etterlysningRepository.lagre(etterlysning);
        em.flush();
        return etterlysning;
    }

    private OppgaveBekreftelseInnhold lagBekreftelse() {
        var mottattDokument = new MottattDokument.Builder()
            .medInnsendingstidspunkt(LocalDateTime.now())
            .medBehandlingId(behandling.getId())
            .medFagsakId(behandling.getFagsakId())
            .medJournalPostId(new JournalpostId(892L))
            .build();
        mottatteDokumentRepository.lagre(mottattDokument, DokumentStatus.BEHANDLER);
        return new OppgaveBekreftelseInnhold(
            mottattDokument,
            behandling,
            new OppgaveBekreftelse(
                new SøknadId("456"),
                Versjon.of("1"),
                ZonedDateTime.now(),
                new Søker(NorskIdentitetsnummer.of("12345678910")),
                new BistandsbehovAvklaringBekreftelse(oppgaveId, false, null)
            ),
            Brevkode.UNGDOMSYTELSE_VARSEL_UTTALELSE
        );
    }
}
