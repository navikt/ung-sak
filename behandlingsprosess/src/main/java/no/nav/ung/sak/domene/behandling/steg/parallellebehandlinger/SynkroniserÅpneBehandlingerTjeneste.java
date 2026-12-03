package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import static no.nav.ung.kodeverk.behandling.BehandlingStegType.KONTROLLER_REGISTER_INNTEKT;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import no.nav.abakus.iaygrunnlag.request.Dataset;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.sak.domene.abakus.AbakusInntektArbeidYtelseTjeneste;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.varsel.EndringType;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallellBehandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.personopplysning.PersonopplysningRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.startdato.StartdatoRepository;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseRepository;
import no.nav.ung.sak.kontroll.KontrollerteInntektperioderTjeneste;

/**
 * Oppdaterer én åpen ytelsesbehandling (B) med vedtatte data. Kalles fra {@link SynkroniserBehandlingTask}, som ligger
 * først i taskgruppen fra {@link SynkroniseringsgruppeOppretter}. Resten av gruppen gjenopptar B, sammenligner med
 * snapshotet som ble tatt da gruppen ble laget, og reposisjonerer B.
 * <p>
 * Kilden (A) er siste avsluttede, ikke-henlagte ytelsesbehandling når tasken kjører. Bygger B allerede på A, eller har
 * fagsaken ikke vedtak, endres ingenting. Ellers:
 * <ol>
 * <li>B kan ikke ha vedtaksprioritet eller vedtak. Ellers feiler synkroniseringen, fordi B da kan ha simulert eller
 * beregnet tilkjent ytelse mot en annen originalbehandling.</li>
 * <li>Data kopieres fra A til B etter eierskap, og eksisterende data på B erstattes. Kontrollbehandlingen eier
 * kontrollperioder og inntektsuttalelser. Ordinær behandling eier resten.</li>
 * <li>Står B i eller etter {@code KONTROLLER_REGISTER_INNTEKT}, fjernes kontrollperioder for måneder som ikke lenger
 * er relevante for kontroll i B. Den vanlige diffen ser ikke kontrollperioder, vilkårsresultat eller ytelsesgrunnlag,
 * så uten dette kan B nå {@code BEREGN_YTELSE} med kontrollperioder utenfor ytelsesperioden. Står B før steget,
 * rydder steget selv med data som er oppdatert av de forrige stegene.</li>
 * <li>{@code originalBehandlingId} på B settes til A, og B får et historikkinnslag.</li>
 * </ol>
 */
@Dependent
public class SynkroniserÅpneBehandlingerTjeneste {

    static final String HISTORIKK_TITTEL = "Behandlingen er oppdatert med nytt vedtak";

    private static final Logger log = LoggerFactory.getLogger(SynkroniserÅpneBehandlingerTjeneste.class);

    private static final Set<EndringType> KONTROLLBEHANDLINGENS_UTTALELSER = EnumSet.of(EndringType.ENDRET_INNTEKT);
    private static final Set<EndringType> ORDINÆR_BEHANDLINGS_UTTALELSER = EnumSet.complementOf(EnumSet.copyOf(KONTROLLBEHANDLINGENS_UTTALELSER));

    private BehandlingRepository behandlingRepository;
    private ParallelleBehandlingerRepository parallelleBehandlingerRepository;
    private VedtaksprioritetTjeneste vedtaksprioritetTjeneste;
    private HistorikkinnslagRepository historikkinnslagRepository;
    private BehandlingVedtakRepository behandlingVedtakRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private UttalelseRepository uttalelseRepository;
    private TilkjentYtelseRepository tilkjentYtelseRepository;
    private StartdatoRepository startdatoRepository;
    private PersonopplysningRepository personopplysningRepository;
    private Instance<YtelsesgrunnlagSynkroniserer> ytelsesgrunnlagSynkroniserere;
    private BehandlingskontrollTjeneste behandlingskontrollTjeneste;
    private KontrollerteInntektperioderTjeneste kontrollerteInntektperioderTjeneste;
    private AbakusInntektArbeidYtelseTjeneste abakusInntektArbeidYtelseTjeneste;
    private ProsessTaskTjeneste prosessTaskTjeneste;


