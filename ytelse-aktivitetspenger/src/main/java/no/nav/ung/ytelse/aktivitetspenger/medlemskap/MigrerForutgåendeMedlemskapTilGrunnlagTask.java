package no.nav.ung.ytelse.aktivitetspenger.medlemskap;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskHandler;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.kodeverk.vilkår.ForutgåendeMedlemskapIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.ForutgåendeMedlemskapResultatPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.InngangsvilkårVurderingRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.Regelsporing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Engangsmigrering av forutgående medlemskap fra vilkåret til inngangsvilkårgrunnlaget.
 * <p>
 * Før ble vurderingen lagret bare i vilkåret ({@code vr_vilkar_periode} med {@code vilkar_type = 'AKT_VK_3'}).
 * Tasken kopierer hver periode med utfall OPPFYLT eller IKKE_OPPFYLT til grunnlaget
 * ({@code forutg_medl_resultat_periode}, koblet til aktivt {@code gr_akt_inngangsvilkaar_res}) i samme behandling:
 * <pre>
 * vr_vilkar_periode                      forutg_medl_resultat_periode
 * fom, tom                            -> periode
 * utfall OPPFYLT / IKKE_OPPFYLT       -> godkjent true / false
 * avslag_kode 4001                    -> ikke_oppfylt_aarsak SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP (bare ved avslag)
 * manuelt_vurdert                     -> manuell_vurdering
 * begrunnelse                         -> begrunnelse
 * fritekst_vurdering_brev             -> fritekst_vurdering_brev
 * regel_input, regel_evaluering       -> regel_input, regel_evaluering
 * (manuell) aksjonspunkt 5301 endret_av   -> vurdert_av
 * (manuell) aksjonspunkt 5301 endret_tid  -> vurdert_tidspunkt
 * (automatisk) "ung-sak"                  -> vurdert_av
 * (automatisk) eldste periode i originalkjeden med samme fom, utfall og regel_input, dens opprettet_tid -> vurdert_tidspunkt
 * -                                   -> skal_sende_varsel false
 * </pre>
 * For manuelle perioder hentes aksjonspunktet fra behandlingen selv eller originalbehandlingene. Vilkårsperiodene
 * skrives på nytt hver gang vilkåret lagres, så {@code opprettet_av} på perioden sier ikke hvem som vurderte.
 * <p>
 * Migreres ikke: henlagte behandlinger, perioder med IKKE_VURDERT eller IKKE_RELEVANT, og perioder grunnlaget allerede dekker.
 * Vilkåret endres ikke. Tasken kan kjøres flere ganger så lenge det ikke finnes en sak der ap 5301 er behandlet i flere behandlinger.
 */
@ApplicationScoped
@ProsessTask(value = MigrerForutgåendeMedlemskapTilGrunnlagTask.TASKTYPE, maxFailedRuns = 1)
public class MigrerForutgåendeMedlemskapTilGrunnlagTask implements ProsessTaskHandler {

    public static final String TASKTYPE = "avp.migrerForutgaaendeMedlemskapTilGrunnlag";

    static final String AUTOMATISK_VURDERT_AV = "ung-sak";

    private static final Set<Utfall> VURDERTE_UTFALL = Set.of(Utfall.OPPFYLT, Utfall.IKKE_OPPFYLT);

    private static final Logger log = LoggerFactory.getLogger(MigrerForutgåendeMedlemskapTilGrunnlagTask.class);

    private EntityManager entityManager;
    private BehandlingRepository behandlingRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;

    MigrerForutgåendeMedlemskapTilGrunnlagTask() {
        // CDI
    }

    @Inject
    public MigrerForutgåendeMedlemskapTilGrunnlagTask(EntityManager entityManager,
                                                      BehandlingRepository behandlingRepository,
                                                      VilkårResultatRepository vilkårResultatRepository,
                                                      InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository) {
        this.entityManager = entityManager;
        this.behandlingRepository = behandlingRepository;
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.inngangsvilkårVurderingRepository = inngangsvilkårVurderingRepository;
    }

