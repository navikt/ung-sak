package no.nav.ung.sak.domene.registerinnhenting;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.inntekt.InntektskomponentenInntektsfilter;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.InntektAbonnement;
import no.nav.ung.sak.behandlingslager.tilkjentytelse.InntektAbonnementRepository;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Dependent
public class InntektAbonnentTjeneste {

    private static final Logger log = LoggerFactory.getLogger(InntektAbonnentTjeneste.class);

    private InntektAbonnementRepository inntektAbonnementRepository;
    private InntektAbonnentKlient inntektAbonnentKlient;
    private FagsakTjeneste fagsakTjeneste;
    private TpsTjeneste tpsTjeneste;


    public InntektAbonnentTjeneste() {
        // for CDI proxy
    }

    @Inject
    public InntektAbonnentTjeneste(InntektAbonnementRepository inntektAbonnementRepository,
                                   InntektAbonnentKlient inntektAbonnentKlient,
                                   FagsakTjeneste fagsakTjeneste, TpsTjeneste tpsTjeneste) {
        this.inntektAbonnementRepository = inntektAbonnementRepository;
        this.inntektAbonnentKlient = inntektAbonnentKlient;
        this.fagsakTjeneste = fagsakTjeneste;
        this.tpsTjeneste = tpsTjeneste;
    }

    public void opprettAbonnement(AktørId aktørId, Periode periode) {
        var åpneFagsaker = fagsakTjeneste.finnFagsakerForAktør(aktørId).stream()
            .filter(Fagsak::erÅpen)
            .limit(2)
            .toList();
        if (åpneFagsaker.size() > 1) {
            throw new IllegalStateException("Fant flere åpne fagsaker for aktør");
        }

        var eksisterendeAbonnement = inntektAbonnementRepository.hentAbonnementForAktør(aktørId).orElse(null);
        if (eksisterendeAbonnement != null) {
            if (eksisterendeAbonnement.getPeriode().tilPeriode().equals(periode)) {
                log.info("Prøver å opprette abonnement for aktør, men abonnementID = {} eksisterer allerede for denne periode", eksisterendeAbonnement.getAbonnementId());
                return;
            } else {
                log.info("Prøver å opprette abonnement for aktør for periode {}, men det finnes allerede et abonnement for periode {} med id {}. Avslutter og oppretter ny.",
                    periode, eksisterendeAbonnement.getPeriode(), eksisterendeAbonnement.getAbonnementId());
                avsluttAbonnement(eksisterendeAbonnement);
            }
        }

        Fagsak åpenFagsak = åpneFagsaker.stream()
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Fant ingen åpen fagsak"));

        var tomFagsakPeriode = åpenFagsak.getPeriode().getTomDato();

        var personIdent = tpsTjeneste.hentFnr(aktørId).orElseThrow();

        //pga validering i inntektskomponenten må bevaringstidImåneder være minst differansen mellom fom og nå. Legger på en ekstra måned i tilfelle forsinkelse
        int bevarlingtidIMåneder = (int) ChronoUnit.MONTHS.between(YearMonth.from(periode.getFom()), YearMonth.now()) + 2;
        long abonnementId = inntektAbonnentKlient.opprettAbonnement(
            personIdent,
            velgRiktigFormål(åpenFagsak.getYtelseType()),
            velgRiktigFilter(åpenFagsak.getYtelseType()),
            YearMonth.from(periode.getFom()),
            YearMonth.from(periode.getTom()),
            YearMonth.from(tomFagsakPeriode).atEndOfMonth().plusMonths(1), // Lytter på hendelser en måned etter fagsakens tom dato for å fange opp sene inntektsrapporeringer.
            bevarlingtidIMåneder
        );
        inntektAbonnementRepository.lagre(new InntektAbonnement(String.valueOf(abonnementId), aktørId, periode, tomFagsakPeriode));
    }

    private static List<String> velgRiktigFilter(FagsakYtelseType ytelseType) {
        return switch (ytelseType) {
            case UNGDOMSYTELSE -> List.of(InntektskomponentenInntektsfilter.UNG.getOffisiellKode());
            case AKTIVITETSPENGER -> List.of(InntektskomponentenInntektsfilter.AKTIVITETSPENGER.getOffisiellKode());
            default -> throw new IllegalArgumentException("Hadde ikke inntektsfilter for ytelse " + ytelseType);
        };
    }

    private static String velgRiktigFormål(FagsakYtelseType ytelseType) {
        return switch (ytelseType) {
            case UNGDOMSYTELSE -> InntektskomponentenInntektsfilter.UNG.getFormål();
            case AKTIVITETSPENGER -> InntektskomponentenInntektsfilter.AKTIVITETSPENGER.getFormål();
            default -> throw new IllegalArgumentException("Hadde ikke inntektsfilter for ytelse " + ytelseType);
        };
    }

    public Optional<Long> hentFørsteSekvensnummer() {
        Optional<Long> resultat = inntektAbonnentKlient.hentStartSekvensnummer(LocalDate.now());
        log.info("Forsøkte å hente første sekvensnummer for hendelser fra inntektskomponenten, fikk {}", resultat.orElse(null));
        return resultat;
    }

    public List<InntektHendelse> hentNyeInntektHendelser(long startSekvensnummer) {
        log.info("Henter inntektshendelser fra sekvensnummer={}", startSekvensnummer);

        return inntektAbonnentKlient.hentAbonnentHendelser(startSekvensnummer,
                List.of(
                    InntektskomponentenInntektsfilter.UNG.getOffisiellKode(),
                    InntektskomponentenInntektsfilter.AKTIVITETSPENGER.getOffisiellKode())
            ).stream()
            .map(InntektHendelseMapper::tilDomene)
            .toList();
    }

    public void avsluttAbonnentHvisFinnes(AktørId aktørId) {
        inntektAbonnementRepository.hentAbonnementForAktør(aktørId)
            .ifPresent(this::avsluttAbonnement);
    }

    private void avsluttAbonnement(InntektAbonnement abonnement) {
        inntektAbonnentKlient.avsluttAbonnement(Long.parseLong(abonnement.getAbonnementId()));
        inntektAbonnementRepository.slettAbonnement(abonnement);
        log.info("Avsluttet abonnement med id={}", abonnement.getAbonnementId());
    }

    public record InntektHendelse(Long sekvensnummer, AktørId aktørId, Periode periode,
                                  List<InntektskomponentenInntektsfilter> påvirketFilter) {
    }

    private static class InntektHendelseMapper {
        static InntektHendelse tilDomene(InntektAbonnentKlient.AbonnementHendelse hendelse) {
            return new InntektHendelse(
                hendelse.sekvensnummer(),
                new AktørId(hendelse.norskident()),
                new Periode(hendelse.maaned()),
                hendelse.filter().stream().map(InntektskomponentenInntektsfilter::fraOffisiellKode).toList()
            );
        }
    }
}
