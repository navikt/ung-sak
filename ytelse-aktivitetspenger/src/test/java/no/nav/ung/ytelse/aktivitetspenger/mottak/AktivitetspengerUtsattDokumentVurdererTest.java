package no.nav.ung.ytelse.aktivitetspenger.mottak;

import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.type.Periode;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.mottak.dokumentmottak.SøknadParser;
import no.nav.ung.sak.mottak.dokumentmottak.UtsattDokumentVurdering;
import no.nav.ung.sak.perioder.ProsessTriggerPeriodeUtleder;
import no.nav.ung.sak.test.util.UnitTestLookupInstanceImpl;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AktivitetspengerUtsattDokumentVurdererTest {

    private static final LocalDate JAN_1 = LocalDate.of(2027, 1, 1);
    private static final LocalDate JAN_10 = LocalDate.of(2027, 1, 10);
    private static final LocalDate JAN_15 = LocalDate.of(2027, 1, 15);
    private static final LocalDate JAN_20 = LocalDate.of(2027, 1, 20);
    private static final LocalDate JAN_31 = LocalDate.of(2027, 1, 31);

    @Mock
    private BehandlingRepository behandlingRepository;
    @Mock
    private ProsessTriggerPeriodeUtleder prosessTriggerPeriodeUtleder;
    @Mock
    private SøknadParser søknadParser;
    @Mock
    private Fagsak fagsak;

    private AktivitetspengerUtsattDokumentVurderer vurderer;
    private long journalpostId;

    @BeforeEach
    void setUp() {
        vurderer = new AktivitetspengerUtsattDokumentVurderer(behandlingRepository,
            new UnitTestLookupInstanceImpl<>(prosessTriggerPeriodeUtleder), søknadParser);
        when(fagsak.getId()).thenReturn(1L);
        when(fagsak.getYtelseType()).thenReturn(FagsakYtelseType.AKTIVITETSPENGER);
    }

    @ParameterizedTest
    @MethodSource("alleRelevanteÅrsaker")
    void skal_ikke_utsette_når_søknadsperioden_overlapper_hver_relevant_årsak(BehandlingÅrsakType årsak) {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(årsak)));
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ikke_utsette_når_relevant_årsak_finnes_sammen_med_irrelevant_årsak() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20,
            Set.of(BehandlingÅrsakType.ENDRET_BOSTED, BehandlingÅrsakType.NY_SØKT_PERIODE)));
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ikke_utsette_for_overlapp_med_irrelevant_årsak() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.NY_SØKT_PERIODE)));
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ikke_utsette_når_det_ikke_finnes_aktive_behandlinger() {
        when(behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(1L)).thenReturn(List.of());
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));

        verifyNoInteractions(prosessTriggerPeriodeUtleder);
        verify(søknadParser).parseSøknad(søknad);
    }

    @Test
    void skal_ikke_utsette_når_aktiv_behandling_ikke_har_triggerperioder() {
        aktiveBehandlinger(behandling(10L, true));
        tidslinje(10L, LocalDateTimeline.empty());
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ikke_utsette_når_aktiv_behandling_bare_har_tomt_årsakssett() {
        aktiveBehandlinger(behandling(10L, true));
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of()));
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ikke_utsette_både_ved_fullt_og_delvis_periodetreff() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(JAN_1, JAN_10, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)),
            new LocalDateSegment<>(JAN_15, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_AKTIVITET)))));
        var fulltTreff = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);
        var delvisTreff = søknad(DokumentStatus.MOTTATT, JAN_10, JAN_20);

        assertVurdering(List.of(), List.of(fulltTreff, delvisTreff),
            vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(fulltTreff, delvisTreff)));
    }

    @ParameterizedTest
    @CsvSource({
        "2027-01-01, 2027-01-10, false",
        "2027-01-20, 2027-01-31, false",
        "2027-01-01, 2027-01-09, true",
        "2027-01-21, 2027-01-31, true"
    })
    void skal_utsette_bare_når_søknadsperioden_ikke_overlapper(LocalDate fra, LocalDate til, boolean skalUtsettes) {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        var dokument = søknad(DokumentStatus.MOTTATT, fra, til);

        var vurdering = vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(dokument));

        assertVurdering(skalUtsettes ? List.of(dokument) : List.of(), skalUtsettes ? List.of() : List.of(dokument),
            vurdering);
    }

    @Test
    void skal_vurdere_flere_søknader_med_ulike_perioder_i_samme_kall() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        var treffer = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);
        var utenTreff = søknad(DokumentStatus.MOTTATT, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));

        assertVurdering(List.of(utenTreff), List.of(treffer),
            vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(treffer, utenTreff)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void skal_ikke_utsette_når_behandlingers_triggerperioder_overlapper(boolean relevantFørst) {
        var relevantBehandling = behandling(10L, true);
        var annenBehandling = behandling(20L, true);
        if (relevantFørst) {
            aktiveBehandlinger(relevantBehandling, annenBehandling);
        } else {
            aktiveBehandlinger(annenBehandling, relevantBehandling);
        }
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        tidslinje(20L, tidslinje(JAN_15, JAN_31, Set.of(BehandlingÅrsakType.NY_SØKT_PERIODE)));
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_15, JAN_20);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_utsette_når_søknaden_ligger_i_hull_mellom_relevante_endringsperioder() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, new LocalDateTimeline<>(List.of(
            new LocalDateSegment<>(JAN_1, JAN_10, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)),
            new LocalDateSegment<>(JAN_15, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_AKTIVITET)))));
        var søknad = søknad(DokumentStatus.MOTTATT, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 14));

        assertVurdering(List.of(søknad), List.of(), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @Test
    void skal_ignorere_behandlinger_som_ikke_gjelder_ytelsen() {
        var ikkeYtelsesbehandling = behandling(10L, false);
        aktiveBehandlinger(ikkeYtelsesbehandling);
        var søknad = søknad(DokumentStatus.MOTTATT, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));

        verifyNoInteractions(prosessTriggerPeriodeUtleder);
    }

    @Test
    void skal_ikke_parse_andre_dokumenter_eller_søknader_med_behandling() {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        var annenBrevkode = dokument(Brevkode.UNGDOMSYTELSE_INNTEKTRAPPORTERING, DokumentStatus.MOTTATT, null);
        var kobletSøknad = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, DokumentStatus.MOTTATT, 99L);

        assertVurdering(List.of(), List.of(annenBrevkode, kobletSøknad),
            vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(annenBrevkode, kobletSøknad)));

        verifyNoInteractions(søknadParser);
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"MOTTATT", "UTSATT_BEHANDLING"})
    void skal_ikke_utsette_mottatte_og_utsatte_dokumenter_med_overlapp(DokumentStatus status) {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        var søknad = søknad(status, JAN_1, JAN_31);

        assertVurdering(List.of(), List.of(søknad), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    @ParameterizedTest
    @EnumSource(value = DokumentStatus.class, names = {"MOTTATT", "UTSATT_BEHANDLING"})
    void skal_utsette_mottatte_og_utsatte_dokumenter_uten_overlapp(DokumentStatus status) {
        var behandling = behandling(10L, true);
        aktiveBehandlinger(behandling);
        tidslinje(10L, tidslinje(JAN_10, JAN_20, Set.of(BehandlingÅrsakType.ENDRET_BOSTED)));
        var søknad = søknad(status, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));

        assertVurdering(List.of(søknad), List.of(), vurderer.vurderUtsettelseAvDokumenter(fagsak, List.of(søknad)));
    }

    static Stream<BehandlingÅrsakType> alleRelevanteÅrsaker() {
        return VilkårsavklaringÅrsaker.alleÅrsaker().stream();
    }

    private Behandling behandling(Long id, boolean ytelsesbehandling) {
        var behandling = mock(Behandling.class);
        if (ytelsesbehandling) {
            when(behandling.getId()).thenReturn(id);
        }
        when(behandling.erYtelseBehandling()).thenReturn(ytelsesbehandling);
        return behandling;
    }

    private void aktiveBehandlinger(Behandling... behandlinger) {
        when(behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(1L))
            .thenReturn(List.of(behandlinger));
    }

    private void tidslinje(Long behandlingId, LocalDateTimeline<Set<BehandlingÅrsakType>> tidslinje) {
        when(prosessTriggerPeriodeUtleder.utledTidslinje(behandlingId)).thenReturn(tidslinje);
    }

    private LocalDateTimeline<Set<BehandlingÅrsakType>> tidslinje(LocalDate fra, LocalDate til,
                                                                  Set<BehandlingÅrsakType> årsaker) {
        return new LocalDateTimeline<>(List.of(new LocalDateSegment<>(fra, til, årsaker)));
    }

    private MottattDokument søknad(DokumentStatus status, LocalDate fra, LocalDate til) {
        var dokument = dokument(Brevkode.AKTIVITETSPENGER_SOKNAD, status, null);
        var søknad = mock(Søknad.class);
        var aktivitetspenger = mock(Aktivitetspenger.class);
        when(søknadParser.parseSøknad(dokument)).thenReturn(søknad);
        when(søknad.getYtelse()).thenReturn(aktivitetspenger);
        when(aktivitetspenger.getSøknadsperiode()).thenReturn(new Periode(fra, til));
        return dokument;
    }

    private MottattDokument dokument(Brevkode brevkode, DokumentStatus status, Long behandlingId) {
        return new MottattDokument.Builder()
            .medFagsakId(1L)
            .medBehandlingId(behandlingId)
            .medJournalPostId(new JournalpostId(++journalpostId))
            .medMottattDato(JAN_1)
            .medType(brevkode)
            .medStatus(status)
            .build();
    }

    private void assertVurdering(List<MottattDokument> skalUtsettes, List<MottattDokument> skalIkkeUtsettes,
                                 UtsattDokumentVurdering vurdering) {
        assertThat(vurdering.skalUtsettes()).containsExactlyElementsOf(skalUtsettes);
        assertThat(vurdering.skalIkkeUtsettes()).containsExactlyElementsOf(skalIkkeUtsettes);
    }
}
