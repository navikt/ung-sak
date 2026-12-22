package no.nav.ung.ytelse.aktivitetspenger.medlemskap;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.fpsak.tidsserie.LocalDateTimeline.JoinStyle;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.SkjermlenkeType;
import no.nav.ung.kodeverk.geografisk.Landkoder;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingskontroll.*;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagLinjeBuilder;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.medlemskap.OppgittForutgåendeMedlemskapGrunnlag;
import no.nav.ung.sak.behandlingslager.behandling.medlemskap.OppgittForutgåendeMedlemskapPeriode;
import no.nav.ung.sak.behandlingslager.behandling.medlemskap.OppgittForutgåendeMedlemskapRepository;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårJsonObjectMapper;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatBuilder;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.ForutgåendeMedlemskapResultatPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.InngangsvilkårVurderingRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.Regelsporing;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.perioder.VilkårsPerioderTilVurderingTjeneste;
import no.nav.ung.sak.vilkår.ManuelleVilkårRekkefølgeTjeneste;
import no.nav.ung.sak.vilkår.VilkårTjeneste;
import no.nav.ung.sak.vilkår.VilkårVurderingSteg;
import no.nav.ung.ytelse.aktivitetspenger.navkontor.InngangsvilkårVurderingTjeneste;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_FORUTGÅENDE_MEDLEMSKAPSVILKÅR;

@ApplicationScoped
@BehandlingStegRef(value = VURDER_FORUTGÅENDE_MEDLEMSKAPSVILKÅR)
@BehandlingTypeRef
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
public class ForutgåendeMedlemskapsvilkårSteg extends VilkårVurderingSteg {

    private static final Logger log = LoggerFactory.getLogger(ForutgåendeMedlemskapsvilkårSteg.class);
    public static final String MEDLEMSKAP_HISTORIKKINNSLAG_TEMPLATE = "5 år med forutgående medlemskap før %s ble vurdert til %s";

    private InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;
    private InngangsvilkårVurderingTjeneste inngangsvilkårVurderingTjeneste;
    private VilkårResultatRepository vilkårResultatRepository;
    private OppgittForutgåendeMedlemskapRepository forutgåendeMedlemskapRepository;
    private MottatteDokumentRepository mottatteDokumentRepository;
    private ManuelleVilkårRekkefølgeTjeneste manuelleVilkårRekkefølgeTjeneste;
    private HistorikkinnslagRepository historikkinnslagRepository;

    public ForutgåendeMedlemskapsvilkårSteg() {
    }

    @Inject
    public ForutgåendeMedlemskapsvilkårSteg(VilkårResultatRepository vilkårResultatRepository,
                                            OppgittForutgåendeMedlemskapRepository forutgåendeMedlemskapRepository,
                                            MottatteDokumentRepository mottatteDokumentRepository,
                                            @Any Instance<VilkårsPerioderTilVurderingTjeneste> perioderTilVurderingTjenester,
                                            BehandlingRepository behandlingRepository,
                                            ManuelleVilkårRekkefølgeTjeneste manuelleVilkårRekkefølgeTjeneste,
                                            VilkårTjeneste vilkårTjeneste,
                                            HistorikkinnslagRepository historikkinnslagRepository,
                                            InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository,
                                            InngangsvilkårVurderingTjeneste inngangsvilkårVurderingTjeneste) {
        super(vilkårResultatRepository, vilkårTjeneste, behandlingRepository, perioderTilVurderingTjenester);
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.forutgåendeMedlemskapRepository = forutgåendeMedlemskapRepository;
        this.mottatteDokumentRepository = mottatteDokumentRepository;
        this.manuelleVilkårRekkefølgeTjeneste = manuelleVilkårRekkefølgeTjeneste;
        this.historikkinnslagRepository = historikkinnslagRepository;
        this.inngangsvilkårVurderingRepository = inngangsvilkårVurderingRepository;
        this.inngangsvilkårVurderingTjeneste = inngangsvilkårVurderingTjeneste;
    }

    @Override
    public VilkårType getAktuellVilkårType() {
        return VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET;
    }

    @Override
    public Set<VilkårType> getVilkårAvhengigheter(FagsakYtelseType ytelseType, BehandlingType behandlingType) {
        EnumSet<VilkårType> avhengigheter = EnumSet.noneOf(VilkårType.class);
        avhengigheter.add(VilkårType.ALDERSVILKÅR);
        avhengigheter.addAll(manuelleVilkårRekkefølgeTjeneste.finnManuelleVilkårSomErFør(getAktuellVilkårType(), ytelseType, behandlingType));
        return avhengigheter;
    }

