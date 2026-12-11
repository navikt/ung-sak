package no.nav.ung.sak.domene.behandling.steg.parallellebehandlinger;

import static no.nav.ung.kodeverk.behandling.BehandlingStegType.BEREGN_YTELSE;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.KONTROLLER_REGISTER_INNTEKT;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.NAV_KONTOR_BESLUTTER_VILKÅR;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_KOMPLETTHET;
import static no.nav.ung.kodeverk.behandling.BehandlingStegType.VURDER_VEDTAKSPRIORITET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.prosesstask.impl.ProsessTaskRepositoryImpl;
import no.nav.k9.prosesstask.impl.ProsessTaskTjenesteImpl;
import no.nav.ung.sak.domene.abakus.AbakusInMemoryInntektArbeidYtelseTjeneste;
import no.nav.ung.sak.domene.abakus.AbakusInntektArbeidYtelseTjeneste;
import no.nav.ung.sak.kontroll.RelevanteKontrollperioderUtleder;
import no.nav.ung.sak.perioder.VilkårsPerioderTilVurderingTjeneste;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import no.nav.k9.felles.testutilities.cdi.CdiAwareExtension;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.kontroll.KontrollertInntektKilde;
import no.nav.ung.kodeverk.varsel.EndringType;
import no.nav.ung.kodeverk.vedtak.IverksettingStatus;
import no.nav.ung.kodeverk.vedtak.VedtakResultatType;
import no.nav.ung.kodeverk.vilkår.Utfall;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.InternalManipulerBehandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.AksjonspunktTestSupport;
import no.nav.ung.sak.behandlingslager.behandling.historikk.Historikkinnslag;
import no.nav.ung.sak.behandlingslager.behandling.historikk.HistorikkinnslagRepository;
import no.nav.ung.sak.behandlingslager.behandling.kontroll.ParallelleBehandlingerRepository;
import no.nav.ung.sak.behandlingslager.behandling.personopplysning.PersonopplysningRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.behandling.startdato.StartdatoRepository;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtak;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårBuilder;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.Vilkårene;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.periode.VilkårPeriode;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.KontrollertInntektPeriode;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.TilkjentYtelseRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseRepository;
import no.nav.ung.sak.behandlingslager.uttalelse.UttalelseV2;
import no.nav.ung.sak.db.util.JpaExtension;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontroll.KontrollerteInntektperioderTjeneste;
import no.nav.ung.sak.test.util.UnitTestLookupInstanceImpl;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.typer.JournalpostId;

@ExtendWith(CdiAwareExtension.class)
@ExtendWith(JpaExtension.class)
class SynkroniserÅpneBehandlingerTjenesteTest {

    private static final DatoIntervallEntitet AUGUST = DatoIntervallEntitet.fraOgMedTilOgMed(LocalDate.of(2025, 8, 1), LocalDate.of(2025, 8, 31));

    @Inject
    private EntityManager entityManager;

    private BehandlingRepository behandlingRepository;
    private BehandlingVedtakRepository behandlingVedtakRepository;
    private VilkårResultatRepository vilkårResultatRepository;
    private UttalelseRepository uttalelseRepository;
    private TilkjentYtelseRepository tilkjentYtelseRepository;
    private HistorikkinnslagRepository historikkinnslagRepository;

    private YtelsesgrunnlagSynkroniserer ytelsesgrunnlagSynkroniserer;
    private KontrollerteInntektperioderTjeneste kontrollerteInntektperioderTjeneste;
    private VilkårsPerioderTilVurderingTjeneste vilkårsPerioderTilVurderingTjeneste;
    private RelevanteKontrollperioderUtleder relevanteKontrollperioderUtleder;

    private SynkroniserÅpneBehandlingerTjeneste tjeneste;
    @Inject
    private AbakusInntektArbeidYtelseTjeneste abakusInntektArbeidYtelseTjeneste;
    private ProsessTaskTjeneste prosessTaskTjeneste;


    private Behandling førstegangsbehandling;
    private LocalDate fagsakFom;
    private LocalDateTime nesteVedtakstidspunkt = LocalDateTime.now().minusDays(1);