    @Override
    public void doTask(ProsessTaskData prosessTaskData) {
        var behandlingIder = finnBehandlingerMedVurdertMedlemskap();
        var feilede = new ArrayList<Long>();
        log.info("Fant {} behandlinger med vurdert forutgående medlemskap", behandlingIder.size());
        for (Long bid : behandlingIder) {
            try {
                migrer(bid);
            } catch (IllegalStateException e) {
                log.warn("Feil ved migrering av forutgående medlemskap for behandling {}. Fortsetter på neste", bid, e);
                feilede.add(bid);
            }
        }
        if (!feilede.isEmpty()) {
            log.warn("Migrering av forutgående medlemskap feilet for {} behandlinger: {}", feilede.size(), feilede);
        }
    }

    private List<Long> finnBehandlingerMedVurdertMedlemskap() {
        @SuppressWarnings("unchecked")
        List<Number> resultat = entityManager.createNativeQuery(
                "select distinct rs.behandling_id " +
                    "from rs_vilkars_resultat rs " +
                    "join behandling b on b.id = rs.behandling_id " +
                    "join vr_vilkar v on v.vilkar_resultat_id = rs.vilkarene_id " +
                    "join vr_vilkar_periode vp on vp.vilkar_id = v.id " +
                    "where rs.aktiv = true " +
                    "and b.behandling_resultat_type not in (:henlagt) " +
                    "and v.vilkar_type = :vilkarType " +
                    "and vp.utfall in (:utfall)")
            .setParameter("henlagt", BehandlingResultatType.getAlleHenleggelseskoder().stream().map(BehandlingResultatType::getKode).toList())
            .setParameter("vilkarType", VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET.getKode())
            .setParameter("utfall", VURDERTE_UTFALL.stream().map(Utfall::getKode).toList())
            .getResultList();
        return resultat.stream().map(Number::longValue).sorted().toList();
    }

    void migrer(Long behandlingId) {
        behandlingRepository.taSkriveLås(behandlingId);
        var behandling = behandlingRepository.hentBehandling(behandlingId);
        var grunnlagTidslinje = inngangsvilkårVurderingRepository.hentVurderingTidslinje(behandlingId, VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);

        var vilkårsperioderSomMangler = hentVurderteVilkårPerioder(behandlingId).stream()
            .filter(vp -> manglerIGrunnlag(behandlingId, vp, grunnlagTidslinje))
            .toList();
        if (vilkårsperioderSomMangler.isEmpty()) {
            log.info("Ingen perioder å migrere for behandling {}", behandlingId);
            return;
        }

        var vurderinger = vilkårsperioderSomMangler.stream()
            .map(p -> tilResultatPeriode(behandling, p))
            .toList();

        inngangsvilkårVurderingRepository.lagreForutgåendeMedlemskapVurderinger(behandlingId, vurderinger);
        log.info("Migrerte {} perioder av forutgående medlemskap for behandling {}", vurderinger.size(), behandlingId);
    }

    private static boolean manglerIGrunnlag(Long behandlingId, VilkårPeriode periode, LocalDateTimeline<?> grunnlagTidslinje) {
        var vilkårsperiode = new LocalDateTimeline<>(periode.getPeriode().toLocalDateInterval(), true);
        var udekket = vilkårsperiode.disjoint(grunnlagTidslinje);
        if (udekket.isEmpty()) {
            return false;
        }
        if (udekket.equals(vilkårsperiode)) {
            return true;
        }
        throw new IllegalStateException("Grunnlaget dekker bare deler av medlemskapsperiode " + periode.getPeriode() + " i behandling " + behandlingId);
    }

    private ForutgåendeMedlemskapResultatPeriode tilResultatPeriode(Behandling behandling, VilkårPeriode periode) {
        String vurdertAv;
        LocalDateTime vurdertTidspunkt;
        if (periode.getErManueltVurdert()) {
            var aksjonspunkt = finnUtførtMedlemskapAksjonspunkt(behandling, periode);
            vurdertAv = Optional.ofNullable(aksjonspunkt.getEndretAv())
                .orElseThrow(() -> new IllegalStateException("Aksjonspunkt for medlemskap " + aksjonspunkt.getId() + " mangler endretAv"));
            vurdertTidspunkt = aksjonspunkt.getEndretTidspunkt();
        } else {
            vurdertAv = AUTOMATISK_VURDERT_AV;
            vurdertTidspunkt = finnAutomatiskVurdertTidspunkt(behandling, periode);
        }

        var godkjent = periode.getUtfall() == Utfall.OPPFYLT;
        return ForutgåendeMedlemskapResultatPeriode.builder(periode.getPeriode())
            .medGodkjent(godkjent)
            .medIkkeOppfyltÅrsak(godkjent ? null : mapIkkeOppfyltÅrsak(periode.getAvslagsårsak()))
            .medManuellVurdering(periode.getErManueltVurdert())
            .medBegrunnelse(periode.getBegrunnelse())
            .medFritekstVurderingBrev(periode.getFritekstVurderingBrev())
            .medVurdertAv(vurdertAv)
            .medVurdertTidspunkt(vurdertTidspunkt)
            .medRegelsporing(tilRegelsporing(periode))
            .medSkalSendeVarsel(false)
            .build();
    }

