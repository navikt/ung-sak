package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallellBehandling;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkår;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.domene.typer.tid.TidslinjeUtil;
import no.nav.ung.sak.kontroll.RelevanteKontrollperioderUtleder;
import no.nav.ung.sak.perioder.VilkårsPerioderTilVurderingTjeneste;

/**
 * Regler for vedtaksprioritet. Bare én ytelsesbehandling per fagsak kan ha vedtaksprioritet, det vil si være forbi
 * ventepunktet for vedtaksprioritet rett før {@link BehandlingStegType#BEREGN_YTELSE}. En behandling går bare forbi
 * ventepunktet når den bygger på siste vedtak.
 * <p>
 * Kallestedet må holde fagsaklåsen. Ellers kan svaret endre seg før transaksjonen er ferdig.
 */
@Dependent
public class VedtaksprioritetTjeneste {

    /**
     * Referansesteg for om en behandling er forbi ventepunktet for vedtaksprioritet. Ventepunktet står ikke i modellene
     * for førstegangsbehandling og revurdering når bryteren er av, så ventepunktet selv kan ikke brukes i
     * sammenligningen.
     */
    public static final BehandlingStegType FØRSTE_STEG_MED_VEDTAKSPRIORITET = BehandlingStegType.BEREGN_YTELSE;

    private ParallelleBehandlingerRepository parallelleBehandlingerRepository;
    private BehandlingskontrollTjeneste behandlingskontrollTjeneste;
    private Instance<VilkårsPerioderTilVurderingTjeneste> vilkårsPerioderTilVurderingTjenester;
    private VilkårResultatRepository vilkårResultatRepository;
    private RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;

    VedtaksprioritetTjeneste() {
        // for CDI proxy
    }

    @Inject
    public VedtaksprioritetTjeneste(ParallelleBehandlingerRepository parallelleBehandlingerRepository,
                                    BehandlingskontrollTjeneste behandlingskontrollTjeneste,
                                    @Any Instance<VilkårsPerioderTilVurderingTjeneste> vilkårsPerioderTilVurderingTjenester,
                                    VilkårResultatRepository vilkårResultatRepository,
                                    RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder) {
        this.parallelleBehandlingerRepository = parallelleBehandlingerRepository;
        this.behandlingskontrollTjeneste = behandlingskontrollTjeneste;
        this.vilkårsPerioderTilVurderingTjenester = vilkårsPerioderTilVurderingTjenester;
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.relevanteKontrollperioderUtleder = relevanteKontrollperioderUtleder;
    }

    /**
     * Finner en annen åpen ytelsesbehandling på fagsaken som er forbi ventepunktet for vedtaksprioritet og dermed har
     * vedtaksprioritet.
     */
    public Optional<ParallellBehandling> finnBehandlingMedVedtaksprioritet(FagsakYtelseType ytelseType, Long fagsakId, Long behandlingId) {
        return parallelleBehandlingerRepository.hentAndreIkkeAvsluttedeYtelsesbehandlinger(fagsakId, behandlingId).stream()
            .filter(b -> erForbiVentepunktForVedtaksprioritet(ytelseType, b))
            .findFirst();
    }

    /**
     * En behandling er forbi ventepunktet for vedtaksprioritet når den står i eller etter
     * {@link #FØRSTE_STEG_MED_VEDTAKSPRIORITET}, eller fatter eller iverksetter vedtak. Henlagte behandlinger har aldri
     * vedtaksprioritet. De hopper fram til iverksetting uten å passere ventepunktet.
     * <p>
     * Sjekken bruker gjeldende modell. En behandling som passerte steget før ventepunktet fantes i modellen, regnes også
     * som forbi.
     */
    public boolean erForbiVentepunktForVedtaksprioritet(FagsakYtelseType ytelseType, ParallellBehandling behandling) {
        if (behandling.erHenlagt()) {
            return false;
        }
        if (behandling.status() == BehandlingStatus.FATTER_VEDTAK || behandling.status() == BehandlingStatus.IVERKSETTER_VEDTAK) {
            return true;
        }
        BehandlingStegType aktivtSteg = behandling.aktivtSteg();
        if (aktivtSteg == null || aktivtSteg == BehandlingStegType.VURDER_VEDTAKSPRIORITET) {
            return false;
        }
        return behandlingskontrollTjeneste.sammenlignRekkefølge(ytelseType, behandling.behandlingType(), aktivtSteg, FØRSTE_STEG_MED_VEDTAKSPRIORITET) >= 0;
    }

