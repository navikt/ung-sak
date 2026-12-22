package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.AktivitetspengerSøknadValidator;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class AktivitetspengerPapirsøknadMapperTest {

    private static final LocalDate SØKNADSDATO = LocalDate.of(2026, 12, 1);

    @Test
    void skal_lage_søknad_som_er_gyldig_og_kan_leses_av_mottaket() {
        var papirsøknad = new AktivitetspengerPapirsøknad(
            PersonIdent.fra("14430175875"), SØKNADSDATO, true, true, false, new JournalpostId("999"), "ABC-123");

        Søknad søknad = AktivitetspengerPapirsøknadMapper.tilSøknad(papirsøknad);
        Søknad lest = JsonUtils.fromString(JsonUtils.toString(søknad), Søknad.class);

        assertThat(new AktivitetspengerSøknadValidator().valider(søknad)).isEmpty();
        assertThat(lest.getMottattDato()).isEqualTo(SØKNADSDATO.atStartOfDay(ZoneId.of("Europe/Oslo")));
        assertThat(lest.getJournalposter()).singleElement().satisfies(jp -> assertThat(jp.getJournalpostId()).isEqualTo("999"));
        Aktivitetspenger ytelse = lest.getYtelse();
        assertThat(ytelse.getSøknadsperiodeFom()).isEqualTo(SØKNADSDATO);
        assertThat(ytelse.getErBosattITrondheim()).isTrue();
        assertThat(ytelse.getMedlemskap().harBoddINorge()).isTrue();
        assertThat(ytelse.getMedlemskap().harJobbetUtenforNorge()).isFalse();
        assertThat(ytelse.getMedlemskap().utenlandsopphold()).isNotNull();
        assertThat(ytelse.getMedlemskap().utenlandsopphold().perioder()).isEmpty();
    }
}
