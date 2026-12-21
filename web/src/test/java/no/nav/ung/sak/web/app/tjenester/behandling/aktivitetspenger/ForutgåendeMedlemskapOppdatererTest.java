package no.nav.ung.sak.web.app.tjenester.behandling.aktivitetspenger;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.k9.felles.testutilities.sikkerhet.StaticSubjectHandler;
import no.nav.k9.felles.testutilities.sikkerhet.SubjectHandlerUtils;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.vilkår.Avslagsårsak;
import no.nav.ung.kodeverk.vilkår.ForutgåendeMedlemskapIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandling.aksjonspunkt.AksjonspunktOppdaterParameter;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriodeBuilder;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.AktivitetspengerInngangsvilkårResultatGrunnlag;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.ForutgåendeMedlemskapResultatPeriode;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.InngangsvilkårVurderingRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.BekreftErMedlemVurderingDto;
import no.nav.ung.sak.kontrakt.aktivitetspenger.vilkår.medlemskap.MedlemskapAvslagsÅrsakType;
import no.nav.ung.sak.perioder.VilkårsPerioderTilVurderingTjeneste;
import no.nav.ung.sak.trigger.ProsessTriggereRepository;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.medlemskap.ForutgåendeMedlemskapTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.navkontor.InngangsvilkårVurderingTjeneste;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(JpaExtension.class)
@ExtendWith(CdiAwareExtension.class)
class ForutgåendeMedlemskapOppdatererTest {

    private static final String SAKSBEHANDLER = "saksbehMedlemskap";

