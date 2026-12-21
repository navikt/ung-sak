package no.nav.ung.sak.mottak.dokumentmottak.oppgavebekreftelse;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.k9.oppgave.bekreftelse.Bekreftelse;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.varsel.EndringType;
import no.nav.ung.kodeverk.varsel.EtterlysningStatus;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseV2;
import no.nav.ung.sak.etterlysning.VilkårsavklaringPåVentTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.Trigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Dependent
@OppgaveTypeRef(Bekreftelse.Type.UNG_ENDRET_STARTDATO)
@OppgaveTypeRef(Bekreftelse.Type.UNG_ENDRET_SLUTTDATO)
@OppgaveTypeRef(Bekreftelse.Type.UNG_AVVIK_REGISTERINNTEKT)
@OppgaveTypeRef(Bekreftelse.Type.UNG_ENDRET_PERIODE)
@OppgaveTypeRef(Bekreftelse.Type.AVP_BOSTED_AVKLARING)
@OppgaveTypeRef(Bekreftelse.Type.AVP_BISTANDSBEHOV_AVKLARING)
@OppgaveTypeRef(Bekreftelse.Type.AVP_AKTIVITET_AVKLARING)
@OppgaveTypeRef(Bekreftelse.Type.UNG_OPPHOR_VED_MAKSDATO)
@OppgaveTypeRef(Bekreftelse.Type.AVP_ANDRE_LIVSOPPHOLDSYTELSER_AVKLARING)
public class GenerellOppgaveBekreftelseHåndterer implements BekreftelseHåndterer {

    private static final Logger log = LoggerFactory.getLogger(GenerellOppgaveBekreftelseHåndterer.class);
    private final MottatteDokumentRepository mottatteDokumentRepository;
    private final EtterlysningRepository etterlysningRepository;
    private final UttalelseRepository uttalelseRepository;
    private final BehandlingRepository behandlingRepository;
    private final VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste;

    @Inject
    public GenerellOppgaveBekreftelseHåndterer(MottatteDokumentRepository mottatteDokumentRepository,
                                               EtterlysningRepository etterlysningRepository,
                                               UttalelseRepository uttalelseRepository,
                                               BehandlingRepository behandlingRepository,
                                               VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste) {
        this.mottatteDokumentRepository = mottatteDokumentRepository;
        this.etterlysningRepository = etterlysningRepository;
        this.uttalelseRepository = uttalelseRepository;
        this.behandlingRepository = behandlingRepository;
        this.vilkårsavklaringPåVentTjeneste = vilkårsavklaringPåVentTjeneste;
    }

    @Override
    public void håndter(OppgaveBekreftelseInnhold oppgaveBekreftelse) {
        Bekreftelse bekreftelse = oppgaveBekreftelse.oppgaveBekreftelse().getBekreftelse();
        Etterlysning etterlysning = etterlysningRepository.hentEtterlysningForEksternReferanse(bekreftelse.getOppgaveReferanse());


        if (bekreftelse.harUttalelse()) {
            Objects.requireNonNull(bekreftelse.getUttalelseFraBruker(),
                "Uttalelsestekst fra bruker må være satt når bruker har uttalelse");
        }

        if (!etterlysning.getStatus().equals(EtterlysningStatus.VENTER)) {
            if (etterlysning.getStatus().equals(EtterlysningStatus.MOTTATT_SVAR)) {
                if (etterlysning.getBehandlingId() != 3009650L) {
                    throw  new IllegalStateException("Etterlysning har allerede mottatt svar, kan ikke håndtere ny uttalelse fra bruker.");
                }
            }
            // Dette kan skje dersom bruker bekrefte mens etterlysningen står i SKAL_AVBRYTES status og tasken for å avbryte etterlysningen ikke er kjørt enda.
            // I dette tifellet går vi videre uten å oppdatere etterlysningen
            log.warn("Forventet at status for etterlysning er VENTER, men var " + etterlysning.getStatus());

        } else {
            etterlysning.mottaSvar();
            etterlysningRepository.lagre(etterlysning);

            UttalelseV2 nyUttalelse = new UttalelseV2(
                bekreftelse.harUttalelse(),
                bekreftelse.getUttalelseFraBruker(),
                etterlysning.getPeriode(),
                oppgaveBekreftelse.mottattDokument().getJournalpostId(),
                mapTilEndringsType(etterlysning.getType()),
                etterlysning.getGrunnlagsreferanse()
            );
            uttalelseRepository.lagre(etterlysning.getBehandlingId(), nyUttalelse);

            vilkårsavklaringPåVentTjeneste.lukkÅpentFaktaaksjonspunkt(behandlingRepository.hentBehandling(etterlysning.getBehandlingId()), etterlysning.getType());
        }

        mottatteDokumentRepository.oppdaterStatus(List.of(oppgaveBekreftelse.mottattDokument()), DokumentStatus.GYLDIG);
    }


    @Override
    public Optional<Trigger> utledTrigger(UUID oppgaveId) {
        Etterlysning etterlysning = etterlysningRepository.hentEtterlysningForEksternReferanse(oppgaveId);
        return Optional.of(new Trigger(etterlysning.getPeriode(), BehandlingÅrsakType.UTTALELSE_FRA_BRUKER));
    }

    private EndringType mapTilEndringsType(EtterlysningType etterlysningType) {
        return switch (etterlysningType) {
            case UTTALELSE_KONTROLL_INNTEKT -> EndringType.ENDRET_INNTEKT;
            case UTTALELSE_ENDRET_STARTDATO -> EndringType.ENDRET_STARTDATO;
            case UTTALELSE_ENDRET_SLUTTDATO -> EndringType.ENDRET_SLUTTDATO;
            case UTTALELSE_ENDRET_PERIODE -> EndringType.ENDRET_PERIODE;
            case UTTALELSE_OPPHOR_VED_MAKSDATO -> EndringType.OPPHOR_VED_MAKSDATO;
            case UTTALELSE_BOSTED -> EndringType.AVKLAR_BOSTED;
            case UTTALELSE_BISTAND -> EndringType.AVKLAR_BISTAND;
            case UTTALELSE_AKTIVITET -> EndringType.AVKLAR_AKTIVITET;
            case UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER -> EndringType.AVKLAR_ANDRE_LIVSOPPHOLDSYTELSER;
        };
    }

}