    /**
     * En behandling bygger på siste vedtak når originalbehandlingen er siste avsluttede, ikke-henlagte ytelsesbehandling.
     * <p>
     * Er originalbehandlingen under iverksetting, bygger behandlingen på et nyere vedtak enn siste avsluttede og regnes
     * som synkronisert. Har fagsaken ikke vedtak, er det ingenting å synkronisere mot.
     */
    public boolean byggerPåSisteVedtak(Long fagsakId, Long behandlingId) {
        Optional<Long> sisteVedtak = parallelleBehandlingerRepository.finnSisteAvsluttedeIkkeHenlagteYtelsesbehandlingId(fagsakId);
        if (sisteVedtak.isEmpty()) {
            return true;
        }
        Optional<Long> originalBehandlingId = parallelleBehandlingerRepository.hentOriginalBehandlingId(behandlingId);
        if (originalBehandlingId.isEmpty()) {
            return false;
        }
        if (Objects.equals(originalBehandlingId.get(), sisteVedtak.get())) {
            return true;
        }
        return parallelleBehandlingerRepository.hentStatus(originalBehandlingId.get()) == BehandlingStatus.IVERKSETTER_VEDTAK;
    }

    /**
     * Vurderer om gjeldende behandling er en kontrollbehandling som behandler samme periode som en annen åpen ytelsesbehandling (ordinær behandling)
     * @param ytelseType ytelsetype
     * @param fagsakId FagsakId
     * @param behandlingId BehandlingId
     * @return Er behandling kontrollbehandling og avhengig av annen behandling
     */
    public boolean erKontrollbehandlingMedAvhengighetTilAnnenBehandling(FagsakYtelseType ytelseType, Long fagsakId, Long behandlingId) {

        List<ParallellBehandling> alleÅpneBehandlinger = parallelleBehandlingerRepository.hentIkkeAvsluttedeYtelsesbehandlinger(fagsakId);
        boolean gjelderKontrollbehandling = alleÅpneBehandlinger.stream().anyMatch(it -> it.behandlingId().equals(behandlingId) && it.erKontrollbehandling());

        if (!gjelderKontrollbehandling) {
            return false;
        }

        VilkårsPerioderTilVurderingTjeneste perioderTilVurderingTjeneste = VilkårsPerioderTilVurderingTjeneste.finnTjeneste(vilkårsPerioderTilVurderingTjenester, ytelseType, BehandlingType.KONTROLL);
        LocalDateTimeline<Boolean> perioderTilKontroll = relevanteKontrollperioderUtleder.utledPerioderForKontrollAvInntekt(behandlingId);
        List<ParallellBehandling> andreBehandlinger = alleÅpneBehandlinger.stream().filter(it -> !it.behandlingId().equals(behandlingId)).toList();

        for (var behandling : andreBehandlinger) {
            Optional<Vilkårene> vilkårene = vilkårResultatRepository.hentHvisEksisterer(behandling.behandlingId());
            LocalDateTimeline<Boolean> tidslinjeTilVurdering = vilkårene.stream().flatMap(v -> v.getVilkårene().stream())
                .map(Vilkår::getVilkårType)
                .map(vilkårType -> perioderTilVurderingTjeneste.utled(behandling.behandlingId(), vilkårType))
                .map(TidslinjeUtil::tilTidslinje)
                .reduce(LocalDateTimeline::crossJoin)
                .orElse(LocalDateTimeline.empty());
            if (tidslinjeTilVurdering.intersects(perioderTilKontroll)) {
                return true;
            }
        }
        return false;
    }
}
