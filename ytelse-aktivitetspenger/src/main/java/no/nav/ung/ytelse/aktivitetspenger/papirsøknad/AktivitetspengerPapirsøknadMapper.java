package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.Versjon;
import no.nav.k9.søknad.felles.personopplysninger.Søker;
import no.nav.k9.søknad.felles.type.Journalpost;
import no.nav.k9.søknad.felles.type.NorskIdentitetsnummer;
import no.nav.k9.søknad.felles.type.Språk;
import no.nav.k9.søknad.felles.type.SøknadId;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.medlemskap.Medlemskap;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.medlemskap.Utenlandsopphold;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

public class AktivitetspengerPapirsøknadMapper {

    private static final ZoneId NORSK_TIDSSONE = ZoneId.of("Europe/Oslo");

    private AktivitetspengerPapirsøknadMapper() {
    }

    public static Søknad tilSøknad(AktivitetspengerPapirsøknad papirsøknad) {
        return tilSøknad(papirsøknad, SøknadId.of(UUID.randomUUID().toString()));
    }

    static Søknad tilSøknad(AktivitetspengerPapirsøknad papirsøknad, SøknadId søknadId) {
        return new Søknad()
            .medVersjon(Versjon.of("1.0.0"))
            .medMottattDato(papirsøknad.søknadsdato().atStartOfDay(NORSK_TIDSSONE))
            .medSpråk(Språk.NORSK_BOKMÅL)
            .medKildesystem(Kildesystem.PUNSJ)
            .medSøknadId(søknadId)
            .medSøker(new Søker(NorskIdentitetsnummer.of(papirsøknad.søker().getIdent())))
            .medJournalpost(new Journalpost()
                .medJournalpostId(papirsøknad.originalJournalpostId().getVerdi())
                .medInneholderMedisinskeOpplysninger(false)
                .medInformasjonSomIkkeKanPunsjes(false))
            .medYtelse(new Aktivitetspenger()
                .medSøknadsperiodeFom(papirsøknad.søknadsdato())
                .medErBosattITrondheim(papirsøknad.erBosattITrondheim())
                // Mottaket leser utenlandsopphold uten null-sjekk, så den må være satt.
                .medMedlemskap(new Medlemskap(
                    papirsøknad.harBoddINorge(),
                    null,
                    papirsøknad.harJobbetUtenforNorge(),
                    new Utenlandsopphold(Map.of()))));
    }
}