    @Override
    public BehandleStegResultat utførResten(BehandlingskontrollKontekst kontekst) {
        var behandlingId = kontekst.getBehandlingId();
        var behandling = behandlingRepository.hentBehandling(behandlingId);
        var tidslinjeTilVurdering = finnPerioderSomSkalVurderes(kontekst);
        if (tidslinjeTilVurdering.isEmpty()) {
            log.info("Ingen perioder til vurdering");
            return BehandleStegResultat.utførtUtenAksjonspunkter();
        }

        return vurderForutgåendeMedlemskap(tidslinjeTilVurdering.segmenter(), behandling, kontekst.getFagsakId());
    }

    private BehandleStegResultat vurderForutgåendeMedlemskap(SequencedCollection<LocalDateSegment<Boolean>> perioderTilVurdering, Behandling behandling, Long fagsakId) {
        var behandlingId = behandling.getId();
        var grunnlagOpt = forutgåendeMedlemskapRepository.hentGrunnlagHvisEksisterer(behandlingId);
        var forutgåendeMedlemskapslandTidslinjeOpt = grunnlagOpt.map(grunnlag -> lagForutgåendeMedlemskapslandTidslinje(grunnlag, fagsakId));

        var stegerVurderinger = forutgåendeMedlemskapslandTidslinjeOpt
            .map(tidslinje -> perioderTilVurdering.stream()
                .map(periode -> vurder(periode.getLocalDateInterval(), tidslinje))
                .toList())
            .orElse(List.of());

        if (måVurderesManuelt(behandling, grunnlagOpt, stegerVurderinger)) {
            log.info("Lager aksjonspunkt for manuell vilkårsvurdering.");
            return BehandleStegResultat.utførtMedAksjonspunkter(List.of(AksjonspunktDefinisjon.AVKLAR_GYLDIG_MEDLEMSKAP));
        }

        var forutgåendeMedlemskapslandTidslinje = forutgåendeMedlemskapslandTidslinjeOpt.orElseThrow();
        var perioderMedEndretUtfall = finnPerioderSomIkkeAlleredeErOppfylt(behandlingId, perioderTilVurdering);

        lagreResultatPeriodeOgOppfyllVilkår(behandlingId, forutgåendeMedlemskapslandTidslinje, stegerVurderinger);

        if (!perioderMedEndretUtfall.isEmpty()) {
            opprettHistorikkinnslag(behandlingId, fagsakId, perioderMedEndretUtfall);
        }

        return BehandleStegResultat.utførtUtenAksjonspunkter();
    }

    private boolean måVurderesManuelt(Behandling behandling,
                                      Optional<OppgittForutgåendeMedlemskapGrunnlag> grunnlag,
                                      List<StegVurdering> stegVurderinger) {
        return grunnlag.isEmpty()
            || behandling.harBehandlingÅrsak(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP)
            || stegVurderinger.stream().anyMatch(v -> !v.vurdering().filterValue(u -> u != Utfall.OPPFYLT).isEmpty());
    }

    private List<LocalDateSegment<Boolean>> finnPerioderSomIkkeAlleredeErOppfylt(Long behandlingId, SequencedCollection<LocalDateSegment<Boolean>> perioderTilVurdering) {
        var tidligereOppfylt = vilkårResultatRepository.hent(behandlingId)
            .getVilkårTimeline(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET)
            .filterValue(p -> p.getUtfall() == Utfall.OPPFYLT);
        return perioderTilVurdering.stream()
            .filter(p -> !new LocalDateTimeline<>(p.getLocalDateInterval(), true).disjoint(tidligereOppfylt).isEmpty())
            .toList();
    }

    private void opprettHistorikkinnslag(Long behandlingId, Long fagsakId, SequencedCollection<LocalDateSegment<Boolean>> perioderVurdert) {
        var innslag = new Historikkinnslag.Builder()
            .medFagsakId(fagsakId)
            .medBehandlingId(behandlingId)
            .medAktør(HistorikkAktør.VEDTAKSLØSNINGEN)
            .medTittel(SkjermlenkeType.FORUTGÅENDE_MEDLEMSKAP);

        perioderVurdert.stream()
            .map(LocalDateSegment::getFom)
            .forEach(virkningstidspunkt -> innslag.addLinje(HistorikkinnslagLinjeBuilder.plainTekstLinje(
                MEDLEMSKAP_HISTORIKKINNSLAG_TEMPLATE.formatted(
                    HistorikkinnslagLinjeBuilder.format(virkningstidspunkt),
                    HistorikkinnslagLinjeBuilder.format(Utfall.OPPFYLT)
                    ))));

        historikkinnslagRepository.lagre(innslag.build());
    }

