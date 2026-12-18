package no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessurs;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType;
import no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursResourceType;
import no.nav.k9.felles.sikkerhet.abac.TilpassetAbacAttributt;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknad;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.AktivitetspengerPapirsøknadTjeneste;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadDokument;

import static no.nav.ung.sak.web.app.tjenester.fordeling.aktivitetspenger.AktivitetspengerPapirSøknadRestTjeneste.BASE_PATH;

/**
 * Midlertidige Swagger-endepunkter for å registrere papirsøknader om aktivitetspenger.
 * Drift-tilgang med fnr gir både rollesjekk og personsjekk i sif-abac-pdp.
 */
@Path(BASE_PATH)
@ApplicationScoped
@Transactional
public class AktivitetspengerPapirSøknadRestTjeneste {

    static final String BASE_PATH = "/papir/aktivitetspenger";
    static final String TOGGLE = "PAPIRSOKNAD_AKTIVITETSPENGER_ENABLED";
    private static final String TAG = "papirsøknad-aktivitetspenger";

    private AktivitetspengerPapirsøknadTjeneste papirsøknadTjeneste;
    private boolean registreringErSlåttPå;

    public AktivitetspengerPapirSøknadRestTjeneste() {
        // For Rest-CDI
    }

    @Inject
    public AktivitetspengerPapirSøknadRestTjeneste(AktivitetspengerPapirsøknadTjeneste papirsøknadTjeneste,
                                                   @KonfigVerdi(value = TOGGLE, required = false, defaultVerdi = "false") boolean registreringErSlåttPå) {
        this.papirsøknadTjeneste = papirsøknadTjeneste;
        this.registreringErSlåttPå = registreringErSlåttPå;
    }

    @POST
    @Path("/hent-original-pdf")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces("application/pdf")
    @Operation(summary = "Henter den skannede papirsøknaden",
        description = "Viser papirsøknaden fra arkivet. Slett den nedlastede fila når du er ferdig.",
        tags = TAG)
    @BeskyttetRessurs(action = BeskyttetRessursActionType.READ, resource = BeskyttetRessursResourceType.DRIFT)
    public Response hentOriginal(@NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) HentAktivitetspengerPapirsøknadDto dto) {
        PapirsøknadDokument dokument = papirsøknadTjeneste.hentOriginal(PersonIdent.fra(dto.deltakerIdent()), dto.journalpostId());
        return Response.ok(dokument.dokument(), "application/pdf")
            .header("Content-Disposition", "inline; filename=\"" + dokument.filnavn() + "\"")
            .build();
    }

    @POST
    @Path("/journalfor-original")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Kall 1: journalfører papirsøknaden mot saken",
        description = "Finner eller oppretter en sak for ikke-digital bruker og journalfører den skannede papirsøknaden mot saken. "
            + "Er dokumentet allerede journalført et annet sted, knyttes en kopi til saken. "
            + "Bruk journalpostId fra svaret i kall 2 og ved gjentatte kall. "
            + "Oppgaven i Gosys for papirsøknaden må lukkes manuelt.",
        tags = TAG)
    @BeskyttetRessurs(action = BeskyttetRessursActionType.CREATE, resource = BeskyttetRessursResourceType.DRIFT)
    public JournalførtPapirsøknadDto journalførOriginal(@NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) JournalførAktivitetspengerPapirsøknadDto dto) {
        sjekkAtRegistreringErSlåttPå();
        var journalført = papirsøknadTjeneste.journalførOriginal(PersonIdent.fra(dto.deltakerIdent()), dto.journalpostId(), dto.søknadsdato());
        return new JournalførtPapirsøknadDto(journalført.saksnummer().getVerdi(), journalført.journalpostId().getVerdi());
    }

    @POST
    @Path("/registrer-soknad")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Kall 2: registrerer søknadsopplysningene",
        description = "Lager PDF og JSON i k9-format, ferdigstiller journalposten mot saken og sender søknadsopplysningene til dokumentmottaket. "
            + "Svaret betyr at søknaden er mottatt for videre behandling, ikke at saksbehandlingen er ferdig. "
            + "Bruk strukturertJournalpostId for å gjenoppta en allerede opprettet søknad uten ny journalpost. "
            + "409 ved ny opprettelse betyr ikke at søknaden er mottatt. Finn journalposten i arkivet og gjenoppta. "
            + "Støtter bare søkere som har bodd sammenhengende i Norge og ikke har jobbet utenfor Norge de siste 5 årene.",
        tags = TAG)
    @BeskyttetRessurs(action = BeskyttetRessursActionType.CREATE, resource = BeskyttetRessursResourceType.DRIFT)
    public RegistrertPapirsøknadDto registrerSøknad(
        @NotNull @Valid @QueryParam("erBosattITrondheim") @Parameter(description = "Bor søkeren i Trondheim kommune?") Boolean erBosattITrondheim,
        @NotNull @Valid @QueryParam("harBoddINorge") @Parameter(description = "Har søkeren bodd sammenhengende i Norge de siste 5 årene?") Boolean harBoddINorge,
        @NotNull @Valid @QueryParam("harJobbetUtenforNorge") @Parameter(description = "Har søkeren jobbet utenfor Norge de siste 5 årene?") Boolean harJobbetUtenforNorge,
        @NotNull @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) RegistrerAktivitetspengerPapirsøknadDto dto) {
        sjekkAtRegistreringErSlåttPå();
        var papirsøknad = new AktivitetspengerPapirsøknad(
            PersonIdent.fra(dto.deltakerIdent()),
            dto.søknadsdato(),
            erBosattITrondheim,
            harBoddINorge,
            harJobbetUtenforNorge,
            dto.journalpostIdForPapirsøknad(),
            dto.portenReferanse());
        return new RegistrertPapirsøknadDto(papirsøknadTjeneste.registrerSøknad(papirsøknad, dto.strukturertJournalpostId()).journalpostId());
    }

    private void sjekkAtRegistreringErSlåttPå() {
        if (!registreringErSlåttPå) {
            throw new PapirsøknadAvvistException(PapirsøknadAvvistException.Årsak.IKKE_TILGJENGELIG,
                "Registrering av papirsøknader om aktivitetspenger er slått av.");
        }
    }
}