    @BeforeEach
    void setUp() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        behandlingRepository = repositoryProvider.getBehandlingRepository();
        behandlingVedtakRepository = new BehandlingVedtakRepository(entityManager, behandlingRepository);
        vilkårResultatRepository = new VilkårResultatRepository(entityManager);
        uttalelseRepository = new UttalelseRepository(entityManager);
        tilkjentYtelseRepository = new TilkjentYtelseRepository(entityManager);
        historikkinnslagRepository = new HistorikkinnslagRepository(entityManager);
        ytelsesgrunnlagSynkroniserer = mock(YtelsesgrunnlagSynkroniserer.class);
        prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
        var parallelleBehandlingerRepository = new ParallelleBehandlingerRepository(entityManager);
        var behandlingskontrollTjeneste = VurderVedtaksprioritetStegTest.behandlingskontrollMedModell(
            Stream.concat(Stream.of(NAV_KONTOR_BESLUTTER_VILKÅR),
                VurderVedtaksprioritetStegTest.MODELL_MED_VENTEPUNKT_FOR_VEDTAKSPRIORITET.stream()).toList());
        kontrollerteInntektperioderTjeneste = mock(KontrollerteInntektperioderTjeneste.class);
        vilkårsPerioderTilVurderingTjeneste = mock(VilkårsPerioderTilVurderingTjeneste.class);
        relevanteKontrollperioderUtleder = mock(RelevanteKontrollperioderUtleder.class);

        tjeneste = new SynkroniserÅpneBehandlingerTjeneste(behandlingRepository, parallelleBehandlingerRepository,
            new VedtaksprioritetTjeneste(parallelleBehandlingerRepository, behandlingskontrollTjeneste, new UnitTestLookupInstanceImpl<>(vilkårsPerioderTilVurderingTjeneste), vilkårResultatRepository, relevanteKontrollperioderUtleder),
            historikkinnslagRepository, behandlingVedtakRepository, vilkårResultatRepository, uttalelseRepository, tilkjentYtelseRepository,
            new StartdatoRepository(entityManager), new PersonopplysningRepository(entityManager),
            new UnitTestLookupInstanceImpl<>(ytelsesgrunnlagSynkroniserer), behandlingskontrollTjeneste, kontrollerteInntektperioderTjeneste,
            abakusInntektArbeidYtelseTjeneste, prosessTaskTjeneste
            );

