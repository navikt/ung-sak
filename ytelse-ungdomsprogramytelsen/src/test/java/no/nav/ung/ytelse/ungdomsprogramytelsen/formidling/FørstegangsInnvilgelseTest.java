package no.nav.ung.ytelse.ungdomsprogramytelsen.formidling;

import no.nav.ung.kodeverk.behandling.BehandlingResultatType;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.formidling.GenerertBrev;
import no.nav.ung.ytelse.ungdomsprogramytelsen.formidling.scenarioer.FørstegangsbehandlingScenarioer;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.TestScenarioBuilder;
import no.nav.ung.sak.test.util.behandling.ungdomsprogramytelse.UngTestScenario;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static no.nav.ung.ytelse.ungdomsprogramytelsen.formidling.HtmlAssert.assertThatHtml;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FørstegangsInnvilgelseTest extends AbstractUngdomsytelseVedtaksbrevInnholdByggerTest {

    private static final LocalDate DAGENS_DATO = LocalDate.of(2025, 8, 15);

    FørstegangsInnvilgelseTest() {
        super(2, "Du får ungdomsprogramytelse");
    }

    @BeforeAll
    static void beforeAll() {
        System.setProperty("BREV_DAGENS_DATO_TEST", DAGENS_DATO.toString());
    }

    @AfterAll
    static void afterAll() {
        System.clearProperty("BREV_DAGENS_DATO_TEST");
    }

    @DisplayName("Innvilgelse med riktig fom dato, maks antall dager, lav sats, grunnbeløp, hjemmel")
    @Test
    void standardInnvilgelse() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget19år(fom);

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.INNVILGELSE);

        var brevtekst = generertBrev.dokument().html();

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 får du ungdomsprogramytelse på 681 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnitt() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Fordi du er under 25 år, bruker vi grunnbeløpet ganger 2/3 av 2,041. \
                Det blir 177 104 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 681 kroner per dag. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>",
                "<h2>Hvorfor får du penger?</h2>",
                "<h2>Hvordan har vi regnet ut hvor mye penger du får?</h2>",
                "<h2>Meld fra til oss hvis du har arbeidsinntekt i tillegg til ungdomsprogramytelsen</h2>"
            );

    }

    @DisplayName("Førstegangsbehandling med opphør")
    @Test
    void medOpphør() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        LocalDate sluttdato = LocalDate.of(2025, 12, 12);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget19årMedSluttdato(fom, sluttdato);

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 til 12. desember 2025 får du ungdomsprogramytelse på 681 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Den siste utbetalingen får du før den 12. januar 2026. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnittForOpphør() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Fordi du er under 25 år, bruker vi grunnbeløpet ganger 2/3 av 2,041. \
                Det blir 177 104 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 681 kroner per dag. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        var brevtekst = generertBrev.dokument().html();

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>"
            );
    }

    @Test
    void høySats() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget27år(fom);

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        var brevtekst = generertBrev.dokument().html();

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 får du ungdomsprogramytelse på 1 022 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnitt() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Fordi du er over 25 år, bruker vi grunnbeløpet ganger 2,041. \
                Det blir 265 657 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 1 022 kroner per dag. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt());

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce("<h1>Du får ungdomsprogramytelse</h1>");
    }

    @DisplayName("blir 29 i løpet av programmet og får mindre enn maks antall dager")
    @Test
    void høySatsMaksAlder6MndIProgrammet() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        var fødselsdato = LocalDate.of(1997, 2, 15); //Blir 29 etter 6 mnd/130 dager i programmet
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget29År(fom, fødselsdato);

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 til 15. februar 2026 får du ungdomsprogramytelse på 1 022 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Den siste utbetalingen får du før den 12. mars 2026. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnittForOpphør() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Fordi du er over 25 år, bruker vi grunnbeløpet ganger 2,041. \
                Det blir 265 657 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 1 022 kroner per dag. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        var brevtekst = generertBrev.dokument().html();

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>"
            );
    }

    @Test
    void lavOgHøySats() {
        var fom = LocalDate.of(2025, 8, 1);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget24årBle25årførsteMåned(fom);
        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 får du ungdomsprogramytelse på 681 kroner per dag, utenom lørdag og søndag. \
                Fordi du fylte 25 år 16. august 2025, får du mer penger fra denne datoen. Da får du 1 022 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnitt() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Når du er under 25 år, bruker vi grunnbeløpet ganger 2/3 av 2,041. \
                Det blir 177 104 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 681 kroner per dag. \
                Når du er over 25 år, bruker vi grunnbeløpet ganger 2,041 som blir 265 657 kroner i året. \
                Det vil si at du har rett på 1 022 kroner per dag. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );


        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());

        var brevtekst = generertBrev.dokument().html();

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>"
            );
    }
    @DisplayName("Innvilgelse med barnetillegg")
    @Test
    void barnetillegg() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget19årMedBarn15DagerEtterStartdato(fom);

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.INNVILGELSE);

        var brevtekst = generertBrev.dokument().html();

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 1. august 2025 får du ungdomsprogramytelse på 681 kroner per dag, utenom lørdag og søndag. \
                Fordi du fikk barn 16. august 2025, får du 37 kroner mer fra denne datoen. Da får du 718 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen 12. september, og deretter får du pengene innen den 12. hver måned. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnitt() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Fordi du er under 25 år, bruker vi grunnbeløpet ganger 2/3 av 2,041. \
                Det blir 177 104 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 681 kroner per dag. \
                Fordi du har ett barn, får du i tillegg 37 kroner per dag i barnetillegg. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>"
            );

    }

    @Test
    void barnetilleggMedSatsendringInnenEnMåned() {
        var scenario = FørstegangsbehandlingScenarioer.innvilget19årMedBarn15DagerEtterStartdato(
            LocalDate.of(2025, 12, 20)
        );

        var brevtekst = genererVedtaksbrev(lagScenario(scenario).getId()).dokument().html();

        assertThatHtml(brevtekst).asPlainTextContains(
            "får du i tillegg 37 kroner per dag i barnetillegg."
        );
        assertThatHtml(brevtekst).asPlainTextContains(
            "Fra og med 14. januar 2026 er barnetillegget 38 kroner per dag."
        );
    }

    @DisplayName("Innvilgelsesbrev med alle kombinasjoner: barnefødsel, barnedødsfall, overgang 25 år, etterbetaling. Sjekker om alt kommer i riktig rekkefølge")
    @Test
    void medAlleKombinasjoner() {
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget24MedAlleKombinasjonerFom21April2025();

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrev(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.INNVILGELSE);

        var brevtekst = generertBrev.dokument().html();

        var forventet = VedtaksbrevVerifikasjon.medHeaderOgFooter(fnr,
            """
                Du får ungdomsprogramytelse \
                Fra 21. april 2025 får du ungdomsprogramytelse på 649 kroner per dag, utenom lørdag og søndag. \
                Fordi du fikk barn 6. mai 2025, får du 37 kroner mer for hvert barn fra denne datoen. Da får du 755 kroner per dag, utenom lørdag og søndag. \
                Fordi du fylte 25 år 8. mai 2025, får du mer penger fra denne datoen. Da får du 1 096 kroner per dag, utenom lørdag og søndag. \
                Pengene får du utbetalt én gang i måneden. \
                Den første utbetalingen får du innen fire dager, og deretter får du pengene innen den 12. hver måned. \
                Pengene du får, blir det trukket skatt av. Hvis du har frikort, blir det ikke trukket skatt. \
                Du finner mer informasjon om utbetalingen hvis du logger inn på Min side på nav.no. \
                """ + hvorforFårDuPleiepengerAvsnitt() + """
                Hvordan har vi regnet ut hvor mye penger du får? \
                Når vi har regnet ut hvor mye penger du får, har vi brukt en sum som heter grunnbeløpet. \
                Grunnbeløpet er bestemt av Stortinget, og det øker hvert år. \
                Nå er grunnbeløpet på 130 160 kroner. \
                Når du er under 25 år, bruker vi grunnbeløpet ganger 2/3 av 2,041. \
                Det blir 168 761 kroner i året. \
                Denne summen har vi delt på 260 dager, fordi du ikke får penger for lørdager og søndager. \
                Det vil si at du har rett på 649 kroner per dag. \
                Når du er over 25 år, bruker vi grunnbeløpet ganger 2,041 som blir 265 657 kroner i året. \
                Det vil si at du har rett på 1 022 kroner per dag. \
                Fordi du har to barn, får du i tillegg 37 kroner per dag i barnetillegg for hvert barn. \
                """ + meldFraTilOssHvisDuHarEndringerAvsnitt()
        );

        assertThatHtml(brevtekst)
            .asPlainTextIsEqualTo(forventet)
            .containsHtmlSubSequenceOnce(
                "<h1>Du får ungdomsprogramytelse</h1>"
            );

    }

    @DisplayName("Dødsfall av barn skal feile hvis togglet av")
    @Test
    void dødsfallBarnSkalFeileDefault() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilget19årMedDødsfallBarn15DagerEtterStartdato(fom);

        var behandling = lagScenario(ungTestGrunnlag);

        assertThatThrownBy(
            () -> genererVedtaksbrev(behandling.getId()
            )).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("dødsfall");
    }

    @Test
    void delvisInnvilget() {
        LocalDate fom = LocalDate.of(2025, 8, 1);
        LocalDate nittenårsdag = fom.plusDays(10);
        var ungTestGrunnlag = FørstegangsbehandlingScenarioer.innvilgetDelvis(fom, nittenårsdag);

        var behandling = lagScenario(ungTestGrunnlag);

        GenerertBrev generertBrev = genererVedtaksbrevUtenLagring(behandling.getId());
        assertThat(generertBrev.templateType()).isEqualTo(TemplateType.INNVILGELSE);

        var brevtekst = generertBrev.dokument().html();

        assertThatHtml(brevtekst)
            .asPlainTextContains(BrevTestUtils.brevDatoString(nittenårsdag));

    }

    static String meldFraTilOssHvisDuHarEndringerAvsnitt() {
        return """
            Meld fra til oss hvis du har arbeidsinntekt i tillegg til ungdomsprogramytelsen \
            Hvis du har en arbeidsinntekt i tillegg til ungdomsprogramytelsen, er det viktig at du sier fra til oss om det. \
            Du får en SMS den 1. hver måned. \
            Når du har fått SMS-en, logger du inn på Min side på nav.no og gir oss beskjed om all arbeidsinntekt du har hatt måneden før. \
            Når du jobber og har en inntekt, får du mindre penger i ungdomsprogramytelsen. \
            Likevel får du til sammen mer penger når du både har en inntekt og får ungdomsprogramytelsen, enn hvis du bare får ytelsen. \
            """;
    }

    static String hvorforFårDuPleiepengerAvsnitt() {
        return """
            Hvorfor får du penger? \
            Du får penger fordi du er med i ungdomsprogrammet. \
            Pengene får du så lenge du er i programmet, men du kan som hovedregel ikke få det i mer enn ett år. \
            Vedtaket er gjort etter arbeidsmarkedsloven §§ 12 tredje ledd og 13 fjerde ledd og forskrift om forsøk med ungdomsprogram og ungdomsprogramytelse § 8 jf. § 3 og §§ 6, 9 og 10. \
            """;
    }

    private static String hvorforFårDuPleiepengerAvsnittForOpphør() {
        return """
            Hvorfor får du penger? \
            Du får penger fordi du er med i ungdomsprogrammet. \
            Pengene får du så lenge du er i programmet. \
            Vedtaket er gjort etter arbeidsmarkedsloven §§ 12 tredje ledd og 13 fjerde ledd og forskrift om forsøk med ungdomsprogram og ungdomsprogramytelse § 8 jf. § 3 og §§ 6, 9 og 10. \
            """;
    }

    private Behandling lagScenario(UngTestScenario ungTestscenario) {
        TestScenarioBuilder scenarioBuilder = TestScenarioBuilder.builderMedSøknad().medUngTestGrunnlag(ungTestscenario);

        var behandling = scenarioBuilder.buildOgLagreMedUng(
            ungTestRepositories);
        behandling.setBehandlingResultatType(BehandlingResultatType.INNVILGET);
        behandling.avsluttBehandling();
        return behandling;
    }

    @Override
    protected Behandling lagScenarioForFellesTester() {
        UngTestScenario ungTestscenario = FørstegangsbehandlingScenarioer.innvilget19år(LocalDate.of(2024, 12, 1));
        return lagScenario(ungTestscenario);
    }
}


