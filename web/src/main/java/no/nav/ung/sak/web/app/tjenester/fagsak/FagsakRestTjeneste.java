package no.nav.ung.sak.web.app.tjenester.fagsak;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import no.nav.k9.felles.exception.ManglerTilgangException;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.k9.felles.sikkerhet.abac.*;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.sif.abac.kontrakt.abac.BeskyttetRessursActionAttributt;
import no.nav.sif.abac.kontrakt.abac.ResourceType;
import no.nav.sif.abac.kontrakt.abac.dto.OperasjonDto;
import no.nav.sif.abac.kontrakt.abac.dto.PersonerOperasjonDto;
import no.nav.sif.abac.kontrakt.abac.dto.SaksinformasjonDto;
import no.nav.sif.abac.kontrakt.abac.dto.SaksinformasjonOgPersonerTilgangskontrollInputDto;
import no.nav.ung.kodeverk.abac.AppAbacAttributtType;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandling.prosessering.task.TilbakeTilStartBehandlingTask;
import no.nav.ung.sak.behandling.revurdering.RevurderingTjeneste;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.aktør.PersoninfoBasis;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.behandlingslager.pip.PipRepository;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.kontrakt.AsyncPollingStatus;
import no.nav.ung.sak.kontrakt.ProsessTaskGruppeIdDto;
import no.nav.ung.sak.kontrakt.behandling.BehandlingOpprettingDto;
import no.nav.ung.sak.kontrakt.behandling.SakRettigheterDto;
import no.nav.ung.sak.kontrakt.behandling.SaksnummerDto;
import no.nav.ung.sak.kontrakt.fagsak.FagsakDto;
import no.nav.ung.sak.kontrakt.fagsak.FagsakInfoDto;
import no.nav.ung.sak.kontrakt.fagsak.MatchFagsak;
import no.nav.ung.sak.kontrakt.mottak.FinnSak;
import no.nav.ung.sak.kontrakt.person.PersonDto;
import no.nav.ung.sak.kontrakt.produksjonsstyring.SøkeSakEllerBrukerDto;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.web.app.rest.Redirect;
import no.nav.ung.sak.web.app.tjenester.behandling.BehandlingsoppretterTjeneste;
import no.nav.ung.sak.web.server.abac.AbacAttributtSupplier;
import no.nav.ung.sak.web.server.abac.AbacUtil;
import no.nav.ung.sak.web.server.abac.SifAbacPdpRestKlient;

import java.net.URISyntaxException;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static no.nav.k9.felles.sikkerhet.abac.BeskyttetRessursActionType.READ;
import static no.nav.ung.sak.økonomi.SendØkonomiOppdragTask.logger;

@Path("")
@ApplicationScoped
@Transactional
public class FagsakRestTjeneste {

    public static final String PATH = "/fagsak";
    public static final String STATUS_PATH = PATH + "/status";
    public static final String SISTE_FAGSAK_PATH = PATH + "/siste";
    public static final String SOK_PATH = PATH + "/sok";
    public static final String MATCH_PATH = PATH + "/match";

    public static final String BRUKER_PATH = PATH + "/bruker";
    public static final String RETTIGHETER_PATH = PATH + "/rettigheter";

    public static final String FJERN_IKKEDIGITAL_FLAGG = PATH + "/fjern-ikkedigital-flagg";

    private static final Predicate<String> predikatErFnr = søkestreng -> søkestreng.matches("\\d{11}");

    private FagsakApplikasjonTjeneste fagsakApplikasjonTjeneste;
    private FagsakTjeneste fagsakTjeneste;
    private BehandlingsoppretterTjeneste behandlingsoppretterTjeneste;
    private boolean klageAktivitetspengerEnabled;
    private boolean revurderingAktivitetspengerEnabled;
    private boolean opphørForutgåendeMedlemskapEnabled;
    private BehandlingRepository behandlingRepository;
    private ProsessTaskTjeneste taskTjeneste;
    private FagsakRepository fagsakRepository;

    private SifAbacPdpRestKlient abacPdpRestKlient;
    private PipRepository pipRepository;
    private TpsTjeneste tpsTjeneste;
    private Instance<RevurderingTjeneste> revurderingTjenester;

