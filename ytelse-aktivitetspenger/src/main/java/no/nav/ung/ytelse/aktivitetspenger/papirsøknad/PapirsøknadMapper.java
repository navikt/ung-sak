package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.Versjon;
import no.nav.k9.søknad.felles.personopplysninger.Søker;
import no.nav.k9.søknad.felles.type.BegrunnelseForInnsending;
import no.nav.k9.søknad.felles.type.Journalpost;
import no.nav.k9.søknad.felles.type.Landkode;
import no.nav.k9.søknad.felles.type.NorskIdentitetsnummer;
import no.nav.k9.søknad.felles.type.Periode;
import no.nav.k9.søknad.felles.type.Språk;
import no.nav.k9.søknad.felles.type.SøknadId;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.medlemskap.Medlemskap;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.medlemskap.Utenlandsopphold;
import no.nav.k9.søknad.ytelse.ung.v1.inntekt.OppgittInntekt;
import no.nav.k9.søknad.ytelse.ung.v1.inntekt.OppgittInntektForPeriode;
import no.nav.ung.kodeverk.geografisk.Landkoder;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadOpplysninger;
import no.nav.ung.sak.typer.PersonIdent;

import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class PapirsøknadMapper {

    private PapirsøknadMapper() {
    }

    public static Søknad map(AktivitetspengerPapirsøknad registrering, PersonIdent ident,
                            PapirsøknadOpplysninger opplysninger) {
        var medlemskap = opplysninger.medlemskap();
        validerPerioder(medlemskap.utenlandsopphold().stream()
            .map(p -> new Periode(p.fom(), p.tom())).toList());
        validerPerioder(opplysninger.inntekter().stream()
            .map(p -> new Periode(p.fom(), p.tom())).toList());
        Map<Periode, Utenlandsopphold.UtenlandsoppholdPeriodeInfo> opphold = new TreeMap<>();
        for (var periode : medlemskap.utenlandsopphold()) {
            Landkoder.fraKode(periode.land());
            var nøkkel = new Periode(periode.fom(), periode.tom());
            opphold.put(nøkkel, new Utenlandsopphold.UtenlandsoppholdPeriodeInfo(
                Landkode.of(periode.land()), periode.jobbetIPerioden(), periode.utenlandskNasjonalId()));
        }
        var ytelse = new Aktivitetspenger()
            .medSøknadsperiodeFom(opplysninger.startdato())
            .medErBosattITrondheim(opplysninger.erBosattITrondheim())
            .medMedlemskap(new Medlemskap(medlemskap.harBoddINorge(), medlemskap.harJobbetINorge(),
                medlemskap.harJobbetUtenforNorge(), new Utenlandsopphold(opphold)));
        if (!opplysninger.inntekter().isEmpty()) {
            var inntekter = new LinkedHashSet<OppgittInntektForPeriode>();
            for (var inntekt : opplysninger.inntekter()) {
                inntekter.add(new OppgittInntektForPeriode(inntekt.arbeidstakerOgFrilansInntekt(),
                    inntekt.næringsinntekt(), inntekt.ytelse(), new Periode(inntekt.fom(), inntekt.tom())));
            }
            ytelse.medInntekter(new OppgittInntekt(inntekter));
        }
        var søknad = new Søknad()
            .medVersjon(Versjon.of("1.0.0"))
            .medSøknadId(SøknadId.of(registrering.getId().toString()))
            .medMottattDato(registrering.getMottattTidspunkt().atZone(ZoneId.of("Europe/Oslo")))
            .medSpråk(Språk.of(opplysninger.språkkode().getOffisiellKode()))
            .medKildesystem(Kildesystem.PUNSJ)
            .medSøker(new Søker(NorskIdentitetsnummer.of(ident.getIdent())))
            .medJournalpost(new Journalpost()
                .medJournalpostId(registrering.getOriginalJournalpostId().getVerdi())
                .medInneholderMedisinskeOpplysninger(false)
                .medInformasjonSomIkkeKanPunsjes(false))
            .medYtelse(ytelse);
        if (opplysninger.begrunnelseForInnsending() != null) {
            søknad.medBegrunnelseForInnsending(new BegrunnelseForInnsending()
                .medBegrunnelseForInnsending(opplysninger.begrunnelseForInnsending()));
        }
        return søknad;
    }

    private static void validerPerioder(List<Periode> perioder) {
        Periode forrige = null;
        for (var periode : perioder.stream().sorted().toList()) {
            if (periode.getFraOgMed().isAfter(periode.getTilOgMed())
                || (forrige != null && !forrige.getTilOgMed().isBefore(periode.getFraOgMed()))) {
                throw new IllegalArgumentException("Perioder må være gyldige og kan ikke overlappe");
            }
            forrige = periode;
        }
    }
}