    // Vilkårsperiodene i en revurdering er kopiert fra originalbehandlingen, så aksjonspunktet kan ligge der.
    // Prod har 20.12.2026 høyst ett utført 5301 per fagsak, så det er entydig hvem som vurderte.
    // En behandling uten nøyaktig ett utført 5301 i kjeden blir hoppet over og logget, f.eks. etter ny vurdering i en revurdering.
    private Aksjonspunkt finnUtførtMedlemskapAksjonspunkt(Behandling behandling, VilkårPeriode periode) {
        var utførte = new ArrayList<Aksjonspunkt>();
        var gjeldende = behandling;
        while (true) {
            gjeldende.getAksjonspunktMedDefinisjonOptional(AksjonspunktDefinisjon.AVKLAR_GYLDIG_MEDLEMSKAP)
                .filter(Aksjonspunkt::erUtført)
                .ifPresent(utførte::add);
            if (gjeldende.getOriginalBehandlingId().isEmpty()) {
                break;
            }
            gjeldende = behandlingRepository.hentBehandling(gjeldende.getOriginalBehandlingId().get());
        }
        if (utførte.size() != 1) {
            throw new IllegalStateException("Forventet ett utført aksjonspunkt for medlemskap i behandling " + behandling.getId()
                + " eller originalbehandlingene, fant " + utførte.size() + ". Gjelder manuelt vurdert periode " + periode.getPeriode());
        }
        return utførte.getFirst();
    }

    // En revurdering kopierer vilkårsperiodene, så opprettet_tid er kopieringstidspunktet og ikke vurderingstidspunkt.
    // Går bakover i originalkjeden så lenge perioden har samme fom, utfall og regel_input,
    // og bruker den eldste. Tom påvirker ikke vurderingen,
    // som gjelder tiden før fom. Stopper ved første ulike periode, siden den behandlingen vurderte på nytt.
    private LocalDateTime finnAutomatiskVurdertTidspunkt(Behandling behandling, VilkårPeriode periode) {
        var eldsteLike = periode;
        var gjeldende = behandling;
        while (gjeldende.getOriginalBehandlingId().isPresent()) {
            gjeldende = behandlingRepository.hentBehandling(gjeldende.getOriginalBehandlingId().get());
            var likPeriode = hentVurderteVilkårPerioder(gjeldende.getId()).stream()
                .filter(p -> p.getFom().equals(periode.getFom())
                    && p.getUtfall() == periode.getUtfall()
                    && Objects.equals(p.getRegelInput(), periode.getRegelInput())
                    && !p.getErManueltVurdert())
                .findFirst();
            if (likPeriode.isEmpty()) {
                break;
            }
            eldsteLike = likPeriode.get();
        }
        return eldsteLike.getOpprettetTidspunkt();
    }

    private List<VilkårPeriode> hentVurderteVilkårPerioder(Long behandlingId) {
        return vilkårResultatRepository.hentHvisEksisterer(behandlingId)
            .flatMap(v -> v.getVilkår(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET))
            .map(v -> v.getPerioder().stream().filter(p -> VURDERTE_UTFALL.contains(p.getUtfall())).toList())
            .orElse(List.of());
    }

    private static ForutgåendeMedlemskapIkkeOppfyltÅrsak mapIkkeOppfyltÅrsak(Avslagsårsak avslagsårsak) {
        if (avslagsårsak == Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP) {
            return ForutgåendeMedlemskapIkkeOppfyltÅrsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP;
        }
        throw new IllegalStateException("Ukjent avslagsårsak for forutgående medlemskap: " + avslagsårsak);
    }

    private static Regelsporing tilRegelsporing(VilkårPeriode periode) {
        if (periode.getRegelInput() == null && periode.getRegelEvaluering() == null) {
            return null;
        }
        return new Regelsporing(periode.getRegelInput(), periode.getRegelEvaluering());
    }

}