    public FagsakRestTjeneste() {
        // For Rest-CDI
    }

    @Inject
    public FagsakRestTjeneste(FagsakApplikasjonTjeneste fagsakApplikasjonTjeneste,
                              FagsakTjeneste fagsakTjeneste,
                              BehandlingsoppretterTjeneste behandlingsoppretterTjeneste,
                              @KonfigVerdi(value = "KLAGE_AVP_ENABLED", defaultVerdi = "false") boolean klageAktivitetspengerEnabled,
                              @KonfigVerdi(value = "REVURDERING_AVP_ENABLED", defaultVerdi = "false") boolean revurderingAktivitetspengerEnabled,
                              @KonfigVerdi(value = "OPPHOR_FORUTGAENDE_MEDLEMSKAP_AVP_ENABLED", defaultVerdi = "false") boolean opphørForutgåendeMedlemskapEnabled,
                              BehandlingRepository behandlingRepository,
                              ProsessTaskTjeneste taskTjeneste,
                              FagsakRepository fagsakRepository,
                              SifAbacPdpRestKlient abacPdpRestKlient, PipRepository pipRepository,
                              TpsTjeneste tpsTjeneste,
                              @Any Instance<RevurderingTjeneste> revurderingTjenester) {
        this.fagsakApplikasjonTjeneste = fagsakApplikasjonTjeneste;
        this.fagsakTjeneste = fagsakTjeneste;
        this.behandlingsoppretterTjeneste = behandlingsoppretterTjeneste;
        this.klageAktivitetspengerEnabled = klageAktivitetspengerEnabled;
        this.revurderingAktivitetspengerEnabled = revurderingAktivitetspengerEnabled;
        this.opphørForutgåendeMedlemskapEnabled = opphørForutgåendeMedlemskapEnabled;
        this.behandlingRepository = behandlingRepository;
        this.taskTjeneste = taskTjeneste;
        this.fagsakRepository = fagsakRepository;
        this.abacPdpRestKlient = abacPdpRestKlient;
        this.pipRepository = pipRepository;
        this.tpsTjeneste = tpsTjeneste;
        this.revurderingTjenester = revurderingTjenester;
    }

