package no.nav.ung.ytelse.aktivitetspenger.formidling;

import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.kodeverk.vilkår.AktivitetsvilkåretIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.AndreLivsoppholdsytelserIkkeOppfyltÅrsak;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.formidling.GenerertBrev;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerEndringAvslagScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerFørstegangsbehandlingScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerRevurderingTestOppsett;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenario;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenarioBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static no.nav.ung.ytelse.aktivitetspenger.formidling.HtmlAssert.assertThatHtml;
import static org.assertj.core.api.Assertions.assertThat;

class FørstegangsbehandlingAvslagTest extends AbstractAktivitetspengerVedtaksbrevInnholdByggerTest {

    private static final String FRITEKST_BOSTED = "Du har oppgitt adresse i et land som ikke er dekket av trygdeavtalen.";
    private static final String FRITEKST_BISTAND = "Du har ikke fått et vedtak fra NAV som sier at du har behov for bistand.";
    private static final String FRITEKST_LIVSOPPHOLD = "Du får en ytelse fra en annen ordning som dekker livsoppholdet ditt.";
    private static final String FRITEKST_MEDLEMSKAP = "Du har ikke vært medlem i folketrygden de siste fem årene før du søkte.";

    FørstegangsbehandlingAvslagTest() {
        super(1, "Nav har avslått søknaden din om aktivitetspenger");
    }

