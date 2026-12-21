package no.nav.ung.sak.web.app.tjenester.behandling;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.kontroll.KontrollertInntektKilde;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker;
import no.nav.ung.sak.behandling.revurdering.GrunnlagKopierer;
import no.nav.ung.sak.behandling.revurdering.RevurderingTjeneste;
import no.nav.ung.sak.behandling.revurdering.RevurderingTjenesteFelles;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.personopplysning.PersonopplysningRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.startdato.StartdatoRepository;
import no.nav.ung.sak.behandlingslager.behandling.startdato.SøktStartdato;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtak;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårBuilder;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriodeBuilder;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.KontrollertInntektPeriode;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.klage.domenetjenester.KlageVurderingTjeneste;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.test.util.UnitTestLookupInstanceImpl;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.trigger.ProsessTriggere;
import no.nav.ung.sak.trigger.ProsessTriggereRepository;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Periode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class BehandlingsoppretterTjenesteTest {

    private BehandlingsoppretterTjeneste behandlingsoppretterTjeneste;

    @Inject
    private BehandlingRepository behandlingRepository;

    @Inject
    private BehandlingRepositoryProvider repositoryProvider;

    @Inject
    private ProsessTriggereRepository prosessTriggereRepository;

    @Inject
    private BehandlingVedtakRepository behandlingVedtakRepository;

    @Inject
    private BehandlingskontrollTjeneste behandlingskontrollTjeneste;

    @Inject
    private KlageVurderingTjeneste klageVurderingTjeneste;

    @Inject
    private HistorikkinnslagRepository historikkinnslagRepository;

    @Inject
    private TilkjentYtelseRepository tilkjentYtelseRepository;

    @Inject
    private VilkårResultatRepository vilkårResultatRepository;

    @Inject
    private StartdatoRepository startdatoRepository;

    @Inject
    private PersonopplysningRepository personopplysningRepository;

    @Inject
    @Any
    private Instance<GyldigePerioderForRevurderingPrÅrsakUtleder> gyldigePerioderForRevurderingUtledere;

    @Inject
    private RevurderingTjenesteFelles revurderingTjenesteFelles;

    @Inject
    @Any
    private Instance<GrunnlagKopierer> grunnlagKopierere;

    private Behandling behandling;
    private BehandlendeEnhetTjeneste behandlendeEnhetTjeneste;

    @BeforeEach
    void setUp() {
        behandlendeEnhetTjeneste = Mockito.mock(BehandlendeEnhetTjeneste.class);
        when(behandlendeEnhetTjeneste.finnBehandlendeEnheterFor(any())).thenReturn(Map.of(BehandlingDel.SENTRAL, new OrganisasjonsEnhet("1234", "Nav Test")));
        when(behandlendeEnhetTjeneste.finnBehandlendeEnhetFor(any(), any())).thenReturn(new OrganisasjonsEnhet("1234", "Nav Test"));
        var revurderingTjeneste = new RevurderingTjeneste(behandlingskontrollTjeneste, revurderingTjenesteFelles, grunnlagKopierere, historikkinnslagRepository,
            prosessTriggereRepository, repositoryProvider.getBehandlingAnsvarligRepository(), behandlendeEnhetTjeneste);
        behandlingsoppretterTjeneste = new BehandlingsoppretterTjeneste(repositoryProvider, behandlendeEnhetTjeneste, gyldigePerioderForRevurderingUtledere, behandlingskontrollTjeneste, klageVurderingTjeneste, personopplysningRepository, historikkinnslagRepository,
            new UnitTestLookupInstanceImpl<>(revurderingTjeneste));
    }

    @Test
    void skalOppretteProsesstriggerNårPeriodeErOppgitt() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.UNGDOMSYTELSE);
        Fagsak fagsak = behandling.getFagsak();
        var periode = fagsak.getPeriode();

        tilkjentYtelseRepository.lagre(behandling.getId(), List.of(
            KontrollertInntektPeriode.ny().medPeriode(periode).medInntekt(BigDecimal.ZERO).medKilde(KontrollertInntektKilde.REGISTER).build()
        ));

        var revurdering = behandlingsoppretterTjeneste.opprettManuellRevurdering(fagsak, BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT, Optional.of(periode));
        assertTrue(revurdering.erRevurdering());

        Optional<ProsessTriggere> prosessTriggere = prosessTriggereRepository.hentGrunnlag(revurdering.getId());
        assertTrue(prosessTriggere.isPresent());

        Set<Trigger> triggere = prosessTriggere.get().getTriggere();
        assertEquals(1, triggere.size());
        assertEquals(triggere.iterator().next().getPeriode(), periode);
    }

    @Test
    void skalOppretteProsesstriggerNårPeriodeIkkeErOppgitt() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.UNGDOMSYTELSE);
        Fagsak fagsak = behandling.getFagsak();
        var revurdering = behandlingsoppretterTjeneste.opprettManuellRevurdering(fagsak, BehandlingÅrsakType.RE_SATS_ENDRING, Optional.empty());
        assertTrue(revurdering.erRevurdering());

        Optional<ProsessTriggere> prosessTriggere = prosessTriggereRepository.hentGrunnlag(revurdering.getId());
        assertTrue(prosessTriggere.isPresent());

        Set<Trigger> triggere = prosessTriggere.get().getTriggere();
        assertEquals(1, triggere.size());
        assertEquals(triggere.iterator().next().getPeriode(), fagsak.getPeriode());
    }

    @Test
    void skalBrukePeriodeFraNyesteVirkningstidspunktNårPeriodeIkkeErOppgitt() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom, fom.plusDays(1));
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.OPPFYLT));

        assertEquals(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom), opprettMedlemskapsrevurderingOgHentTriggerperiode());
    }

    @Test
    void skalBrukeHelePeriodenFraVirkningstidspunktNårVilkårsperiodenErDelt() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom);
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_OPPFYLT));

        assertEquals(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom), opprettMedlemskapsrevurderingOgHentTriggerperiode());
    }

    @Test
    void skalHoppeOverIkkeRelevantMedlemskapsperiode() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom);
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_RELEVANT));

        assertEquals(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom), opprettMedlemskapsrevurderingOgHentTriggerperiode());
    }

    @Test
    void skalBrukeNyesteMedlemskapsperiodeSelvOmDenErAvslått() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom, fom.plusDays(1));
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_OPPFYLT));

        assertEquals(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom), opprettMedlemskapsrevurderingOgHentTriggerperiode());
    }

    @Test
    void skalBrukeNySøktPeriodeIÅpenRevurdering() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom);
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom)).medUtfall(Utfall.OPPFYLT));

        behandling = behandlingsoppretterTjeneste.opprettManuellRevurdering(behandling.getFagsak(), BehandlingÅrsakType.RE_SATS_ENDRING, Optional.empty());
        lagreStartdatoer(fom.plusDays(1));
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_VURDERT));

        assertEquals(List.of(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom).tilPeriode()), hentGyldigeMedlemskapsperioder());
    }

    @Test
    void skalSeBortFraHenlagtRevurdering() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom);
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom)).medUtfall(Utfall.OPPFYLT));

        behandling = behandlingsoppretterTjeneste.opprettManuellRevurdering(behandling.getFagsak(), BehandlingÅrsakType.RE_SATS_ENDRING, Optional.empty());
        lagreStartdatoer(fom.plusDays(1));
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_VURDERT));
        behandling.setBehandlingResultatType(BehandlingResultatType.HENLAGT_FEILOPPRETTET);
        behandling.avsluttBehandling();
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));

        assertEquals(List.of(DatoIntervallEntitet.fraOgMedTilOgMed(fom, tom).tilPeriode()), hentGyldigeMedlemskapsperioder());
    }

    @Test
    void skalIkkeGiMedlemskapsperiodeNårNyesteVirkningstidspunktIkkeErRelevant() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        var fom = behandling.getFagsak().getPeriode().getFomDato();
        var tom = behandling.getFagsak().getPeriode().getTomDato();
        lagreStartdatoer(fom, fom.plusDays(1));
        lagreMedlemskapsvilkår(
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom, fom)).medUtfall(Utfall.OPPFYLT),
            new VilkårPeriodeBuilder().medPeriode(DatoIntervallEntitet.fraOgMedTilOgMed(fom.plusDays(1), tom)).medUtfall(Utfall.IKKE_RELEVANT));

        assertTrue(hentGyldigeMedlemskapsperioder().isEmpty());
    }

    @Test
    void skalBareTillateEndretForutgåendeMedlemskapNårBehandlingErÅpen() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        Fagsak fagsak = behandling.getFagsak();
        lagreStartdatoer(fagsak.getPeriode().getFomDato());
        opprettVilkår(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET, behandling, fagsak.getPeriode());
        var revurdering = behandlingsoppretterTjeneste.opprettManuellRevurdering(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, Optional.empty());
        var klage = behandlingsoppretterTjeneste.opprettKlageBehandling(fagsak);

        assertTrue(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            revurdering, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP));
        assertFalse(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            klage, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP));
        assertFalse(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            revurdering, BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT));

        revurdering.avsluttBehandling();
        behandlingRepository.lagre(revurdering, behandlingRepository.taSkriveLås(revurdering));

        assertFalse(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            revurdering, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP));
    }

    @Test
    void skalReturnerePerioderMedGjennomfortKontroll() {
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.UNGDOMSYTELSE);
        Fagsak fagsak = behandling.getFagsak();
        var perioderMedGjennomfortKontroll = behandlingsoppretterTjeneste.finnGyldigeVurderingsperioderPrÅrsak(fagsak);
        assertNotNull(perioderMedGjennomfortKontroll);
        assertTrue(perioderMedGjennomfortKontroll.stream().anyMatch(it -> it.årsak() == BehandlingÅrsakType.RE_KONTROLL_REGISTER_INNTEKT));
    }

    @ParameterizedTest
    @EnumSource(value = VilkårType.class, names = {"BOSTEDSVILKÅR", "ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR"})
    void skalOppretteRevurderingForVilkårsavklaringNårPeriodeErInnenfor(VilkårType vilkårType) {
        var årsak = VilkårsavklaringÅrsaker.avklaringsårsakFor(vilkårType).orElseThrow();
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        Fagsak fagsak = behandling.getFagsak();
        var fagsakPeriode = fagsak.getPeriode();

        opprettVilkår(vilkårType, behandling, fagsakPeriode);

        var revurdering = behandlingsoppretterTjeneste.opprettManuellRevurdering(fagsak, årsak, Optional.of(fagsakPeriode));
        assertTrue(revurdering.erRevurdering());

        Optional<ProsessTriggere> prosessTriggere = prosessTriggereRepository.hentGrunnlag(revurdering.getId());
        assertTrue(prosessTriggere.isPresent());
        Set<Trigger> triggere = prosessTriggere.get().getTriggere();
        assertEquals(1, triggere.size());
        assertEquals(triggere.iterator().next().getPeriode(), fagsakPeriode);
    }

    @ParameterizedTest
    @EnumSource(value = VilkårType.class, names = {"BOSTEDSVILKÅR", "ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR"})
    void skalFeileForVilkårsavklaringNårPeriodeErOppgittOgUtenforVilkårsperioder(VilkårType vilkårType) {
        var årsak = no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker.avklaringsårsakFor(vilkårType).orElseThrow();
        behandling = opprettRevurderingsKandidat(FagsakYtelseType.AKTIVITETSPENGER);
        Fagsak fagsak = behandling.getFagsak();
        var fagsakPeriode = fagsak.getPeriode();

        opprettVilkår(vilkårType, behandling, fagsakPeriode);

        var periodeUtenfor = DatoIntervallEntitet.fraOgMedTilOgMed(
            fagsakPeriode.getTomDato().plusDays(1), fagsakPeriode.getTomDato().plusDays(30));

        assertThrows(IllegalArgumentException.class, () ->
            behandlingsoppretterTjeneste.opprettManuellRevurdering(fagsak, årsak, Optional.of(periodeUtenfor)));
    }

    private Behandling opprettRevurderingsKandidat(FagsakYtelseType ytelseType) {
        var scenario = TestScenarioBuilder.builderMedSøknad(ytelseType);
        var b = scenario.lagre(repositoryProvider);
        final BehandlingVedtak behandlingVedtak = BehandlingVedtak.builder(b.getId())
            .medAnsvarligSaksbehandler("asdf").build();
        b.avsluttBehandling();
        behandlingRepository.lagre(b, behandlingRepository.taSkriveLås(b));
        behandlingVedtakRepository.lagre(behandlingVedtak, behandlingRepository.taSkriveLås(b));
        return b;
    }

    private void lagreStartdatoer(LocalDate... startdatoer) {
        startdatoRepository.lagre(behandling.getId(), Arrays.stream(startdatoer)
            .map(it -> new SøktStartdato(it, new JournalpostId("1" + it.toEpochDay())))
            .toList());
    }

    private void lagreMedlemskapsvilkår(VilkårPeriodeBuilder... perioder) {
        var vilkårBuilder = new VilkårBuilder(VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET);
        Arrays.stream(perioder).forEach(vilkårBuilder::leggTil);
        vilkårResultatRepository.lagre(behandling.getId(), Vilkårene.builder().leggTil(vilkårBuilder).build());
    }

    private List<Periode> hentGyldigeMedlemskapsperioder() {
        return behandlingsoppretterTjeneste.finnGyldigeVurderingsperioderPrÅrsak(behandling.getFagsak()).stream()
            .filter(it -> it.årsak() == BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP)
            .flatMap(it -> it.perioder().stream())
            .toList();
    }

    private DatoIntervallEntitet opprettMedlemskapsrevurderingOgHentTriggerperiode() {
        var revurdering = behandlingsoppretterTjeneste.opprettManuellRevurdering(
            behandling.getFagsak(), BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, Optional.empty());
        var triggere = prosessTriggereRepository.hentGrunnlag(revurdering.getId()).orElseThrow().getTriggere();
        assertEquals(1, triggere.size());
        return triggere.iterator().next().getPeriode();
    }

    private void opprettVilkår(VilkårType vilkårType, Behandling behandling, DatoIntervallEntitet periode) {
        var vilkårene = Vilkårene.builder()
            .leggTil(new VilkårBuilder(vilkårType)
                .leggTil(new VilkårPeriodeBuilder().medPeriode(periode).medUtfall(Utfall.OPPFYLT)))
            .build();
        vilkårResultatRepository.lagre(behandling.getId(), vilkårene);
    }
}