    @GET
    @Path(STATUS_PATH)
    @Operation(description = "Url for å polle på fagsak mens behandlingprosessen pågår i bakgrunnen(asynkront)", summary = "Returnerer link til enten samme (hvis ikke ferdig) eller redirecter til /fagsak dersom asynkrone operasjoner er ferdig.", tags = "fagsak", responses = {
        @ApiResponse(responseCode = "200", description = "Returnerer Status", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AsyncPollingStatus.class))),
        @ApiResponse(responseCode = "303", description = "Pågående prosesstasks avsluttet", headers = @Header(name = HttpHeaders.LOCATION)),
        @ApiResponse(responseCode = "418", description = "ProsessTasks har feilet", headers = @Header(name = HttpHeaders.LOCATION), content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AsyncPollingStatus.class)))
    })
    @Produces(MediaType.APPLICATION_JSON)
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public Response hentFagsakMidlertidigStatus(@Context HttpServletRequest request,
                                                @NotNull @QueryParam("saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto idDto,
                                                @QueryParam("gruppe") @Valid @TilpassetAbacAttributt(supplierClass = IngenTilgangsAttributter.class) ProsessTaskGruppeIdDto gruppeDto)
        throws URISyntaxException {
        Saksnummer saksnummer = idDto.getVerdi();
        String gruppe = gruppeDto == null ? null : gruppeDto.getGruppe();
        Optional<AsyncPollingStatus> prosessTaskGruppePågår = fagsakApplikasjonTjeneste.sjekkProsessTaskPågår(saksnummer, gruppe);
        return Redirect.tilFagsakEllerPollStatus(request, saksnummer, prosessTaskGruppePågår.orElse(null));
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path(PATH)
    @Operation(description = "Hent fagsak for saksnummer", tags = "fagsak", responses = {
        @ApiResponse(responseCode = "200", description = "Returnerer fagsak", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FagsakDto.class))),
        @ApiResponse(responseCode = "404", description = "Fagsak ikke tilgjengelig")
    })
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public Response hentFagsak(@NotNull @QueryParam("saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto s) {

        Saksnummer saksnummer = s.getVerdi();
        FagsakSamlingForBruker view = fagsakApplikasjonTjeneste.hentFagsakForSaksnummer(saksnummer);
        List<FagsakDto> list = tilDtoer(view, _ -> true);
        if (list.isEmpty()) {
            // return 403 Forbidden istdf 404 Not Found (sikkerhet - ikke avslør for mye)
            return Response.status(Status.FORBIDDEN).build();
        } else if (list.size() == 1) {
            return Response.ok(list.get(0)).build();
        } else {
            throw new IllegalStateException(
                "Utvikler-feil: fant mer enn en fagsak for saksnummer [" + saksnummer + "], skal ikke være mulig: fant " + list.size());
        }
    }

    @SuppressWarnings("resource")
    @POST
    @Path(SISTE_FAGSAK_PATH)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(description = "Finn siste eksisterende fagsak.", summary = ("Finn siste fagsak som matcher søkekriteriene"), tags = "fordel")
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response finnSisteFagsak(@Parameter(description = "Oppretter fagsak") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) FinnSak finnSakDto) {
        var ytelseType = finnSakDto.getYtelseType();

        AktørId bruker = finnSakDto.getAktørId();
        var periode = finnSakDto.getPeriode();

        var fagsak = fagsakTjeneste.finnFagsakerForAktør(bruker)
            .stream()
            .filter(f -> Objects.equals(f.getYtelseType(), ytelseType))
            .filter(f -> periode == null || f.getPeriode().overlapper(DatoIntervallEntitet.fra(periode)))
            .sorted(Comparator.comparing(Fagsak::getPeriode).thenComparing(Fagsak::getOpprettetTidspunkt).reversed())
            .findFirst();

        return fagsak.isPresent()
            ? Response.ok(tilFagsakDto(null, fagsak.get())).build()
            : Response.status(Status.NO_CONTENT).build();
    }

    @GET
    @Path(BRUKER_PATH)
    @Operation(description = "Hent brukerdata for aktørId", tags = "fagsak", responses = {
        @ApiResponse(responseCode = "200", description = "Returnerer person", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = PersonDto.class))),
        @ApiResponse(responseCode = "404", description = "Person ikke tilgjengelig")
    })
    @Produces(MediaType.APPLICATION_JSON)
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    public Response hentBrukerForFagsak(@NotNull @QueryParam("saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto s) {
        var personInfo = fagsakApplikasjonTjeneste.hentBruker(s.getVerdi());
        if (personInfo.isEmpty()) {
            return Response.status(Status.NOT_FOUND).build();
        }
        var dto = mapFraPersoninfoBasis(personInfo.get());
        return Response.ok(dto).build();
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Path(RETTIGHETER_PATH)
    @Operation(description = "Hent rettigheter for saksnummer", tags = "fagsak", responses = {
        @ApiResponse(responseCode = "200", description = "Returnerer rettigheter", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = SakRettigheterDto.class))),
        @ApiResponse(responseCode = "404", description = "Fagsak ikke tilgjengelig")
    })
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public Response hentRettigheter(@NotNull @QueryParam("saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto s) {
        var fagsak = fagsakTjeneste.finnFagsakGittSaksnummer(s.getVerdi().getSaksnummer(), false);
        if (fagsak.isEmpty()) {
            return Response.status(Status.NOT_FOUND).build();
        }
        var fagsakId = fagsak.map(Fagsak::getId).orElseThrow();
        var gyldigeVurderingsPerioder = behandlingsoppretterTjeneste.finnGyldigeVurderingsperioderPrÅrsak(fagsak.get());

        var erAktivitetspenger = fagsak.get().getYtelseType() == FagsakYtelseType.AKTIVITETSPENGER;
        // Opphør ved forutgående medlemskap har egen toggle, uavhengig av de andre revurderingsårsakene for aktivitetspenger
        var gyldigePerioderPerÅrsak = !erAktivitetspenger
            ? gyldigeVurderingsPerioder
            : gyldigeVurderingsPerioder.stream()
                .filter(it -> it.årsak() == BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP ? opphørForutgåendeMedlemskapEnabled : revurderingAktivitetspengerEnabled)
                .toList();

        var oppretting = BehandlingType.getYtelseBehandlingTyper().stream()
            .map(bt -> new BehandlingOpprettingDto(bt, behandlingsoppretterTjeneste.kanOppretteNyBehandlingAvType(fagsakId, bt), gyldigePerioderPerÅrsak))
            .filter(dto -> !erAktivitetspenger || dto.getBehandlingType() != BehandlingType.REVURDERING || revurderingAktivitetspengerEnabled || !gyldigePerioderPerÅrsak.isEmpty())
            .collect(Collectors.toList());

        if (!erAktivitetspenger || klageAktivitetspengerEnabled) {
            oppretting.add(new BehandlingOpprettingDto(BehandlingType.KLAGE, true, List.of()));
        }

        var dto = new SakRettigheterDto(oppretting, List.of());
        return Response.ok(dto).build();
    }

    @POST
    @Path(SOK_PATH)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(description = "Søk etter saker på saksnummer eller fødselsnummer", tags = "fagsak", summary = ("Spesifikke saker kan søkes via saksnummer. " +
        "Oversikt over saker knyttet til en deltaker kan søkes via fødselsnummer eller d-nummer."))
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.APPLIKASJON  /* HAXX: gjør filtrering av resultat isdf normal tilgangssjekk her. 99 av 100 ganger skal vanlig tilgangssjekk benyttes istedet. **/)
    // HAXX årsak til annerledes tilgangskontroll her, er at en en person kan ha tilgang til saker med UNG og ikke Aktivitetspenger og motsatt
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public List<FagsakDto> søkFagsaker(@Parameter(description = "Søkestreng kan være saksnummer, fødselsnummer eller D-nummer.") @Valid @TilpassetAbacAttributt(supplierClass = IngenTilgangsAttributter.class) SøkeSakEllerBrukerDto søkestreng) {
        String søk = søkestreng.getSearchString();
        FagsakSamlingForBruker view;
        if (predikatErFnr.test(søk)) {
            FagsakYtelseType ytelseType = Optional.ofNullable(søkestreng.getYtelseType()).orElse(FagsakYtelseType.UNGDOMSYTELSE);
            Optional<Personinfo> bruker = tpsTjeneste.hentBrukerForFnr(new PersonIdent(søk), ytelseType);
            if (bruker.isEmpty()) {
                return List.of();
            }
            // Tilgang til personen sjekkes før sakene hentes.
            sjekkTilgangTilPerson(bruker.get().getAktørId());
            view = fagsakApplikasjonTjeneste.hentSakerForBruker(bruker.get());
        } else {
            view = fagsakApplikasjonTjeneste.hentFagsakForSaksnummer(new Saksnummer(søk));
        }
        List<FagsakDto> resultat = tilDtoer(view, this::skalVises);

        if (!view.getFagsakInfoer().isEmpty() && resultat.isEmpty()) {
            //for å gi melding til saksbehandler/veileder om det finnes sak, men at man ikke har tilgang
            throw new ManglerTilgangException("UNG-452971", "Mangler til gang til alle saker som passet med søket");
        }
        return resultat;
    }

    private void sjekkTilgangTilPerson(AktørId aktørId) {
        OperasjonDto operasjon = new OperasjonDto(ResourceType.FAGSAK, BeskyttetRessursActionAttributt.READ, Set.of());
        PersonerOperasjonDto input = new PersonerOperasjonDto(List.of(new no.nav.sif.abac.kontrakt.person.AktørId(aktørId.getAktørId())), List.of(), operasjon);
        if (!abacPdpRestKlient.sjekkTilgangTilPersonerForInnloggetBrukerUngOgAktivitetspenger(input).harTilgang()) {
            throw new ManglerTilgangException("UNG-452972", "Mangler tilgang til personen");
        }
    }

    private boolean skalVises(Fagsak fagsak) {
        Set<AktørId> personer = pipRepository.hentAktørIdKnyttetTilFagsaker(Set.of(fagsak.getSaksnummer()));
        List<no.nav.sif.abac.kontrakt.person.AktørId> aktørIder = personer.stream().map(it -> new no.nav.sif.abac.kontrakt.person.AktørId(it.getAktørId())).toList();
        OperasjonDto operasjon = new OperasjonDto(ResourceType.FAGSAK, BeskyttetRessursActionAttributt.READ, Set.of());
        SaksinformasjonDto saksinformasjonDto = new SaksinformasjonDto(Set.of(), null, AbacUtil.oversettFagstatus(fagsak.getStatus()).orElse(null), AbacUtil.oversettYtelseType(fagsak.getYtelseType()));
        SaksinformasjonOgPersonerTilgangskontrollInputDto input = new SaksinformasjonOgPersonerTilgangskontrollInputDto(aktørIder, List.of(), operasjon, saksinformasjonDto);
        return switch (fagsak.getYtelseType()) {
            case AKTIVITETSPENGER -> abacPdpRestKlient.sjekkTilgangForInnloggetBrukerAktivitetspenger(input).harTilgang();
            case UNGDOMSYTELSE -> abacPdpRestKlient.sjekkTilgangForInnloggetBrukerUng(input).harTilgang();
            default -> throw new IllegalStateException("Fikk ikke-støttet ytelsetype: " + fagsak.getYtelseType());
        };
    }

    @POST
    @Path(MATCH_PATH)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(description = "Søk etter saker på ytelse og deltaker", tags = "fagsak", summary = ("Finner matchende fagsaker for angitt ytelse, bruker, etc.. "))
    @BeskyttetRessurs(action = READ, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public List<FagsakInfoDto> matchFagsaker(@Parameter(description = "Match kritierer for å lete opp fagsaker") @Valid @TilpassetAbacAttributt(supplierClass = MatchFagsakAttributter.class) MatchFagsak matchFagsak) {
        List<FagsakInfoDto> fagsaker = fagsakApplikasjonTjeneste.matchFagsaker(matchFagsak.getYtelseType(),
            matchFagsak.getBruker(),
            matchFagsak.getPeriode()
        );
        return fagsaker;
    }

    @POST
    @Path(FJERN_IKKEDIGITAL_FLAGG)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(description = "Setter en ikke-digital bruker til å være digital", tags = "fagsak", summary = ("Setter en ikke-digital bruker til å være digital"))
    @BeskyttetRessurs(action = BeskyttetRessursActionType.UPDATE, resource = BeskyttetRessursResourceType.FAGSAK)
    @SuppressWarnings("findsecbugs:JAXRS_ENDPOINT")
    public Response fjernIkkedigitalFlagg(@NotNull @QueryParam("saksnummer") @Valid @TilpassetAbacAttributt(supplierClass = AbacAttributtSupplier.class) SaksnummerDto s) {
        var fagsak = fagsakTjeneste.finnFagsakGittSaksnummer(s.getVerdi().getSaksnummer(), false);
        if (fagsak.isEmpty()) {
            return Response.status(Status.NOT_FOUND).build();
        }

        if (!fagsak.get().erIkkeDigitalBruker()) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        fagsakRepository.fjernIkkedigitalFlagg(fagsak.get().getId());

        final Optional<Behandling> behandling = finnBehandlingSomKanSendesTilbakeTilStart(s.getVerdi());
        if (behandling.isEmpty()) {
            logger.warn("Kunne ikke finne åpen behandling for: {}", s.getVerdi());
        } else {
            final ProsessTaskData prosessTaskData = ProsessTaskData.forProsessTask(TilbakeTilStartBehandlingTask.class);
            prosessTaskData.setCallIdFraEksisterende();
            prosessTaskData.setBehandling(fagsak.get().getId(), behandling.get().getId(), fagsak.get().getAktørId().getId());
            taskTjeneste.lagre(prosessTaskData);
        }
        return Response.ok().build();
    }

    private List<FagsakDto> tilDtoer(FagsakSamlingForBruker view, Function<Fagsak, Boolean> skalVises) {
        if (view.isEmpty()) {
            return new ArrayList<>();
        }
        Personinfo brukerInfo = view.getBrukerInfo();

        PersonDto personDto = new PersonDto(
            brukerInfo.getNavn(),
            brukerInfo.getAlderIDag(),
            String.valueOf(brukerInfo.getPersonIdent().getIdent()),
            brukerInfo.getDiskresjonskode(),
            brukerInfo.getDødsdato(),
            brukerInfo.getAktørId());

        List<FagsakDto> dtoer = new ArrayList<>();
        for (var info : view.getFagsakInfoer()) {
            if (skalVises.apply(info.getFagsak())) {
                dtoer.add(tilFagsakDto(personDto, info.getFagsak()));
            }
        }
        return dtoer;
    }

    private FagsakDto tilFagsakDto(PersonDto personDto, Fagsak fagsak) {
        Boolean kanRevurderingOpprettes = FagsakYtelseTypeRef.Lookup.find(revurderingTjenester, fagsak.getYtelseType()).orElseThrow()
            .kanRevurderingOpprettes(fagsak);
        var periode = new Periode(fagsak.getPeriode().getFomDato(), fagsak.getPeriode().getTomDato());
        return new FagsakDto(
            fagsak.getSaksnummer(),
            fagsak.getYtelseType(),
            fagsak.getStatus(),
            periode,
            personDto,
            kanRevurderingOpprettes,
            fagsak.getOpprettetTidspunkt(),
            fagsak.getEndretTidspunkt(),
            fagsak.erIkkeDigitalBruker()
        );
    }

    private PersonDto mapFraPersoninfoBasis(PersoninfoBasis pi) {
        return new PersonDto(pi.getNavn(),
            pi.getAlder(),
            String.valueOf(pi.getPersonIdent().getIdent()),
            pi.getDiskresjonskode(),
            pi.getDødsdato(),
            pi.getAktørId());
    }

    public static class MatchFagsakAttributter implements Function<Object, AbacDataAttributter> {

        @Override
        public AbacDataAttributter apply(Object obj) {
            var m = (MatchFagsak) obj;
            var abac = AbacDataAttributter.opprett();
            abac.leggTil(AppAbacAttributtType.YTELSETYPE, m.getYtelseType());
            Optional.ofNullable(m.getBruker()).map(PersonIdent::getIdent).ifPresent(v -> abac.leggTil(AppAbacAttributtType.SAKER_MED_FNR, v));
            Optional.ofNullable(m.getBruker()).map(PersonIdent::getAktørId).ifPresent(v -> abac.leggTil(AppAbacAttributtType.SAKER_MED_AKTØR_ID, v));
            // må ha minst en aktørid eller fnr
            if (abac.getVerdier(AppAbacAttributtType.SAKER_MED_FNR).isEmpty() && abac.getVerdier(AppAbacAttributtType.SAKER_MED_AKTØR_ID).isEmpty()) {
                throw new IllegalArgumentException("Må ha minst en aktørid eller fnr oppgitt");
            }
            return abac;
        }
    }

    public static class IngenTilgangsAttributter implements Function<Object, AbacDataAttributter> {
        @Override
        public AbacDataAttributter apply(Object obj) {
            return AbacDataAttributter.opprett();
        }
    }

    private Optional<Behandling> finnBehandlingSomKanSendesTilbakeTilStart(Saksnummer saksnummer) {
        final List<Behandling> behandlinger = behandlingRepository.hentAbsoluttAlleBehandlingerForSaksnummer(saksnummer)
            .stream()
            .filter(Behandling::erYtelseBehandling)
            .filter(b -> !b.erStatusFerdigbehandlet())
            .toList();

        if (behandlinger.isEmpty()) {
            return Optional.empty();
        }
        if (behandlinger.size() > 1) {
            throw new IllegalStateException("Flere åpne behandlinger på én fagsak er ikke støttet i denne tasken ennå.");
        }
        return Optional.of(behandlinger.get(0));
    }
}