    SynkroniserÅpneBehandlingerTjeneste() {
        // for CDI proxy
    }

    @Inject
    public SynkroniserÅpneBehandlingerTjeneste(BehandlingRepository behandlingRepository,
                                               ParallelleBehandlingerRepository parallelleBehandlingerRepository,
                                               VedtaksprioritetTjeneste vedtaksprioritetTjeneste,
                                               HistorikkinnslagRepository historikkinnslagRepository,
                                               BehandlingVedtakRepository behandlingVedtakRepository,
                                               VilkårResultatRepository vilkårResultatRepository,
                                               UttalelseRepository uttalelseRepository,
                                               TilkjentYtelseRepository tilkjentYtelseRepository,
                                               StartdatoRepository startdatoRepository,
                                               PersonopplysningRepository personopplysningRepository,
                                               @Any Instance<YtelsesgrunnlagSynkroniserer> ytelsesgrunnlagSynkroniserere,
                                               BehandlingskontrollTjeneste behandlingskontrollTjeneste,
                                               KontrollerteInntektperioderTjeneste kontrollerteInntektperioderTjeneste, AbakusInntektArbeidYtelseTjeneste abakusInntektArbeidYtelseTjeneste, ProsessTaskTjeneste prosessTaskTjeneste) {
        this.behandlingRepository = behandlingRepository;
        this.parallelleBehandlingerRepository = parallelleBehandlingerRepository;
        this.vedtaksprioritetTjeneste = vedtaksprioritetTjeneste;
        this.historikkinnslagRepository = historikkinnslagRepository;
        this.behandlingVedtakRepository = behandlingVedtakRepository;
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.uttalelseRepository = uttalelseRepository;
        this.tilkjentYtelseRepository = tilkjentYtelseRepository;
        this.startdatoRepository = startdatoRepository;
        this.personopplysningRepository = personopplysningRepository;
        this.ytelsesgrunnlagSynkroniserere = ytelsesgrunnlagSynkroniserere;
        this.behandlingskontrollTjeneste = behandlingskontrollTjeneste;
        this.kontrollerteInntektperioderTjeneste = kontrollerteInntektperioderTjeneste;
        this.abakusInntektArbeidYtelseTjeneste = abakusInntektArbeidYtelseTjeneste;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
    }

    public void synkroniser(Behandling mål) {
        Long fagsakId = mål.getFagsakId();
        Optional<Long> kildeId = parallelleBehandlingerRepository.finnSisteAvsluttedeIkkeHenlagteYtelsesbehandlingId(fagsakId);
        if (kildeId.isEmpty() || vedtaksprioritetTjeneste.byggerPåSisteVedtak(fagsakId, mål.getId())) {
            log.info("Behandling {} bygger på siste vedtak og oppdateres ikke", mål.getId());
            return;
        }
        validerKanSynkroniseres(mål);

        Behandling kilde = behandlingRepository.hentBehandling(kildeId.get());
        log.info("Oppdaterer behandling {} med vedtatte data fra behandling {}", mål.getId(), kilde.getId());

        kopierEtterEierskap(kilde, mål);
        if (erIEllerEtterKontrollAvInntekt(mål)) {
            kontrollerteInntektperioderTjeneste.fjernPerioderSomIkkeErRelevanteForKontroll(mål.getId());
        }

        mål.oppdaterOriginalBehandling(kilde);
        behandlingRepository.lagre(mål, behandlingRepository.taSkriveLås(mål));
        lagHistorikkinnslag(kilde, mål);
    }

