package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.type.Språk;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.AktivitetspengerSøknadValidator;
import no.nav.ung.kodeverk.geografisk.Språkkode;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadOpplysninger;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PapirsøknadMapperTest {

    private static final LocalDate START = LocalDate.of(2026, 5, 1);
    private static final LocalDateTime MOTTATT = LocalDateTime.of(2026, 4, 20, 10, 0);
    private static final PersonIdent IDENT = PersonIdent.fra("14430175875");
    private final AktivitetspengerPapirsøknad registrering =
        new AktivitetspengerPapirsøknad(10L, new JournalpostId("123456"), START, MOTTATT);

    @Test
    void skal_bevare_alle_opplysninger_gjennom_k9_format_og_pdf() {
        var opphold = new PapirsøknadOpplysninger.Utenlandsopphold(
            START.minusYears(3), START.minusYears(2), "SWE", false, "test-id");
        var inntekt = new PapirsøknadOpplysninger.Inntekt(START, START.plusMonths(1).minusDays(1),
            new BigDecimal("1500.00"), new BigDecimal("0.00"), null);
        var opplysninger = new PapirsøknadOpplysninger(START, Språkkode.nn,
            new PapirsøknadOpplysninger.Medlemskap(false, true, true, List.of(opphold)),
            false, List.of(inntekt), "Søknaden er sendt på papir.");

        var json = JsonUtils.toString(PapirsøknadMapper.map(registrering, IDENT, opplysninger));
        var søknad = JsonUtils.fromString(json, Søknad.class);
        Aktivitetspenger ytelse = søknad.getYtelse();

        assertThat(new AktivitetspengerSøknadValidator().valider(søknad)).isEmpty();
        assertThat(søknad.getSøknadId().getId()).isEqualTo(registrering.getId().toString());
        assertThat(søknad.getMottattDato().withZoneSameInstant(ZoneId.of("Europe/Oslo")).toLocalDateTime()).isEqualTo(MOTTATT);
        assertThat(søknad.getSpråk()).isEqualTo(Språk.NORSK_NYNORSK);
        assertThat(søknad.getKildesystem()).contains(Kildesystem.PUNSJ);
        assertThat(søknad.getBegrunnelseForInnsending().getTekst()).isEqualTo(opplysninger.begrunnelseForInnsending());
        assertThat(ytelse.getSøknadsperiodeFom()).isEqualTo(START);
        assertThat(ytelse.getErBosattITrondheim()).isFalse();
        assertThat(ytelse.getMedlemskap().harBoddINorge()).isFalse();
        assertThat(ytelse.getMedlemskap().harJobbetINorge()).isTrue();
        var lagretOpphold = ytelse.getMedlemskap().utenlandsopphold().perioder().values().iterator().next();
        assertThat(lagretOpphold.land().getLandkode()).isEqualTo("SWE");
        assertThat(lagretOpphold.jobbetIPerioden()).isFalse();
        assertThat(lagretOpphold.utenlandskNasjonalId()).isEqualTo("test-id");
        var lagretInntekt = ytelse.getInntekter().getOppgittePeriodeinntekter().first();
        assertThat(lagretInntekt.getArbeidstakerOgFrilansInntekt()).isEqualByComparingTo("1500.00");
        assertThat(lagretInntekt.getNæringsinntekt()).isEqualByComparingTo("0.00");
        assertThat(lagretInntekt.getYtelse()).isNull();

        var pdf = PapirsøknadPdfInnhold.fra("Test", IDENT.getIdent(), MOTTATT.toLocalDate(), START, opplysninger);
        assertThat(pdf.felter()).extracting(PapirsøknadPdfInnhold.Felt::verdi)
            .contains("Nei", "test-id", "SWE", "1500.00", "0.00", "Ikke oppgitt", opplysninger.begrunnelseForInnsending());
    }

    @Test
    void skal_bevare_ikke_relevante_svar_og_tomme_valgfrie_lister() {
        var opplysninger = AktivitetspengerPapirsøknadTjenesteTest.opplysninger();

        var søknad = PapirsøknadMapper.map(registrering, IDENT, opplysninger);
        Aktivitetspenger ytelse = søknad.getYtelse();

        assertThat(new AktivitetspengerSøknadValidator().valider(søknad)).isEmpty();
        assertThat(ytelse.getMedlemskap().harJobbetINorge()).isNull();
        assertThat(ytelse.getMedlemskap().harJobbetUtenforNorge()).isFalse();
        assertThat(ytelse.getMedlemskap().utenlandsopphold().perioder()).isEmpty();
        assertThat(ytelse.getInntekter()).isNull();
    }

    @Test
    void skal_avvise_ukjent_land_før_innsending_og_avvise_overlappende_opphold() {
        var ukjentLand = new PapirsøknadOpplysninger.Utenlandsopphold(
            START.minusYears(3), START.minusYears(2), "QZZ", false, null);
        var medlemskap = new PapirsøknadOpplysninger.Medlemskap(false, false, false, List.of(ukjentLand));
        var opplysninger = new PapirsøknadOpplysninger(START, Språkkode.nb, medlemskap, false, List.of(), null);

        assertThatThrownBy(() -> PapirsøknadMapper.map(registrering, IDENT, opplysninger))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Landkode");

        var opphold = new PapirsøknadOpplysninger.Utenlandsopphold(
            START.minusYears(3), START.minusYears(2), "SWE", false, null);
        var overlapp = new PapirsøknadOpplysninger.Utenlandsopphold(
            START.minusYears(2), START.minusYears(1), "DNK", true, null);
        var overlappende = new PapirsøknadOpplysninger(START, Språkkode.nb,
            new PapirsøknadOpplysninger.Medlemskap(false, false, false, List.of(opphold, overlapp)), false, List.of(), null);

        assertThatThrownBy(() -> PapirsøknadMapper.map(registrering, IDENT, overlappende))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("overlappe");
    }

    @Test
    void skal_avvise_overlappende_og_duplikate_inntektsperioder_før_sortering_kan_fjerne_dem() {
        var periode = new PapirsøknadOpplysninger.Inntekt(START, START.plusDays(2), BigDecimal.TEN, null, null);
        var sammePeriode = new PapirsøknadOpplysninger.Inntekt(START, START.plusDays(2), BigDecimal.ONE, null, null);
        var opplysninger = new PapirsøknadOpplysninger(START, Språkkode.nb,
            AktivitetspengerPapirsøknadTjenesteTest.opplysninger().medlemskap(), false, List.of(periode, sammePeriode), null);

        assertThatThrownBy(() -> PapirsøknadMapper.map(registrering, IDENT, opplysninger))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("overlappe");
    }
}