        førstegangsbehandling = TestScenarioBuilder.builderMedSøknad().lagre(repositoryProvider);
        fagsakFom = førstegangsbehandling.getFagsak().getPeriode().getFomDato();
        avslutt(førstegangsbehandling);
    }

    @Test
    void kontrollbehandling_får_vedtatte_data_fra_ordinær_behandling_og_beholder_egne_kontrolldata() {
        var kontroll = nyBehandling(BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        lagreVilkår(kontroll, fagsakFom.plusMonths(6));
        lagreUttalelse(kontroll, EndringType.ENDRET_STARTDATO, 1);
        lagreUttalelse(kontroll, EndringType.ENDRET_INNTEKT, 2);
        tilkjentYtelseRepository.lagre(kontroll.getId(), List.of(kontrollperiode(BigDecimal.TEN)));

        var revurdering = nyBehandling(BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        lagreVilkår(revurdering, fagsakFom.plusMonths(3));
        lagreUttalelse(revurdering, EndringType.ENDRET_PERIODE, 3);
        lagreUttalelse(revurdering, EndringType.ENDRET_INNTEKT, 4);
        tilkjentYtelseRepository.lagre(revurdering.getId(), List.of(kontrollperiode(BigDecimal.ONE)));
        avslutt(revurdering);

        tjeneste.synkroniser(kontroll);

        assertThat(vilkårsperiode(kontroll).getPeriode()).isEqualTo(DatoIntervallEntitet.fraOgMedTilOgMed(fagsakFom, fagsakFom.plusMonths(3)));
        assertThat(uttalelseRepository.hentUttalelser(kontroll.getId(), EndringType.values()))
            .extracting(UttalelseV2::getType, UttalelseV2::getSvarJournalpostId)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(EndringType.ENDRET_PERIODE, new JournalpostId(3L)),
                org.assertj.core.groups.Tuple.tuple(EndringType.ENDRET_INNTEKT, new JournalpostId(2L)));
        assertThat(kontrollertInntekt(kontroll)).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(behandlingRepository.hentBehandling(kontroll.getId()).getOriginalBehandlingId()).contains(revurdering.getId());
        verify(ytelsesgrunnlagSynkroniserer).erstattYtelsesgrunnlagFraOrdinærBehandling(revurdering.getId(), kontroll.getId());
        assertThat(historikkinnslagRepository.hent(kontroll.getId())).extracting(Historikkinnslag::getTittel)
            .contains(SynkroniserÅpneBehandlingerTjeneste.HISTORIKK_TITTEL);
        verifyNoInteractions(kontrollerteInntektperioderTjeneste);
    }

    @Test
    void kontrollbehandling_i_kontroll_av_inntekt_fjerner_kontrollperioder_som_ikke_er_relevante_etter_kopiering() {
        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        var revurdering = nyBehandling(BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(revurdering);

        tjeneste.synkroniser(kontroll);

        verify(kontrollerteInntektperioderTjeneste).fjernPerioderSomIkkeErRelevanteForKontroll(kontroll.getId());
    }

    @Test
    void ordinær_behandling_får_bare_kontrolldata_fra_kontrollbehandling() {
        var revurdering = nyBehandling(BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        settPåVentIVentepunktForVedtaksprioritet(revurdering);
        lagreVilkår(revurdering, fagsakFom.plusMonths(3));
        lagreUttalelse(revurdering, EndringType.ENDRET_PERIODE, 1);
        lagreUttalelse(revurdering, EndringType.ENDRET_INNTEKT, 2);
        tilkjentYtelseRepository.lagre(revurdering.getId(), List.of(kontrollperiode(BigDecimal.ONE)));

        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        lagreVilkår(kontroll, fagsakFom.plusMonths(6));
        lagreUttalelse(kontroll, EndringType.ENDRET_STARTDATO, 3);
        lagreUttalelse(kontroll, EndringType.ENDRET_INNTEKT, 4);
        tilkjentYtelseRepository.lagre(kontroll.getId(), List.of(kontrollperiode(BigDecimal.TEN)));
        avslutt(kontroll);

        tjeneste.synkroniser(revurdering);

        assertThat(kontrollertInntekt(revurdering)).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(uttalelseRepository.hentUttalelser(revurdering.getId(), EndringType.values()))
            .extracting(UttalelseV2::getType, UttalelseV2::getSvarJournalpostId)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(EndringType.ENDRET_PERIODE, new JournalpostId(1L)),
                org.assertj.core.groups.Tuple.tuple(EndringType.ENDRET_INNTEKT, new JournalpostId(4L)));
        assertThat(vilkårsperiode(revurdering).getPeriode()).isEqualTo(DatoIntervallEntitet.fraOgMedTilOgMed(fagsakFom, fagsakFom.plusMonths(3)));
        assertThat(behandlingRepository.hentBehandling(revurdering.getId()).getOriginalBehandlingId()).contains(kontroll.getId());
        verifyNoInteractions(ytelsesgrunnlagSynkroniserer);
        verify(kontrollerteInntektperioderTjeneste).fjernPerioderSomIkkeErRelevanteForKontroll(revurdering.getId());
    }

    @Test
    void revurdering_hos_nav_kontor_beslutter_synkroniseres_med_avsluttet_kontrollbehandling() {
        var repositoryProvider = new BehandlingRepositoryProvider(entityManager);
        førstegangsbehandling = TestScenarioBuilder.builderMedSøknad(FagsakYtelseType.AKTIVITETSPENGER).lagre(repositoryProvider);
        avslutt(førstegangsbehandling);
        var revurdering = nyBehandling(BehandlingType.REVURDERING, NAV_KONTOR_BESLUTTER_VILKÅR);
        new AksjonspunktTestSupport().leggTilAksjonspunkt(revurdering, AksjonspunktDefinisjon.NAV_KONTOR_BESLUTTER_VILKÅR, NAV_KONTOR_BESLUTTER_VILKÅR);
        tilkjentYtelseRepository.lagre(revurdering.getId(), List.of(kontrollperiode(BigDecimal.ONE)));
        lagreOgFlush(revurdering);

        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        tilkjentYtelseRepository.lagre(kontroll.getId(), List.of(kontrollperiode(BigDecimal.TEN)));
        lagreUttalelse(kontroll, EndringType.ENDRET_INNTEKT, 4);
        avslutt(kontroll);

        tjeneste.synkroniser(revurdering);
        entityManager.flush();
        entityManager.clear();

        var oppdatert = behandlingRepository.hentBehandling(revurdering.getId());
        assertThat(oppdatert.getOriginalBehandlingId()).contains(kontroll.getId());
        assertThat(oppdatert.getStatus()).isEqualTo(BehandlingStatus.NAV_KONTOR_BESLUTTER_VILKÅR);
        assertThat(oppdatert.getAktivtBehandlingSteg()).isEqualTo(NAV_KONTOR_BESLUTTER_VILKÅR);
        assertThat(oppdatert.harÅpentAksjonspunktMedType(AksjonspunktDefinisjon.NAV_KONTOR_BESLUTTER_VILKÅR)).isTrue();
        assertThat(kontrollertInntekt(oppdatert)).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(uttalelseRepository.hentUttalelser(oppdatert.getId(), EndringType.ENDRET_INNTEKT))
            .extracting(UttalelseV2::getSvarJournalpostId).containsExactly(new JournalpostId(4L));
        verifyNoInteractions(kontrollerteInntektperioderTjeneste);
    }

    @Test
    void kontrollperiodene_i_ordinær_behandling_fjernes_når_kontrollbehandlingen_ikke_har_kontrollperioder() {
        var revurdering = nyBehandling(BehandlingType.REVURDERING, VURDER_KOMPLETTHET);
        tilkjentYtelseRepository.lagre(revurdering.getId(), List.of(kontrollperiode(BigDecimal.ONE)));
        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        avslutt(kontroll);

        tjeneste.synkroniser(revurdering);

        assertThat(tilkjentYtelseRepository.hentKontrollertInntektPerioder(revurdering.getId())).isEmpty();
    }

    @Test
    void endrer_ingenting_når_behandlingen_bygger_på_siste_vedtak() {
        var kontroll = nyBehandling(BehandlingType.KONTROLL, VURDER_KOMPLETTHET);
        tilkjentYtelseRepository.lagre(kontroll.getId(), List.of(kontrollperiode(BigDecimal.TEN)));

        tjeneste.synkroniser(kontroll);

        assertThat(behandlingRepository.hentBehandling(kontroll.getId()).getOriginalBehandlingId()).contains(førstegangsbehandling.getId());
        assertThat(kontrollertInntekt(kontroll)).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(historikkinnslagRepository.hent(kontroll.getId())).isEmpty();
        verifyNoInteractions(ytelsesgrunnlagSynkroniserer);
        verifyNoInteractions(kontrollerteInntektperioderTjeneste);
    }

    @Test
    void henlagt_kontrollbehandling_blir_ikke_kilde() {
        var revurdering = nyBehandling(BehandlingType.REVURDERING, VURDER_VEDTAKSPRIORITET);
        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        lagreUttalelse(kontroll, EndringType.ENDRET_INNTEKT, 1);
        tilkjentYtelseRepository.lagre(kontroll.getId(), List.of(kontrollperiode(BigDecimal.TEN)));
        henlegg(kontroll);

        tjeneste.synkroniser(revurdering);

        assertThat(behandlingRepository.hentBehandling(revurdering.getId()).getOriginalBehandlingId()).contains(førstegangsbehandling.getId());
        assertThat(tilkjentYtelseRepository.hentKontrollertInntektPerioder(revurdering.getId())).isEmpty();
        assertThat(uttalelseRepository.hentUttalelser(revurdering.getId(), EndringType.values())).isEmpty();
    }

    @Test
    void feiler_når_behandling_som_ikke_bygger_på_siste_vedtak_har_vedtaksprioritet() {
        var revurdering = nyBehandling(BehandlingType.REVURDERING, BEREGN_YTELSE);
        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        avslutt(kontroll);

        assertThatThrownBy(() -> tjeneste.synkroniser(revurdering))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(String.valueOf(revurdering.getId()));

        assertThat(behandlingRepository.hentBehandling(revurdering.getId()).getOriginalBehandlingId()).contains(førstegangsbehandling.getId());
    }

    @Test
    void feiler_når_behandlingen_er_avsluttet() {
        var kontroll = nyBehandling(BehandlingType.KONTROLL, KONTROLLER_REGISTER_INNTEKT);
        henlegg(kontroll);
        var revurdering = nyBehandling(BehandlingType.REVURDERING, KONTROLLER_REGISTER_INNTEKT);
        avslutt(revurdering);

        assertThatThrownBy(() -> tjeneste.synkroniser(kontroll))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("er avsluttet");
    }

    private void henlegg(Behandling behandling) {
        behandling.setBehandlingResultatType(BehandlingResultatType.HENLAGT_MASKINELT);
        behandling.avsluttBehandling();
        lagreOgFlush(behandling);
    }

    private VilkårPeriode vilkårsperiode(Behandling behandling) {
        var perioder = vilkårResultatRepository.hentHvisEksisterer(behandling.getId()).orElseThrow()
            .getVilkår(VilkårType.UNGDOMSPROGRAMVILKÅRET).orElseThrow()
            .getPerioder();
        assertThat(perioder).hasSize(1);
        return perioder.getFirst();
    }

    private BigDecimal kontrollertInntekt(Behandling behandling) {
        var perioder = tilkjentYtelseRepository.hentKontrollertInntektPerioder(behandling.getId()).orElseThrow().getPerioder();
        assertThat(perioder).hasSize(1);
        return perioder.getFirst().getInntekt();
    }

    private void lagreVilkår(Behandling behandling, LocalDate tom) {
        var vilkårBuilder = new VilkårBuilder(VilkårType.UNGDOMSPROGRAMVILKÅRET);
        vilkårBuilder.leggTil(vilkårBuilder.hentBuilderFor(fagsakFom, tom).medUtfall(Utfall.OPPFYLT));
        vilkårResultatRepository.lagre(behandling.getId(), Vilkårene.builder().leggTil(vilkårBuilder).build());
    }

    private void lagreUttalelse(Behandling behandling, EndringType type, long journalpostId) {
        uttalelseRepository.lagre(behandling.getId(),
            new UttalelseV2(true, "Begrunnelse", AUGUST, new JournalpostId(journalpostId), type, UUID.randomUUID()));
    }

    private static KontrollertInntektPeriode kontrollperiode(BigDecimal inntekt) {
        return KontrollertInntektPeriode.ny()
            .medPeriode(AUGUST)
            .medInntekt(inntekt)
            .medKilde(KontrollertInntektKilde.REGISTER)
            .build();
    }

    private void settPåVentIVentepunktForVedtaksprioritet(Behandling behandling) {
        new AksjonspunktTestSupport().leggTilAksjonspunkt(behandling, AksjonspunktDefinisjon.AUTO_SATT_PÅ_VENT_VEDTAKSPRIORITET, VURDER_VEDTAKSPRIORITET);
        lagreOgFlush(behandling);
    }

    private Behandling nyBehandling(BehandlingType type, BehandlingStegType aktivtSteg) {
        var behandling = Behandling.fraTidligereBehandling(førstegangsbehandling, type).build();
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        new InternalManipulerBehandling().forceOppdaterBehandlingSteg(behandling, aktivtSteg);
        lagreOgFlush(behandling);
        return behandling;
    }

    private void avslutt(Behandling behandling) {
        nesteVedtakstidspunkt = nesteVedtakstidspunkt.plusMinutes(1);
        var vedtak = BehandlingVedtak.builder(behandling.getId())
            .medVedtakstidspunkt(nesteVedtakstidspunkt)
            .medAnsvarligSaksbehandler("Z000000")
            .medVedtakResultatType(VedtakResultatType.INNVILGET)
            .medIverksettingStatus(IverksettingStatus.IVERKSATT)
            .build();
        behandlingVedtakRepository.lagre(vedtak, behandlingRepository.taSkriveLås(behandling));
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        behandling.avsluttBehandling();
        lagreOgFlush(behandling);
    }

    private void lagreOgFlush(Behandling behandling) {
        behandlingRepository.lagre(behandling, behandlingRepository.taSkriveLås(behandling));
        entityManager.flush();
    }
}