    private static final Periode PERIODE_1 = new Periode(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
    private static final Periode PERIODE_2 = new Periode(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

    @Inject
    private EntityManager entityManager;
    @Inject
    @Any
    private Instance<VilkårsPerioderTilVurderingTjeneste> perioderTilVurderingTjenester;
    @Inject
    private ForutgåendeMedlemskapTjeneste forutgåendeMedlemskapTjeneste;
    @Inject
    private HistorikkinnslagRepository historikkinnslagRepository;

    private ForutgåendeMedlemskapOppdaterer oppdaterer;

    private BehandlingRepository behandlingRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private InngangsvilkårVurderingRepository inngangsvilkårVurderingRepository;
    private Fagsak fagsak;

    @BeforeAll
    static void beforeAll() {
        SubjectHandlerUtils.useSubjectHandler(StaticSubjectHandler.class);
        SubjectHandlerUtils.setInternBruker(SAKSBEHANDLER);
    }

    @AfterAll
    static void afterAll() {
        SubjectHandlerUtils.reset();
    }

    @BeforeEach
    void setUp() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        FagsakRepository fagsakRepository = repositoryProvider.getFagsakRepository();
        behandlingRepository = repositoryProvider.getBehandlingRepository();
        vilkårResultatRepository = repositoryProvider.getVilkårResultatRepository();
        inngangsvilkårVurderingRepository = new InngangsvilkårVurderingRepository(entityManager);
        var inngangsvilkårVurderingTjeneste = new InngangsvilkårVurderingTjeneste(inngangsvilkårVurderingRepository, behandlingRepository, vilkårResultatRepository);
        oppdaterer = new ForutgåendeMedlemskapOppdaterer(perioderTilVurderingTjenester, forutgåendeMedlemskapTjeneste,
            vilkårResultatRepository, historikkinnslagRepository, inngangsvilkårVurderingRepository, inngangsvilkårVurderingTjeneste);

        fagsak = Fagsak.opprettNy(FagsakYtelseType.AKTIVITETSPENGER, new AktørId("1122334455668"), new Saksnummer("MEDLEM1"),
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        fagsakRepository.opprettNy(fagsak);
    }

    @Test
    void avslag_skal_lagres_som_manuell_vurdering_i_grunnlaget_og_settes_på_vilkåret() {
        var behandling = opprettFørstegangsbehandling(PERIODE_1, PERIODE_2);
        var dto = new BekreftErMedlemVurderingDto("ikke medlem", false, MedlemskapAvslagsÅrsakType.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP,
            List.of(PERIODE_1, PERIODE_2), "fritekst til brev");

        var vilkårTidslinje = utførOppdatering(behandling, dto);

        var vurderinger = hentMedlemskapvurderinger(behandling);
        assertThat(vurderinger).hasSize(2);
        assertThat(vurderinger).allSatisfy(v -> {
            assertThat(v.isGodkjent()).isFalse();
            assertThat(v.getIkkeOppfyltÅrsak()).isEqualTo(ForutgåendeMedlemskapIkkeOppfyltÅrsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP);
            assertThat(v.erManuellVurdering()).isTrue();
            assertThat(v.getBegrunnelse()).isEqualTo("ikke medlem");
            assertThat(v.getFritekstVurderingBrev()).isEqualTo("fritekst til brev");
            assertThat(v.getVurdertAv()).isEqualTo(SAKSBEHANDLER);
        });

        for (var periode : List.of(PERIODE_1, PERIODE_2)) {
            var vilkårPeriode = hentVilkårsperiode(vilkårTidslinje, periode);
            assertThat(vilkårPeriode.getGjeldendeUtfall()).isEqualTo(Utfall.IKKE_OPPFYLT);
            assertThat(vilkårPeriode.getErManueltVurdert()).isTrue();
            assertThat(vilkårPeriode.getAvslagsårsak()).isEqualTo(Avslagsårsak.SØKER_MANGLER_FORUTGÅENDE_MEDLEMSKAP);
            assertThat(vilkårPeriode.getBegrunnelse()).isEqualTo("ikke medlem");
        }
    }

    @Test
    void innvilgelse_skal_lagres_uten_årsak_og_fritekst() {
        var behandling = opprettFørstegangsbehandling(PERIODE_1);
        var dto = new BekreftErMedlemVurderingDto("medlem", true, null, List.of(PERIODE_1), "ignoreres ved innvilgelse");

        var vilkårTidslinje = utførOppdatering(behandling, dto);

        var vurdering = hentMedlemskapvurderinger(behandling).stream().findFirst().orElseThrow();
        assertThat(vurdering.isGodkjent()).isTrue();
        assertThat(vurdering.getIkkeOppfyltÅrsak()).isNull();
        assertThat(vurdering.getFritekstVurderingBrev()).isNull();
        assertThat(vurdering.erManuellVurdering()).isTrue();

        var vilkårPeriode = hentVilkårsperiode(vilkårTidslinje, PERIODE_1);
        assertThat(vilkårPeriode.getGjeldendeUtfall()).isEqualTo(Utfall.OPPFYLT);
        assertThat(vilkårPeriode.getErManueltVurdert()).isTrue();
        assertThat(vilkårPeriode.getAvslagsårsak()).isNull();
    }

    private LocalDateTimeline<VilkårPeriode> utførOppdatering(Behandling behandling, BekreftErMedlemVurderingDto dto) {
        var resultatBuilder = Vilkårene.builderFraEksisterende(vilkårResultatRepository.hent(behandling.getId()));
        var param = new AksjonspunktOppdaterParameter(behandling, Optional.empty(), resultatBuilder, dto);
        oppdaterer.oppdater(dto, param);
        return param.getVilkårResultatBuilder().build().getVilkårTimeline(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
    }

    private Set<ForutgåendeMedlemskapResultatPeriode> hentMedlemskapvurderinger(Behandling behandling) {
        return inngangsvilkårVurderingRepository.hentEksisterendeGrunnlag(behandling.getId())
            .map(AktivitetspengerInngangsvilkårResultatGrunnlag::hentForutgåendeMedlemskapResultatPerioder)
            .orElseThrow();
    }

    private static VilkårPeriode hentVilkårsperiode(LocalDateTimeline<VilkårPeriode> tidslinje, Periode periode) {
        return tidslinje.segmenter().stream()
            .filter(s -> s.getFom().equals(periode.getFom()) && s.getTom().equals(periode.getTom()))
            .map(s -> s.getValue())
            .findFirst()
            .orElseThrow(() -> new AssertionError("Fant ikke vilkårsperiode " + periode + " i " + tidslinje));
    }

    private Behandling opprettFørstegangsbehandling(Periode... perioder) {
        var behandling = Behandling.nyBehandlingFor(fagsak, BehandlingType.FØRSTEGANGSSØKNAD).build();
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));

        var vilkårResultatBuilder = Vilkårene.builder();
        var vilkårBuilder = vilkårResultatBuilder.hentBuilderFor(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
        for (var periode : perioder) {
            vilkårBuilder.leggTil(new VilkårPeriodeBuilder()
                .medPeriode(tilDatoIntervallEntitet(periode))
                .medUtfall(Utfall.IKKE_VURDERT));
        }
        vilkårResultatBuilder.leggTil(vilkårBuilder);
        vilkårResultatRepository.lagre(behandling.getId(), vilkårResultatBuilder.build());

        new ProsessTriggereRepository(entityManager).leggTil(behandling.getId(), Set.of(Arrays.stream(perioder)
            .map(p -> new Trigger(BehandlingÅrsakType.NY_SØKT_PERIODE, tilDatoIntervallEntitet(p)))
            .toArray(Trigger[]::new)));
        return behandling;
    }

    private static DatoIntervallEntitet tilDatoIntervallEntitet(Periode periode) {
        return DatoIntervallEntitet.fraOgMedTilOgMed(periode.getFom(), periode.getTom());
    }
}