    private static StegVurdering vurder(LocalDateInterval periode, LocalDateTimeline<Landkoder> landTidslinje) {
        LocalDate virkningsdato = periode.getFomDato();
        var forutgåendePeriodeTilVurdering = new LocalDateInterval(virkningsdato.minusYears(5), virkningsdato.minusDays(1));
        var forutgåendeMedlemskapsvurdering = new LocalDateTimeline<>(forutgåendePeriodeTilVurdering, Boolean.TRUE)
            .combine(landTidslinje, ForutgåendeMedlemskapsvilkårSteg::vurderForutgåendeMedlemskap, JoinStyle.LEFT_JOIN);
        return new StegVurdering(periode, forutgåendePeriodeTilVurdering, forutgåendeMedlemskapsvurdering);
    }

    private void lagreResultatPeriodeOgOppfyllVilkår(Long behandlingId, LocalDateTimeline<Landkoder> utenlandsoppholdTidslinje, List<StegVurdering> stegVurderinger) {
        var jsonMapper = new VilkårJsonObjectMapper();

        List<ForutgåendeMedlemskapResultatPeriode> automatiskVurdering = stegVurderinger.stream()
            .map(vurdering -> ForutgåendeMedlemskapResultatPeriode.builder(DatoIntervallEntitet.fra(vurdering.periode()))
                .medGodkjent(true)
                .medManuellVurdering(false)
                .medVurdertAv("ung-sak")
                .medVurdertTidspunkt(LocalDateTime.now())
                .medRegelsporing(new Regelsporing(
                    jsonMapper.writeValueAsString(new RegelInput(utenlandsoppholdTidslinje.mapValue(Landkoder::getKode))),
                    jsonMapper.writeValueAsString(vurdering)))
                .medSkalSendeVarsel(false)
                .build())
            .toList();

        var vilkåreneOptional = vilkårResultatRepository.hentHvisEksisterer(behandlingId);
        VilkårResultatBuilder vilkårBuilder = vilkåreneOptional.map(Vilkårene::builderFraEksisterende).orElse(Vilkårene.builder());

        inngangsvilkårVurderingRepository.lagreForutgåendeMedlemskapVurderinger(behandlingId, automatiskVurdering);
        inngangsvilkårVurderingTjeneste.settForutgåendeMedlemskapsvilkårResultat(behandlingId, vilkårBuilder);
        vilkårResultatRepository.lagre(behandlingId, vilkårBuilder.build());
    }

    private static LocalDateSegment<Utfall> vurderForutgåendeMedlemskap(LocalDateInterval intervall, LocalDateSegment<Boolean> forutgåendePeriodeTilVurdering, LocalDateSegment<Landkoder> landkode) {
        if (landkode == null || landkode.getValue() == null) {
            return new LocalDateSegment<>(intervall, Utfall.IKKE_VURDERT);
        }
        if (landkode.getValue() == Landkoder.NOR) {
            return new LocalDateSegment<>(intervall, Utfall.OPPFYLT);
        }
        return new LocalDateSegment<>(intervall, Utfall.IKKE_OPPFYLT);
    }

    private LocalDateTimeline<Landkoder> lagForutgåendeMedlemskapslandTidslinje(OppgittForutgåendeMedlemskapGrunnlag grunnlag, Long fagsakId) {
        var søknadJpIder = grunnlag.getOppgittePerioder().stream()
            .map(OppgittForutgåendeMedlemskapPeriode::getJournalpostId)
            .toList();

        var mottatteSøknader = mottatteDokumentRepository.hentMottatteDokument(fagsakId, søknadJpIder);
        var nyesteSøknadJpId = mottatteSøknader.stream()
            .max(Comparator.comparing(MottattDokument::getMottattTidspunkt))
            .map(MottattDokument::getJournalpostId)
            .orElseThrow();

        var nyesteGrunnlagPeriode = grunnlag.getOppgittePerioder().stream()
            .filter(p -> p.getJournalpostId().equals(nyesteSøknadJpId))
            .findFirst()
            .orElseThrow();

        var antattBostedNorgeTidslinje = new LocalDateTimeline<>(nyesteGrunnlagPeriode.getPeriode().getFomDato(), nyesteGrunnlagPeriode.getPeriode().getTomDato(), Landkoder.NOR);

        var utenlandsoppholdTidslinje = new LocalDateTimeline<>(
            nyesteGrunnlagPeriode.getUtenlandsopphold().stream()
                .map(b -> new LocalDateSegment<>(b.getPeriode().getFomDato(), b.getPeriode().getTomDato(), b.getLand()))
                .toList());

        return utenlandsoppholdTidslinje.crossJoin(antattBostedNorgeTidslinje);
    }

    record RegelInput(LocalDateTimeline<String> bostederLandkodeTidslinje) { }

    record StegVurdering(LocalDateInterval periode, LocalDateInterval forutgåendePeriode, LocalDateTimeline<Utfall> vurdering) {}

}
