package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadOpplysninger;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public record PapirsøknadPdfInnhold(String navn, String ident, LocalDate mottattDato,
                                   LocalDate registrertDato, List<Felt> felter) {

    public static PapirsøknadPdfInnhold fra(String navn, String ident, LocalDate mottattDato,
                                           LocalDate registrertDato, PapirsøknadOpplysninger opplysninger) {
        var felt = new ArrayList<Felt>();
        felt.add(new Felt("Søkt startdato", opplysninger.startdato().toString()));
        felt.add(new Felt("Språk", opplysninger.språkkode().getKode()));
        felt.add(new Felt("Bosatt i Trondheim", svar(opplysninger.erBosattITrondheim())));
        var medlemskap = opplysninger.medlemskap();
        felt.add(new Felt("Har bodd i Norge", svar(medlemskap.harBoddINorge())));
        felt.add(new Felt("Har jobbet i Norge", svar(medlemskap.harJobbetINorge())));
        felt.add(new Felt("Har jobbet utenfor Norge", svar(medlemskap.harJobbetUtenforNorge())));
        for (var opphold : medlemskap.utenlandsopphold()) {
            felt.add(new Felt("Utenlandsopphold", opphold.fom() + " – " + opphold.tom()));
            felt.add(new Felt("Land", opphold.land()));
            felt.add(new Felt("Jobbet i perioden", svar(opphold.jobbetIPerioden())));
            felt.add(new Felt("Utenlandsk nasjonal ID", tekst(opphold.utenlandskNasjonalId())));
        }
        if (medlemskap.utenlandsopphold().isEmpty()) {
            felt.add(new Felt("Utenlandsopphold", "Ingen oppgitt"));
        }
        for (var inntekt : opplysninger.inntekter()) {
            felt.add(new Felt("Inntektsperiode", inntekt.fom() + " – " + inntekt.tom()));
            felt.add(new Felt("Arbeidstaker- og frilansinntekt", tekst(inntekt.arbeidstakerOgFrilansInntekt())));
            felt.add(new Felt("Næringsinntekt", tekst(inntekt.næringsinntekt())));
            felt.add(new Felt("Ytelse", tekst(inntekt.ytelse())));
        }
        if (opplysninger.inntekter().isEmpty()) {
            felt.add(new Felt("Inntekter", "Ingen oppgitt"));
        }
        felt.add(new Felt("Begrunnelse for innsending", tekst(opplysninger.begrunnelseForInnsending())));
        return new PapirsøknadPdfInnhold(navn, ident, mottattDato, registrertDato, List.copyOf(felt));
    }

    private static String svar(Boolean verdi) {
        return verdi == null ? "Ikke oppgitt" : verdi ? "Ja" : "Nei";
    }

    private static String tekst(Object verdi) {
        return verdi == null ? "Ikke oppgitt" : verdi.toString();
    }

    @Override
    public String toString() {
        return "PapirsøknadPdfInnhold";
    }

    public record Felt(String navn, String verdi) {
        @Override
        public String toString() {
            return navn;
        }
    }
}