    @DisplayName("Avslag pga bostedsvilkåret - YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED")
    @Test
    void avslagBosted() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBosted(fom);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR)
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du bo i Trondheim kommune. " +
                    "Fordi du ikke har bostedsadresse i Trondheim kommune, har vi avslått søknaden din."
            );
    }

    @DisplayName("Avslag pga bistandsvilkåret - KOMMET_I_ARBEID med fritekst i tillegg")
    @Test
    void avslagBistand() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBistand(fom, FRITEKST_BISTAND);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. Fordi du er i jobb, har vi avslått søknaden din.",
                FRITEKST_BISTAND
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("6").trim());
    }

    @DisplayName("Avslag pga bistandsvilkåret - KOMMET_I_UTDANNING gir tekst og hjemmel etter § 6")
    @Test
    void avslagBistandKommetIUtdanning() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBistandKommetIUtdanning(fom, FRITEKST_BISTAND);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. "
                    + "Fordi du tar en utdanning, har vi avslått søknaden din.",
                FRITEKST_BISTAND
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("6").trim())
            .asPlainTextNotContains("Trøndelag § 7.");
    }

    @DisplayName("Avslag pga bostedsvilkåret - YTELSE_IKKE_PÅ_ARBEIDSSTED_STUDIESTED")
    @Test
    void avslagArbeidsstedStudiested() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttArbeidsstedStudiested(fom, null);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du bo i Trondheim kommune. "
                    + "Fordi studie- eller arbeidsstedet ditt er utenfor Trondheim kommune, har vi avslått søknaden din."
            );
    }

    @DisplayName("Avslag på både bosteds- og bistandsvilkåret - bosted omtales først")
    @Test
    void avslagBostedOgBistand() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBostedOgBistand(fom, FRITEKST_BISTAND);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "For å ha rett til aktivitetspenger må du bo i Trondheim kommune. " +
                    "Fordi du ikke har bostedsadresse i Trondheim kommune, har vi avslått søknaden din.",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. Fordi du er i jobb, har vi avslått søknaden din.",
                FRITEKST_BISTAND
            );
    }

    @DisplayName("Avslag med fritekst uavhengig av avslagsårsak på bostedsvilkåret")
    @Test
    void avslagBostedFritekst() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttArbeidsstedStudiested(fom, FRITEKST_BOSTED);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                FRITEKST_BOSTED
            );
    }

    @DisplayName("Avslag pga andre livsoppholdsytelser - ytelsen navngis i brevet")
    @ParameterizedTest(name = "{0} gir teksten \"du får {1}\"")
    @CsvSource({
        "MOTTAR_ARBEIDSAVKLARINGSPENGER, arbeidsavklaringspenger",
        "MOTTAR_TILTAKSPENGER, tiltakspenger",
        "MOTTAR_KVALIFISERINGSSTØNAD, kvalifiseringsstønad",
        "MOTTAR_DAGPENGER, dagpenger",
        "MOTTAR_FORELDREPENGER, foreldrepenger",
        "MOTTAR_SVANGERSKAPSPENGER, svangerskapspenger",
        "MOTTAR_UFØRETRYGD, uføretrygd",
        "MOTTAR_INTRODUKSJONSSTØNAD, introduksjonsstønad",
        "MOTTAR_BARNEPENSJON, barnepensjon"
    })
    void avslagAndreLivsoppholdsytelser(AndreLivsoppholdsytelserIkkeOppfyltÅrsak ikkeOppfyltÅrsak, String forventetYtelse) {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttAndreLivsoppholdsytelser(fom, ikkeOppfyltÅrsak, null);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger fordi du får " + forventetYtelse + ". Du kan ikke få aktivitetspenger samtidig som du får "
                    + "en annen livsoppholdsytelse. Derfor har vi avslått søknaden din."
            );
    }

    @DisplayName("Avslag pga andre livsoppholdsytelser - MOTTAR_ANNEN_YTELSE navngir ingen ytelse")
    @Test
    void avslagAndreLivsoppholdsytelserAnnenYtelse() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttAndreLivsoppholdsytelser(
            fom, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_ANNEN_YTELSE, FRITEKST_LIVSOPPHOLD);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger fordi du får en annen livsoppholdsytelse. "
                    + "Du kan ikke få aktivitetspenger samtidig som du får en annen livsoppholdsytelse.",
                FRITEKST_LIVSOPPHOLD
            );
    }

    @DisplayName("Avslag pga andre livsoppholdsytelser - fritekst kommer i tillegg til årsakssetningen")
    @Test
    void avslagAndreLivsoppholdsytelserFritekst() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttAndreLivsoppholdsytelser(
            fom, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER, FRITEKST_LIVSOPPHOLD);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger fordi du får dagpenger.",
                FRITEKST_LIVSOPPHOLD
            );
    }

    @DisplayName("Vilkår som kun er avkortet omtales ikke, selv om et annet vilkår er avslått")
    @Test
    void avslagAndreLivsoppholdsytelserMedAvkortetBosted() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttAndreLivsoppholdsytelserMedAvkortetBosted(fom);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du kan ikke få aktivitetspenger samtidig som du får en annen livsoppholdsytelse. "
                    + "Derfor har vi avslått søknaden din."
            )
            .asPlainTextNotContains("må du bo i Trondheim kommune")
            .asPlainTextNotContains("bosted");
    }

    @DisplayName("Avslag fra startdatoen og avkortet hale gir avslagsbrev, ikke innvilgelsesbrev")
    @Test
    void avslagBostedMedAvkortetHale() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBostedMedAvkortetHale(fom);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Fordi du ikke har bostedsadresse i Trondheim kommune, har vi avslått søknaden din."
            );
    }

    @DisplayName("Bosted innvilget 2 måneder bistand avslått de 2 innvilgede månedene")
    @Test
    void avslagBistandEtterBostedInnvilget() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBistandMedForkortetBosted(fom, FRITEKST_BISTAND);

        var behandling = lagAvslåttBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Du har ikke rett til aktivitetspenger. For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. Fordi du er i jobb, har vi avslått søknaden din.",
                FRITEKST_BISTAND
            );
    }

    @DisplayName("Avslag pga forutgående medlemskap - kun fritekst fra saksbehandler")
    @Test
    void avslagMedlemskap() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttMedlemskap(fom, FRITEKST_MEDLEMSKAP);

        var behandling = lagAvslåttBehandling(scenario, BehandlingDel.SENTRAL);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_SENTRAL)
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("3").trim())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                FRITEKST_MEDLEMSKAP
            )
            .asPlainTextNotContains("må du bo i Trondheim kommune");
    }

    @DisplayName("Avslag på både bosted og forutgående medlemskap - bosted omtales før medlemskap")
    @Test
    void avslagBostedOgMedlemskap() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBostedOgMedlemskap(fom, FRITEKST_MEDLEMSKAP);

        var behandling = lagAvslåttBehandling(scenario, BehandlingDel.NAV_KONTOR, BehandlingDel.SENTRAL);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);

        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR_OG_SENTRAL)
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har avslått søknaden din om aktivitetspenger</h1>",
                "Fordi du ikke har bostedsadresse i Trondheim kommune, har vi avslått søknaden din.",
                "Trøndelag <span class=\"ikke-bryt\">§ 2</span>.",
                FRITEKST_MEDLEMSKAP,
                "Trøndelag <span class=\"ikke-bryt\">§ 3</span>."
            );
    }

    @DisplayName("Avslag på forlengelse pga fravær fra planlagt aktivitet bruker inngangsmalen")
    @Test
    void avslagAktivitetVedForlengelsePgaFravær() {
        var behandling = lagForlengelsesavslag(
            AktivitetsvilkåretIkkeOppfyltÅrsak.FRAVÆR_FRA_PLANLAGT_AKTIVITET, null);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);
        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "For å ha rett til aktivitetspenger må du følge aktivitetsplanen din. "
                    + "Fordi du ikke deltok i aktivitetene som var planlagt for deg, har vi avslått søknaden din om aktivitetspenger.",
                "Trøndelag <span class=\"ikke-bryt\">§ 8</span>."
            );
    }

    @DisplayName("Avslag på forlengelse pga avståelse fra jobbtilbud bruker inngangsmalen")
    @Test
    void avslagAktivitetVedForlengelsePgaAvståttJobbtilbud() {
        var behandling = lagForlengelsesavslag(
            AktivitetsvilkåretIkkeOppfyltÅrsak.AVSTÅR_FRA_TILBUD_OM_ARBEID_UTEN_RIMELIG_GRUNN, null);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);
        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "For å ha rett til aktivitetspenger må du starte i en jobb når du har muligheten til det. "
                    + "Fordi du ikke startet i en jobb da du hadde mulighet til det, har vi avslått søknaden din om aktivitetspenger."
            );
    }

    @DisplayName("Avslag på forlengelse pga annen aktivitetssårsak inkluderer fritekst")
    @Test
    void avslagAktivitetVedForlengelsePgaAnnenÅrsak() {
        var fritekst = "Du har ikke gjennomført den avtalte aktiviteten.";
        var behandling = lagForlengelsesavslag(AktivitetsvilkåretIkkeOppfyltÅrsak.ANNET, fritekst);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_AVSLAG_INNGANG);
        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "For å ha rett til aktivitetspenger må du være i aktivitet. "
                    + "Fordi du ikke er i aktivitet, har vi avslått søknaden din om aktivitetspenger.",
                fritekst
            );
    }

    private Behandling lagForlengelsesavslag(AktivitetsvilkåretIkkeOppfyltÅrsak ikkeOppfyltÅrsak, String fritekst) {
        var fom = LocalDate.of(2025, 8, 1);
        var original = AktivitetspengerFørstegangsbehandlingScenarioer.innvilgetKunLavSats(fom);
        var forlengelse = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttAktivitetVedForlengelse(
            fom, ikkeOppfyltÅrsak, fritekst);
        return AktivitetspengerRevurderingTestOppsett.lagRevurdering(
            repositories, original, forlengelse, BehandlingDel.NAV_KONTOR);
    }

    private Behandling lagAvslåttBehandling(AktivitetspengerTestScenario scenario) {
        return lagAvslåttBehandling(scenario, BehandlingDel.NAV_KONTOR);
    }

    private Behandling lagAvslåttBehandling(AktivitetspengerTestScenario scenario, BehandlingDel... behandlingsansvarlige) {
        AktivitetspengerTestScenarioBuilder scenarioBuilder = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medAktivitetspengerTestGrunnlag(scenario)
            .medBehandlingsansvarlig(behandlingsansvarlige);

        var behandling = scenarioBuilder.buildOgLagreMedAktivitspenger(repositories);
        behandling.setBehandlingResultatType(BehandlingResultatType.AVSLÅTT);
        behandling.avsluttBehandling();
        return behandling;
    }

    @Override
    protected Behandling lagScenarioForFellesTester() {
        var fom = LocalDate.of(2025, 8, 1);
        var scenario = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttBosted(fom);
        return lagAvslåttBehandling(scenario);
    }
}
