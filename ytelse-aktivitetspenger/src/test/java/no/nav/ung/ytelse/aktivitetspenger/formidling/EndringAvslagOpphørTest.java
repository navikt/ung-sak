package no.nav.ung.ytelse.aktivitetspenger.formidling;

import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.dokument.DokumentMalType;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.kodeverk.vilkår.AktivitetsvilkåretIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.AndreLivsoppholdsytelserIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.formidling.VedtaksbrevValgEntitet;
import no.nav.ung.sak.behandlingslager.formidling.VedtaksbrevValgRepository;
import no.nav.ung.sak.formidling.GenerertBrev;
import no.nav.ung.sak.trigger.Trigger;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerEndringAvslagScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerFørstegangsbehandlingScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerOpphørScenarioer;
import no.nav.ung.ytelse.aktivitetspenger.formidling.scenarioer.AktivitetspengerRevurderingTestOppsett;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenario;
import no.nav.ung.ytelse.aktivitetspenger.testdata.AktivitetspengerTestScenarioBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static no.nav.ung.ytelse.aktivitetspenger.formidling.BrevTestUtils.brevDatoString;
import static no.nav.ung.ytelse.aktivitetspenger.formidling.HtmlAssert.assertThatHtml;
import static org.assertj.core.api.Assertions.assertThat;

class EndringAvslagOpphørTest extends AbstractAktivitetspengerVedtaksbrevInnholdByggerTest {

    private static final LocalDate FOM = LocalDate.of(2025, 8, 1);
    // Avsnittet skal bare med i innvilgelse og uendret, ikke i brev som avslår eller stanser ytelsen.
    private static final String MELD_FRA_OM_ENDRINGER = "Du må melde fra om endringer";

    EndringAvslagOpphørTest() {
        super(1, "får du ikke lenger aktivitetspenger");
    }