    private void kopierEtterEierskap(Behandling kilde, Behandling mål) {
        Long fra = kilde.getId();
        Long til = mål.getId();
        if (kilde.erOrdinærYtelseBehandling() && mål.erKontrollbehandling()) {
            personopplysningRepository.kopierGrunnlagFraEksisterendeBehandling(fra, til);
            startdatoRepository.erstattGrunnlagMedKopiFra(fra, til);
            vilkårResultatRepository.erstattMedKopiFra(fra, til);
            uttalelseRepository.erstattUttalelserMedKopiFra(fra, til, ORDINÆR_BEHANDLINGS_UTTALELSER);
            YtelsesgrunnlagSynkroniserer.finnTjeneste(ytelsesgrunnlagSynkroniserere, mål.getFagsakYtelseType())
                .erstattYtelsesgrunnlagFraOrdinærBehandling(fra, til);
            prosessTaskTjeneste.lagre(HenleggKontrollbehandlingUtenMånederTask.lagTask(mål.getFagsakId(), mål.getId()));
        } else if (kilde.erKontrollbehandling() && mål.erOrdinærYtelseBehandling()) {
            tilkjentYtelseRepository.erstattKontrollPerioderMedKopiFra(fra, til);
            uttalelseRepository.erstattUttalelserMedKopiFra(fra, til, KONTROLLBEHANDLINGENS_UTTALELSER);
            abakusInntektArbeidYtelseTjeneste.synkroniserGrunnlagFraKilde(kilde.getId(), mål.getId(), Set.of(Dataset.OPPGITT_OPPTJENING_V2));

        } else {
            throw new IllegalStateException("Kan ikke synkronisere behandling " + til + " av type " + mål.getType().getKode()
                + " med vedtatte data fra behandling " + fra + " av type " + kilde.getType().getKode()
                + ". Fagsaken kan bare ha én åpen ordinær behandling og én åpen kontrollbehandling.");
        }
    }

    private boolean erIEllerEtterKontrollAvInntekt(Behandling behandling) {
        var ytelseType = behandling.getFagsakYtelseType();
        return behandlingskontrollTjeneste.inneholderSteg(ytelseType, behandling.getType(), KONTROLLER_REGISTER_INNTEKT)
            && behandlingskontrollTjeneste.sammenlignRekkefølge(ytelseType, behandling.getType(), behandling.getAktivtBehandlingSteg(), KONTROLLER_REGISTER_INNTEKT) >= 0;
    }

    private void validerKanSynkroniseres(Behandling behandling) {
        ParallellBehandling åpen = parallelleBehandlingerRepository.hentIkkeAvsluttedeYtelsesbehandlinger(behandling.getFagsakId()).stream()
            .filter(b -> b.behandlingId().equals(behandling.getId()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Behandling " + behandling.getId() + " er avsluttet og kan ikke synkroniseres."));
        if (vedtaksprioritetTjeneste.erForbiVentepunktForVedtaksprioritet(behandling.getFagsakYtelseType(), åpen)
            || behandlingVedtakRepository.hentBehandlingVedtakForBehandlingId(behandling.getId()).isPresent()) {
            throw new IllegalStateException("Behandling " + behandling.getId() + " bygger ikke på siste vedtak, men er forbi "
                + VedtaksprioritetTjeneste.FØRSTE_STEG_MED_VEDTAKSPRIORITET.getKode() + " eller har vedtak. Behandlingen kan ikke synkroniseres.");
        }
    }

    private void lagHistorikkinnslag(Behandling kilde, Behandling mål) {
        var historikkinnslag = new Historikkinnslag.Builder()
            .medAktør(HistorikkAktør.VEDTAKSLØSNINGEN)
            .medFagsakId(mål.getFagsakId())
            .medBehandlingId(mål.getId())
            .medTittel(HISTORIKK_TITTEL)
            .addLinje("Behandlingen bygger nå på vedtaket i " + kilde.getType().getNavn().toLowerCase(Locale.ROOT) + ".")
            .build();
        historikkinnslagRepository.lagre(historikkinnslag);
    }
}