    @DisplayName("Opphør pga bostedsvilkåret - YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED")
    @Test
    void opphørBosted() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBosted(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du bo i Trondheim kommune"
            );
    }

    @DisplayName("Revurdering med endret forutgående medlemskap gir opphørsbrev")
    @Test
    void revurderingAvslagForutgåendeMedlemskap() {
        var fritekst = "Du oppfyller ikke vilkåret om forutgående medlemskap.";
        var original = AktivitetspengerFørstegangsbehandlingScenarioer.innvilgetKunLavSats(FOM);
        var avslag = AktivitetspengerFørstegangsbehandlingScenarioer.avslåttMedlemskap(FOM, fritekst);
        var revurdering = new AktivitetspengerTestScenario(
            avslag.navn(),
            avslag.søknadsperioder(),
            avslag.satsperioder(),
            avslag.beregningsgrunnlag(),
            avslag.tilkjentYtelsePerioder(),
            avslag.fødselsdato(),
            Set.of(new Trigger(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP,
                DatoIntervallEntitet.fra(FOM, FOM.plusWeeks(52).minusDays(1)))),
            avslag.barn(),
            avslag.dødsdato(),
            avslag.kontrollerInntektPerioder(),
            avslag.vilkår(),
            avslag.inngangsvilkårVurderinger(),
            avslag.bostedsAvklaringer(),
            avslag.vilkårsavklaringer()
        );
        var behandling = AktivitetspengerRevurderingTestOppsett.lagRevurdering(
            repositories, original, revurdering, BehandlingResultatType.AVSLÅTT, BehandlingDel.SENTRAL);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);
        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_SENTRAL)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra og med " + brevDatoString(FOM) + " opphører aktivitetspengene dine.",
                "Etter en ny vurdering har vi kommet frem til at du ikke har rett til aktivitetspenger.",
                "må du ha vært medlem i folketrygden de siste fem årene før " + brevDatoString(FOM) + ".",
                fritekst,
                "Trøndelag <span class=\"ikke-bryt\">§ 3</span>"
            );
    }

    @DisplayName("Opphør pga bostedsvilkåret - YTELSE_IKKE_PÅ_ARBEIDSSTED_STUDIESTED")
    @Test
    void opphørArbeidsstedStudiested() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaArbeidsstedStudiested(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du bo og oppholde deg mesteparten av tiden i Trondheim kommune. "
                    + "Du har studie- eller arbeidssted utenfor Trondheim kommune, og du oppholder deg ikke i kommunen mesteparten av tiden. "
                    + "Derfor får du ikke lenger aktivitetspenger."
            );
    }

    @DisplayName("Opphør med fritekst på bostedsvilkåret")
    @Test
    void opphørBostedFritekst() {
        var fritekst = "Du har flyttet til et sted utenfor Trondheim kommune og har derfor ikke lenger rett.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBostedAnnet(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " får du ikke lenger aktivitetspenger",
                fritekst
            );
    }

    @DisplayName("Opphør med markdown i fritekst beholder enkel formatering i brevet")
    @Test
    void opphørFritekstMedMarkdown() {
        var fritekst = "**Viktig:**\n\n- Du har flyttet fra Trondheim.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBostedAnnet(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<strong>Viktig:</strong>",
                "<ul>",
                "<li>Du har flyttet fra Trondheim.</li>"
            );
    }

    @DisplayName("Redigert opphørsbrev for aktivitetspenger bruker aktivitetspengermalen")
    @Test
    void redigertOpphørsbrevBrukerAktivitetspengerMal() {
        var behandling = lagBehandling(AktivitetspengerOpphørScenarioer.opphørPgaBosted(FOM));
        var vedtaksbrevValgRepository = new VedtaksbrevValgRepository(entityManager);
        vedtaksbrevValgRepository.lagre(new VedtaksbrevValgEntitet(
            behandling.getId(),
            DokumentMalType.OPPHØR_DOK,
            true,
            false,
            "<h1>Redigert overskrift</h1><p>Redigert aktivitetspengebrev.</p>"
        ));

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_MANUELT_VEDTAKSBREV);
        assertThatHtml(generertBrev.dokument().html())
            .asPlainTextContains(VedtaksbrevVerifikasjon.HILSEN_NAV_KONTOR);
    }

    @DisplayName("Endring/avslag pga bostedsvilkåret - YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED")
    @Test
    void endringAvslagBosted() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBosted(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " til "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getTom()),
                "For å ha rett til aktivitetspenger må du bo i Trondheim kommune"
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag pga bostedsvilkåret - YTELSE_IKKE_PÅ_ARBEIDSSTED_STUDIESTED")
    @Test
    void endringAvslagArbeidsstedStudiested() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaArbeidsstedStudiested(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " til "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getTom()),
                "For å ha rett til aktivitetspenger må du bo og oppholde deg mesteparten av tiden i Trondheim kommune. "
                    + "Du har studie- eller arbeidssted utenfor Trondheim kommune, og du oppholder deg ikke i kommunen mesteparten av tiden. "
                    + "Derfor får du ikke aktivitetspenger i denne perioden."
            );
    }

    @DisplayName("Endring/avslag med fritekst på bostedsvilkåret")
    @Test
    void endringAvslagBostedFritekst() {
        var fritekst = "Du har midlertidig ikke bostedsadresse i Trondheim kommune og har derfor ikke rett i perioden.";
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBostedAnnet(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " til "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getTom()),
                fritekst
            );
    }

    @DisplayName("Endring/avslag fra en periode før avkortet hale gir endrings-/avslagsbrev")
    @Test
    void endringAvslagBostedMedAvkortetHale() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBostedMedAvkortetHale(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getFom()) + " til "
                    + brevDatoString(scenario.bostedsAvklaringer().getFirst().periode().getTom()),
                "For å ha rett til aktivitetspenger må du bo i Trondheim kommune"
            );
    }

    @DisplayName("Opphør pga andre livsoppholdsytelser - ytelsen navngis")
    @Test
    void opphørAndreLivsoppholdsytelser() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAndreLivsoppholdsytelser(
            FOM, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(livsoppholdsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "Det er fordi du får dagpenger fra denne datoen. Du kan ikke få aktivitetspenger samtidig som du får "
                    + "en annen livsoppholdsytelse."
            );
    }

    @DisplayName("Opphør pga andre livsoppholdsytelser - MOTTAR_ANNEN_YTELSE henter ytelsen fra fritekst i varsel")
    @Test
    void opphørAndreLivsoppholdsytelserAnnenYtelse() {
        var fritekstFraVarsel = "økonomisk sosialhjelp";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAnnenLivsoppholdsytelse(
            FOM, fritekstFraVarsel
        );
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(livsoppholdsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger. "
                    + "Det er fordi du får " + fritekstFraVarsel + " fra denne datoen. "
                    + "Du kan ikke få aktivitetspenger samtidig som du får en annen livsoppholdsytelse."
            );
    }

    @DisplayName("Opphør på både bosteds- og livsoppholdsvilkåret - hvert vilkår har sin egen innledning")
    @Test
    void opphørBostedOgAndreLivsoppholdsytelser() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBostedOgAndreLivsoppholdsytelser(FOM);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        var innledning = "Fra " + brevDatoString(livsoppholdsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger. ";
        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                innledning + "For å ha rett til aktivitetspenger må du bo i Trondheim kommune",
                innledning + "Det er fordi du får dagpenger fra denne datoen"
            );
    }

    @DisplayName("Endring/avslag pga andre livsoppholdsytelser - ytelsen navngis")
    @Test
    void endringAvslagAndreLivsoppholdsytelser() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaAndreLivsoppholdsytelser(
            FOM, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_TILTAKSPENGER, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra " + brevDatoString(livsoppholdsperiode(scenario).getFom()) + " til "
                    + brevDatoString(livsoppholdsperiode(scenario).getTom()) + ". "
                    + "Det er fordi du får tiltakspenger i denne perioden. Du kan ikke få aktivitetspenger samtidig som du får "
                    + "en annen livsoppholdsytelse."
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Opphør pga andre livsoppholdsytelser - fritekst kommer etter årsakssetningen")
    @Test
    void opphørAndreLivsoppholdsytelserFritekst() {
        var fritekst = "Du får dagpenger fra Nav fra samme dato.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAndreLivsoppholdsytelser(
            FOM, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Du kan ikke få aktivitetspenger samtidig som du får en annen livsoppholdsytelse.",
                fritekst,
                "Trøndelag <span class=\"ikke-bryt\">§ 4</span>."
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag pga andre livsoppholdsytelser - fritekst kommer etter årsakssetningen")
    @Test
    void endringAvslagAndreLivsoppholdsytelserFritekst() {
        var fritekst = "Du får tiltakspenger i hele perioden.";
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaAndreLivsoppholdsytelser(
            FOM, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_TILTAKSPENGER, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du kan ikke få aktivitetspenger samtidig som du får en annen livsoppholdsytelse.",
                fritekst,
                "Trøndelag <span class=\"ikke-bryt\">§ 4</span>."
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Opphør pga bistandsvilkåret - kommet i arbeid")
    @Test
    void opphørBistand() {
        var fritekst = "Du har fått fast jobb hos en ny arbeidsgiver.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBistand(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(bistandsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å få jobb eller utdanning. "
                    + "Fordi du nå har begynt å jobbe, stanser vi aktivitetspengene dine.",
                fritekst
            );
    }

    @DisplayName("Endring/avslag pga bistandsvilkåret - kommet i arbeid")
    @Test
    void endringAvslagBistand() {
        var fritekst = "Du har fått fast jobb hos en ny arbeidsgiver.";
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBistand(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(bistandsperiode(scenario).getFom()) + " til "
                    + brevDatoString(bistandsperiode(scenario).getTom()),
                "For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. "
                    + "Fordi du jobber i perioden, stanser vi aktivitetspengene dine.",
                fritekst
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Opphør pga bistandsvilkåret - kommet i utdanning")
    @Test
    void opphørBistandKommetIUtdanning() {
        var fritekst = "Du har startet på en utdanning.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBistandKommetIUtdanning(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(bistandsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å få jobb eller utdanning. "
                    + "Fordi du nå har begynt på en utdanning, stanser vi aktivitetspengene dine.",
                fritekst
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("6").trim())
            .asPlainTextNotContains("Trøndelag § 7.")
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag pga bistandsvilkåret - kommet i utdanning")
    @Test
    void endringAvslagBistandKommetIUtdanning() {
        var fritekst = "Du har startet på en utdanning.";
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaBistandKommetIUtdanning(FOM, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Du får ikke aktivitetspenger i perioden fra "
                    + brevDatoString(bistandsperiode(scenario).getFom()) + " til "
                    + brevDatoString(bistandsperiode(scenario).getTom()),
                "For å ha rett til aktivitetspenger må du ha behov for hjelp fra Nav til å komme i jobb eller utdanning. "
                    + "Fordi du tar en utdanning i perioden, stanser vi aktivitetspengene dine.",
                fritekst
            )
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER)
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("6").trim())
            .asPlainTextNotContains("Trøndelag § 7.");
    }

    @DisplayName("Opphør pga fravær fra planlagt aktivitet")
    @Test
    void opphørAktivitetPgaFravær() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAktivitet(
            FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.FRAVÆR_FRA_PLANLAGT_AKTIVITET, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du følge aktivitetsplanen din. "
                    + "Fordi du ikke deltar i aktivitetene som er planlagt for deg, får du ikke lenger aktivitetspenger."
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Opphør fordi du avstår fra tilbud om jobb")
    @Test
    void opphørAktivitetFordiDuAvstårFraTilbudOmJobb() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAktivitet(
            FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.AVSTÅR_FRA_TILBUD_OM_ARBEID_UTEN_RIMELIG_GRUNN, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du starte i en jobb når du har muligheten til det. "
                    + "Fordi du ikke startet i en jobb da du hadde mulighet til det, får du ikke lenger aktivitetspenger."
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Opphør pga aktivitetsvilkåret med annen årsak og fritekst")
    @Test
    void opphørAktivitetPgaAnnenÅrsak() {
        var fritekst = "Du deltar ikke i aktivitet lenger.";
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaAktivitet(
            FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.ANNET, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_OPPHØR);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ikke lenger aktivitetspenger</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " får du ikke lenger aktivitetspenger",
                "For å ha rett til aktivitetspenger må du være i aktivitet. "
                    + "Fordi du ikke er i aktivitet, får du ikke lenger aktivitetspenger.",
                fritekst
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag pga aktivitetsvilkåret")
    @Test
    void endringAvslagAktivitet() {
        var fritekst = "Du har ikke deltatt i aktivitetene du har avtalt med veilederen din.";
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaAktivitet(FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.ANNET, fritekst);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " til "
                    + brevDatoString(aktivitetsperiode(scenario).getTom()) + " får du ikke aktivitetspenger. "
                    + "Det er fordi du ikke er i aktivitet i denne perioden. "
                    + "For å ha rett til aktivitetspenger må du være i aktivitet.",
                fritekst
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag pga fravær fra planlagt aktivitet")
    @Test
    void endringAvslagAktivitetPgaFravær() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaAktivitet(
            FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.FRAVÆR_FRA_PLANLAGT_AKTIVITET, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " til "
                    + brevDatoString(aktivitetsperiode(scenario).getTom()) + " får du ikke aktivitetspenger. "
                    + "For å ha rett til aktivitetspenger må du følge aktivitetsplanen din. "
                    + "Fordi du ikke deltok i aktivitetene som var planlagt for deg i denne perioden, får du ikke aktivitetspenger."
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    @DisplayName("Endring/avslag fordi du avstår fra tilbud om jobb")
    @Test
    void endringAvslagAktivitetFordiDuAvstårFraTilbudOmJobb() {
        var scenario = AktivitetspengerEndringAvslagScenarioer.avslagPgaAktivitet(
            FOM, AktivitetsvilkåretIkkeOppfyltÅrsak.AVSTÅR_FRA_TILBUD_OM_ARBEID_UTEN_RIMELIG_GRUNN, null);
        var behandling = lagBehandling(scenario);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.AKTIVITETSPENGER_ENDRING_AVSLAG);

        assertThatHtml(generertBrev.dokument().html())
            .containsHtmlSubSequenceOnce(
                "<h1>Nav har endret aktivitetspengene dine</h1>",
                "Fra " + brevDatoString(aktivitetsperiode(scenario).getFom()) + " til "
                    + brevDatoString(aktivitetsperiode(scenario).getTom()) + " får du ikke aktivitetspenger. "
                    + "For å ha rett til aktivitetspenger må du starte i en jobb når du har muligheten til det. "
                    + "Fordi du ikke startet i en jobb da du hadde mulighet til det i denne perioden, får du ikke aktivitetspenger."
            )
            .asPlainTextContains(VedtaksbrevVerifikasjon.hjemmelsetning("8").trim())
            .asPlainTextNotContains(MELD_FRA_OM_ENDRINGER);
    }

    private static Periode aktivitetsperiode(AktivitetspengerTestScenario scenario) {
        return scenario.vilkårsavklaringer().get(VilkårType.AKTIVITETSVILKÅR).getFirst().periode();
    }

    private static Periode bistandsperiode(AktivitetspengerTestScenario scenario) {
        return scenario.vilkårsavklaringer().get(VilkårType.BISTANDSVILKÅR).getFirst().periode();
    }

    private static Periode livsoppholdsperiode(AktivitetspengerTestScenario scenario) {
        return scenario.vilkårsavklaringer().get(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR).getFirst().periode();
    }

    private Behandling lagBehandling(AktivitetspengerTestScenario scenario) {
        AktivitetspengerTestScenarioBuilder scenarioBuilder = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
            .medAktivitetspengerTestGrunnlag(scenario)
            .medBehandlingsansvarlig(BehandlingDel.NAV_KONTOR);

        var behandling = scenarioBuilder.buildOgLagreMedAktivitspenger(repositories);
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        behandling.avsluttBehandling();
        return behandling;
    }

    @Override
    protected Behandling lagScenarioForFellesTester() {
        var scenario = AktivitetspengerOpphørScenarioer.opphørPgaBosted(FOM);
        return lagBehandling(scenario);
    }
}
