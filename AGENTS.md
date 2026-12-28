# AGENTS.md — ung-sak

## Repository Overview
`ung-sak` er en Maven multi-module monolitt for saksbehandling av ungdomsprogramytelsen.

## Architecture
- `behandlingslager`: persistens og domenelagring (Hibernate/JPA, repositories).
- `domenetjenester`: domene- og forretningslogikk.
- `behandlingsprosess`: orkestrering/tilstandsmaskin for behandling.
- `web`: Jetty/Jersey REST API med OpenAPI-annotasjoner.
- `migreringer`: Flyway-migreringer og databaseskjema-initialisering.
- `formidling` og `formidling-pdfgen-templates`: dokumentgenerering.

## Domain Notes: Forlenget periode
- `UngdomsprogramMaksPeriode` er sentral modell for maks varighet og inneholder `harForlengetPeriode`, `periodeMaksDato` og hjemmel.
- `periodeMaksDato` fra register er kilde til sannhet for maksdato. Unngaa lokal materialisering av sluttdato for aapne perioder.
- Hendelsesflyt bruker `UNGDOMSPROGRAM_FORLENGET_PERIODE`.
- Startpunkt for ny vurdering ved forlenget periode avhenger av endring i `periodeMaksDato` (diff-sporing), ikke kun boolsk flagg.
- Revurdering ved forlenget periode skal vise triggerperioden (de nye 8 ukene), ikke hele opprinnelig programperiode.

## Domain Notes: Opphør ved maksdato
- Når ungdomsprogramytelsen nærmer seg maksdato (260/300 virkedager), skal deltaker varsles ~3 uker før og få uttale seg før opphør.
- Batch `VarselOpphørVedMaksdatoBatchTask` (cron ~07:30) spawner `VarselOpphørVedMaksdatoTask`, som henter løpende `UNGDOMSYTELSE`-fagsaker (`AktuelleFagsakerForMaksdatoVarselRepository`), bruker `periodeMaksDato` fra registergrunnlag (kilde til sannhet) og oppretter revurdering med årsak `RE_VARSEL_OPPHOR_VED_MAKSDATO` innenfor 3-ukers vindu (`MaksdatoOpphørVarslingPeriode.VARSEL_UKER_FØR_MAKSDATO = 3`).
- Batch-tasker bruker felles baseklasse `DuplikatbeskyttetBatchTask` (unngår duplikate child-tasks på FEILET/KLAR/VETO); delt med inntektskontroll- og høysats-batch.
- Etterlysning av type `UTTALELSE_OPPHOR_VED_MAKSDATO` opprettes i `VurderKompletthetSteg` via `UngEtterlysningOppretter` -> `MaksdatoEtterlysningTjeneste`. Oppgave til deltaker (`BEKREFT_OPPHOR_VED_MAKSDATO`) lages av `OpphørVedMaksdatoOppgaveOppretter`; behandlingen settes på vent (autopunkt `AUTO_SATT_PÅ_VENT_REVURDERING`). Oppgavens `sluttdato` vises til deltaker som «siste dag med ytelsen» (Min side-varsel og journalført PDF i ung-brukerdialog-api) og skal være `min(programperiode-tom, periodeMaksDato)` — aldri rå programperiode-tom, som er `TIDENES_ENDE` for åpne perioder (TSFF-3275).
- Bruker-svar: `EndringType.OPPHOR_VED_MAKSDATO` og bekreftelse `Bekreftelse.Type.UNG_OPPHOR_VED_MAKSDATO` håndteres av `GenerellOppgaveBekreftelseHåndterer`; etterlysning markeres `MOTTATT_SVAR` -> behandling tas av vent.
- Overstyring: `ProsessTriggerFilter` filtrerer bort `RE_VARSEL_OPPHOR_VED_MAKSDATO` når forlenget periode (`RE_HENDELSE_FORLENGET_PERIODE_UNGDOMSPROGRAM`) eller manuelt opphør (`RE_HENDELSE_OPPHØR_UNGDOMSPROGRAM`) også finnes. Samme overstyringsprinsipp følges i brevregler (`OpphørVedMaksdatoStrategy`, `EndringAvslagStrategy`, `ForlengetPeriodeStrategy`) og i årsaks-/periodevisning.
- Naturlig avslutning: `UngdomsprogramOpphørFagsakTilVurderingUtleder` ignorerer opphørshendelse når `opphørsdato == periodeMaksDato` (unngår duplikat revurdering).
- Ytelsesperioder etter maksdato: `UngdomsytelseKvalifiserteYtelsesperioderTjeneste` kapper programperioden mot `periodeMaksDato`. Kappingen er nødvendig fordi fagsakperioden (startdato + 52 uker − 1 dag) kan gå forbi maksdato, og fordi uttaket ikke avslår helgen rett etter maksdato. Uten kappingen ble måneden etter maksdato regnet som ytelsesmåned. Det ga rapporteringsoppgave og inntektskontroll for den måneden (TSFF-3515, f.eks. maksdato fredag 30.10 og kontroll for november). Hvert periodegrunnlag kappes mot sin egen maksdato: gjeldende grunnlag via `UngdomsprogramPeriodeTjeneste.finnPeriodeTidslinjeKappetMotMaksdato` og initielt grunnlag i behandlingen via `finnInitiellPeriodeTidslinjeKappetMotMaksdato`. Ikke kapp det initielle grunnlaget mot gjeldende maksdato, for da skjules en endret maksdato (f.eks. forlenget periode) for `ManglendeKontrollperioderTjeneste` og `RyddingAvInntektsrapporteringUtleder`. Initielt grunnlag brukes i stedet for forrige vedtak, slik at det også virker i førstegangsbehandlinger. I revurderinger er det en kopi av grunnlaget i forrige vedtak (`GrunnlagKopiererUngdomsytelse`). Forlenges perioden etter at rapporteringsfristen for de nye månedene er passert, oppretter `ManglendeKontrollperioderTjeneste` en kontrollbehandling for dem. Det er forventet. `UngdomsprogramPeriodeTjeneste.finnPeriodeTidslinje` er fortsatt ukappet, fordi andre konsumenter (bl.a. opphørshendelser) trenger registerperioden.
- Brev/kodeverk: `DokumentMalType.OPPHOR_VED_MAKSDATO_DOK`, `TemplateType.OPPHOR_VED_MAKSDATO`, `opphør_ved_maksdato.hbs`, `BehandlingVisningsnavn.OPPHØR_VED_MAKSDATO`, `ÅrsakTilVurdering.OPPHØR_VED_MAKSDATO`. `RE_VARSEL_OPPHOR_VED_MAKSDATO` inngår i `BehandlingÅrsakType.årsakerForInnhentingAvProgramperiode()`.
- Ren varsel-opphør-behandlingsflyt = behandlingen har **utelukkende** årsak `RE_VARSEL_OPPHOR_VED_MAKSDATO`. Da skal det IKKE trigges inntektskontroll/programperiodeendring-varsling (`UngEtterlysningOppretter`), og `MaksdatoEtterlysningTjeneste` hardfeiler dersom ingen etterlysning ble opprettet — for å hindre vedtak/brev om opphør uten kontradiksjon. Har behandlingen tilleggsårsaker (f.eks. inntektskontroll) eller er overstyrt, kjøres alt som før og det hardfeiles ikke.
- Dedup i utvelgelsen ekskluderer fagsaker med aktiv `RE_VARSEL_OPPHOR_VED_MAKSDATO`-trigger som overlapper maksdato, OG fagsaker med åpen behandling (status != `AVSLU`/`IVED`) med samme årsak.
- Ved endringer i opphør-ved-maksdato: hold sammen batch/utvelgelse, etterlysning/varsling, mottak av bekreftelse, startpunkt/steg, brev og dedup i samme leveranse.

## Domain Notes: Opphevelse av opphør
- Lar en veileder rette et feilaktig opphør ved å slette sluttdatoen i ung-deltakelse-opplyser — typisk aktuelt når bruker får medhold i klage på opphør av ungdomsprogrammet. Det er ikke behov for varsel til bruker i disse tilfellene, siden bruker allerede har vært i kontakt med Nav i forkant.
- Egen hendelse `UngdomsprogramOpphørOpphevetHendelse` (kontrakt, se PR #1453) brukes i stedet for å gjenbruke opphørshendelsen, siden flyt og brev er forskjellig.
- `UngdomsprogramOpphørOpphevetFagsakTilVurderingUtleder` (`@HendelseTypeRef("UNGDOMSPROGRAM_OPPHØR_OPPHEVET")`) utleder perioden som revurderes: fra dagen etter tidligere opphørsdato og fram til **uendret** `periodeMaksDato` (maksdato forholder seg kun til startdato, og skal ikke endres av opphevelsen). Selve gjenåpningen av programperioden skjer automatisk ved re-innhenting av periodegrunnlag fra register i den påfølgende revurderingen — utlederen avgjør kun hvilken fagsak/periode som skal revurderes, ikke periodeinnholdet. Idempotent dersom periodegrunnlaget allerede strekker seg forbi tidligere opphørsdato.
- `BehandlingÅrsakType.RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM` inngår i `årsakerForInnhentingAvProgramperiode()` slik at programperioden hentes på nytt fra register ved revurderingen.
- Ren opphevelse-av-opphør-behandlingsflyt = behandlingens (relevante) årsaker består **kun** av `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM` (ev. sammen med den nå utdaterte `RE_HENDELSE_OPPHØR_UNGDOMSPROGRAM` — se under). Da opprettes ingen etterlysninger/oppgaver til bruker i det hele tatt (`UngEtterlysningOppretter`). Har behandlingen reelle tilleggsårsaker (f.eks. `RE_KONTROLL_REGISTER_INNTEKT`), kjøres kontroll av inntekt og varsel om opphør ved maksdato som normalt — men programperiodeendring-etterlysningen (sluttdato/periode) hoppes **alltid** over når opphevelses-årsaken er til stede, siden periodegrunnlag-diffen da alltid skyldes selve opphevelsen, som ikke skal gi ny uttalelse.
- Selvutløst etterkontroll (skill fra punktet over — dette gjelder *nye* årsaker opphevelsen selv skaper, ikke allerede eksisterende tilleggsårsaker): `KontrollerteInntektperioderTjeneste.ryddPerioderFritattForKontrollEllerTilVurderingIBehandlingen` fritar første/siste måned i programperioden for kontroll. Når et tidligere opphør korter ned sluttdatoen slik at en allerede kontrollert måned blir ny (fritatt) siste måned, mister den sin kontrollert-status. Gjenåpner opphevelsen perioden igjen, er måneden ikke lenger siste måned og trenger kontroll på nytt — men den fremstår da som "aldri kontrollert". `VurderManglendeKontrollAvPeriode`/`ManglendeKontrollperioderTjeneste` (kjører etter *ethvert* vedtak, uavhengig av `VurderKompletthetSteg`/`UngEtterlysningOppretter`) oppdager dette og oppretter automatisk en **ny** revurdering med årsak `RE_KONTROLL_REGISTER_INNTEKT` for opphevOpphør-behandlingen. Dette er forventet/riktig — ikke en bug — men kan overraske i saksbilder som viser en ekstra "Kontroll av inntekt"-behandling rett etter opphevelsen.
- Sammenslåing av hendelser på en åpen behandling: dersom opphevOpphør-hendelsen slås sammen med en fortsatt åpen behandling som venter på bekreftelse av det (nå opphevede) opphøret (jf. `OpprettRevurderingEllerOpprettDiffTask`), kan behandlingen ende opp med både `RE_HENDELSE_OPPHØR_UNGDOMSPROGRAM` og `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM`. Da avbrytes eventuelle ventende `UTTALELSE_ENDRET_SLUTTDATO`- og `UTTALELSE_ENDRET_PERIODE`-etterlysninger (`ProgramperiodeendringEtterlysningTjeneste.avbrytVentendeSluttdatoEtterlysninger` — begge etterlysningstyper dekkes for å håndtere gammel og ny programperiode-flyt), og den utdaterte opphør-årsaken teller ikke som en reell tilleggsårsak. Etterlysninger om endret startdato berøres ikke. Samme toleranse for den utdaterte årsaken gjelder i `BehandlingDtoUtil.utledVisningsnavn` (returnerer fortsatt `UNGDOMSPROGRAM_OPPHØR_OPPHEVET`, ikke `FLERE_BEHANDLINGÅRSAKER`) — hold disse to stedene i sync ved videre endringer.
- Overstyring: `ProsessTriggerFilter` filtrerer bort `RE_VARSEL_OPPHOR_VED_MAKSDATO` når `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM` også finnes, på linje med forlenget periode og manuelt opphør.
- Periodevisning: `UtledStatusForPerioderPåBehandling.RELEVANTE_ÅRSAKER` inkluderer `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM` slik at behandlingen viser triggerperioden i sidepanelet (samme "diff-vindu"-mønster som forlenget periode, ikke hele programperioden fra startdato). `finnÅrsakerFraTriggereTidslinje` filtrerer i tillegg bort `RE_HENDELSE_OPPHØR_UNGDOMSPROGRAM` når opphevelses-årsaken er til stede, slik at kun «Opphevelse av opphør» vises — jf. samme "stale cause"-konvensjon som brukes i `UngEtterlysningOppretter`, `BehandlingDtoUtil` og `ProgramPeriodeStrategy`.
- Brev: `DefaultDetaljertResultatTidslinjeUtleder` produserer kun en tynn grunnlagstidslinje (behandlingsårsaker + vilkår + tilkjent ytelse) og gjør ingen egen utledning av «opphevet vs. avbrutt» eller stale-opphør-undertrykking. Selve avstemmingen mot periodegrunnlaget ligger i frittstående brev-strategier som hver avstemmer sin resultattype mot om programperioden er lukket/åpen, og som kombineres av resolveren (`YtelseVedtaksbrevRegler`): `ProgramPeriodeStrategy` (start-/sluttdato/opphør), `ForlengetPeriodeStrategy`, `OpphørVedMaksdatoStrategy` og `OpphørOpphevetStrategy`. `ProgramPeriodeStrategy` regner en `ENDRING_SLUTTDATO` som stale (og hopper over opphørs-/flyttebrev) når programperioden fortsatt er åpen — dvs. gjenåpnet av en opphevelse på samme behandling — via `UngdomsprogramOpphørUtleder.harLukketSluttdato` på periodegrunnlaget. `ForlengetPeriodeStrategy`/`OpphørVedMaksdatoStrategy` gir kun brev når perioden er åpen (ellers har det skjedd en reell sluttdatoendring).
- Brev/kodeverk: `DokumentMalType.OPPHOR_OPPHEVET_DOK`, `TemplateType.OPPHOR_OPPHEVET`, mal `opphør_opphevet.hbs`, `OpphørOpphevetStrategy` (bestiller opphevelse-brevet)/`OpphørOpphevetInnholdBygger`/`OpphørOpphevetDto` (viser tidligere sluttdato og gjeldende maksdato), `BehandlingVisningsnavn.UNGDOMSPROGRAM_OPPHØR_OPPHEVET`, `ÅrsakTilVurdering.UNGDOMSPROGRAM_OPPHØR_OPPHEVET`.
- **Opphevelsesbrev kun når opphøret faktisk ble vedtatt**: Dersom opphevelseshendelsen slås sammen med en behandling som ennå venter på uttalelse fra deltaker om opphøret (autopunkt `AUTO_SATT_PÅ_VENT_REVURDERING`, jf. punktet over) og deltaker ikke rekker å svare før opphevelsen kommer inn, ble opphøret aldri reelt vedtatt/iverksatt — da finnes det ikke noe opphørsbrev å oppheve, og «Opphør opphevet»-brevet skal **ikke** sendes. `OpphørOpphevetStrategy` sjekker derfor om originalbehandlingen (siste vedtatte, via `behandling.getOriginalBehandlingId()` + `UngdomsprogramPeriodeRepository`) faktisk hadde en **lukket** sluttdato (ikke `TIDENES_ENDE`) før brevet sendes — ved å sjekke `UngdomsprogramOpphørUtleder.harLukketSluttdato` på originalbehandlingens periodegrunnlag. Er opphøret ikke iverksatt returneres et eksplisitt «ingen brev, `IKKE_RELEVANT`»-resultat (ikke tom liste, som ville gitt fallback `IKKE_IMPLEMENTERT` og manuell «Fatt vedtak»). Behandlingsårsaken `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM` forblir synlig som normalt (append-only) selv om brevet uteblir — sporing av hva som skjedde dekkes av historikkinnslag-mekanismen i `RegisterdataEndringshåndterer`/`RegisterinnhentingHistorikkinnslagTjeneste` (se eget punkt under om påkrevd årsak-registrering). Se `YtelseVedtaksbrevReglerTest` og `OpphørTest`.
- **`RegisterdataEndringshåndterer.REGISTEROPPLYSNING_BEHANDLINGÅRSAKER` må inkludere `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM`**: Historikkinnslaget "Behandlingen oppdatert med nye opplysninger" (med årsakstekst) opprettes av `RegisterdataEndringshåndterer.lagHistorikkinnslag` kun for årsaker i dette settet — manglet en årsak her, ble historikkinnslaget stille utelatt (ingen feilmelding), til tross for at behandlingsårsaken selv fortsatt var synlig i behandlingsårsaker-visningen. Dette var opprinnelig glemt for opphevelse-av-opphør-årsaken, slik at verken det generiske eller det spesifikke innslaget dukket opp for rene opphevelser. Rettet ved å legge årsaken til i settet; regresjonstest i `RegisterdataEndringshåndtererTest`. Sjekk dette settet ved fremtidige nye hendelsestyper som skal reposisjonere behandlingen.
- **Opphør og opphevelse i samme vs. ulik behandling**: Avgjørende skille er om opphøret ble vedtatt i en tidligere, avsluttet behandling (gir eget «Opphør opphevet»-vedtaksbrev), eller om opphør og opphevelse havnet på **samme, fortsatt åpne** behandling (ingen brev — det finnes ikke noe opphørsvedtak å reversere). På brev-siden utleder `OpphørOpphevetStrategy` selv på behandlingsårsaken, og avgjør brev vs. ingen brev ved å hente originalbehandlingens periodegrunnlag og sjekke `UngdomsprogramOpphørUtleder.harLukketSluttdato` (`behandlingslager`, dvs. sluttdato != `TIDENES_ENDE`). Tilsvarende skille finnes også i `BehandlingÅrsakType`-domenet for visning: `BehandlingDtoUtil.utledVisningsnavn` (velger `BehandlingVisningsnavn.UNGDOMSPROGRAM_OPPHØR_OPPHEVET` vs. `UNGDOMSPROGRAM_OPPHØR_MOTTATT_OG_AVBRUTT_I_SAMME_BEHANDLING`) og `UtledStatusForPerioderPåBehandling.mapTilÅrsakTilVurdering` (velger `ÅrsakTilVurdering.UNGDOMSPROGRAM_OPPHØR_OPPHEVET` vs. `UNGDOMSPROGRAM_OPPHØR_MOTTATT_OG_AVBRUTT_I_SAMME_BEHANDLING` i periodevisningen) bruker samme `UngdomsprogramOpphørUtleder`, kun for tilfeller der behandlingsårsaken er `RE_HENDELSE_OPPHØR_OPPHEVET_UNGDOMSPROGRAM`. `ÅrsakTilVurdering.SAMMENHENG` (statisk 1:1-mapping `BehandlingÅrsakType`→`ÅrsakTilVurdering`) beholder default-mappingen til `UNGDOMSPROGRAM_OPPHØR_OPPHEVET`; overstyringen håndteres kontekstuelt i `mapTilÅrsakTilVurdering`, ikke i det statiske kartet.
- Brev-strategier for programperiode er delt opp og frittstående (jf. `VedtaksbrevInnholdbyggerStrategy` — «en strategi skal aldri inspisere andre strategiers resultater»): kombinasjoner (f.eks. forlengelse + opphevelse, eller opphør + opphevelse på samme behandling) håndteres av resolveren `YtelseVedtaksbrevRegler` (brev slår globalt ut ingen-brev; `IKKE_IMPLEMENTERT` kun når ingen strategi ga noe), ikke ved manuell aggregering i én strategi. Den delte «lukket/åpen sluttdato»-definisjonen ligger i `UngdomsprogramOpphørUtleder` (`finnLukketSluttdato`, `harLukketSluttdato`, `harÅpenSluttdato`) så den ikke drifter mellom strategiene. Utlederen gjør ingen repository-kall selv — kallestedet henter `UngdomsprogramPeriodeRepository.hentGrunnlag(...)` for behandlingen eller originalbehandlingen og sender inn grunnlaget.
- Ved endringer i opphevelse av opphør: hold sammen kontrakt (ung-deltakelse-opplyser), hendelsesutleder, etterlysningsunntak, prosesstrigger-overstyring, brev og periodevisning i samme leveranse.

## Domain Notes: Tilleggsstønader henter aktivitetspengeperioder
- Tilleggsstønader (`tilleggsstonader-integrasjoner`, namespace `tilleggsstonader`, gcp) henter innvilgede aktivitetspengeperioder med `POST /api/ekstern/tilleggsstonader/aktivitetspenger/perioder` (`TilleggsstonaderRestTjeneste`). Body: `{ident, fom, tom}` (fnr i body, ikke i url). Svar: `{perioder: [{fom, tom}]}`, tom liste ved ukjent person/ingen saker (ikke 404).
- `AktivitetspengerPerioderTjeneste` bruker gjeldende vedtak per fagsak (`finnSisteAvsluttedeIkkeHenlagteYtelsebehandling`) og samlet vilkårsutfall `OPPFYLT`, uavhengig av dagsats. Åpne behandlinger tas ikke med; opphør og revurderinger slår igjennom. Fagsaker på alle historiske aktørIder tas med (`AktørTjeneste.hentAlleAktørIderForPersonIdent`).
- Perioder som overlapper forespurt fom/tom returneres **uten å kuttes** (samme som EF), ellers får TS-oppfølgingen falske `TOM_ENDRET`.
- Tilgang: rent maskin-til-maskin via den generiske ressurstypen `EKSTERN_SYSTEM` (k9-felles) med påkrevd liste `@BeskyttetRessurs(eksterneSystemer = {...})` i formatet `cluster:namespace:app` (konstanter i `EksterneSystemer`). Beslutningen tas i k9-felles `PepImpl` uten kall til PDP: kun Azure client_credentials, systemet må både være pre-autorisert (Nais `accessPolicy.inbound`) **og** stå i listen på endepunktet. Saksbehandler-/TokenX-token avvises. Eksterne systemer skal ikke legges i `AppPdpRequestBuilderImpl.INTERNAL_CLUSTER_NAMESPACE` — da får de systemtilgang til hele API-et. `RestApiAbacTest` validerer annotasjonene, og `EksterneSystemerTilgangTest` sikrer at listen stemmer med Nais-oppsettet. Systemkall auditlogges ikke i ung-sak; TS har ansvaret for tilgangskontroll per person og revisjonslogg. Logg aldri fnr/aktørId fra endepunktet.
- Nytt eksternt system: legg til konstant i `EksterneSystemer`, bruk `resource = EKSTERN_SYSTEM` + `eksterneSystemer` på endepunktet, legg til `inbound`-regel i `deploy/<cluster>.yml`, og legg til systemet med endepunktene sine i tabellen i `EksterneSystemerTilgangTest`. Kall `EksterntKallLoggkontekst` i endepunktet (se under).
- Sporing av eksterne kall: `EksterntKallLoggkontekst` legger konsument, endepunkt og saksnumre i MDC (`prosess_konsument`, `prosess_endepunkt`, `prosess_saksnummer`), også for TS. Konsumenten er `azp_name` fra tokenet. `consumerId` i MDC kan kalleren styre selv med headeren `Nav-Consumer-Id`, så den brukes ikke. Saksnumrene er de som ligger bak svaret, kommaseparert. Uten treff settes ikke `prosess_saksnummer`. For TS returnerer `AktivitetspengerPerioderTjeneste` saksnumrene sammen med periodene (`InnvilgedePerioder`).
- Vedtakshendelsen (`ung-vedtakhendelse`) endres ikke for TS. Den planlagte `tilleggsstonader-oppfolging` vil bruke hendelsen som trigger og dette endepunktet for perioder.

## Domain Notes: Min side-mikrofrontend for aktivitetspenger
- Når en ny aktivitetspenger-fagsak opprettes, ber ung-sak ung-brukerdialog-api om å aktivere Min side-mikrofrontenden `aktivitetspenger-innsyn` for brukeren.
- Trigger: `AktivitetspengerMikrofrontendObserver` (`ytelse-aktivitetspenger`, pakke `minside`) lytter på `FagsakStatusEvent` og reagerer kun på `forrigeStatus == null` → `OPPRETTET` for `FagsakYtelseType.AKTIVITETSPENGER`. Fagsaker med `erIkkeDigitalBruker()` hoppes over — ikke-digitale brukere får ikke mikrofrontend foreløpig.
- Observeren oppretter `AktiverMikrofrontendBrukerdialogTask` (`brukerdialog.aktiver.mikrofrontend`), som kaller `UngBrukerdialogSakKlient.aktiverMikrofrontend` (`POST aktivitetspenger/mikrofrontend/aktiver`) med `AktiverMikrofrontendRequest`.
- ung-sak sender kun aktørId — aldri fnr. Logg kun saksnummer, aldri aktørId/fnr (ung-brukerdialog-api logger uten identifikatorer; callId kobler loggene).
- ung-brukerdialog-api eier statustabellen og Kafka-integrasjonen mot `min-side.aapen-microfrontend-v1` (mikrofrontend-id `aktivitetspenger-innsyn`, sensitivitet `high`). ung-sak har ingen Kafka-kobling mot Min side.
- Toggle `AKTIVITETSPENGER_MIKROFRONTEND_ENABLED` (default av). På i `dev-gcp` og prod; av i `app-vtp.properties` til en verdikjedetest finnes.
- Ingen automatisk deaktivering — deaktivering skjer kun manuelt via forvaltning i ung-brukerdialog-api (`POST /forvaltning/sak/mikrofrontend/aktivitetspenger/{aktiver,deaktiver}` med fnr og begrunnelse, DRIFT-tilgang; fnr slås opp til aktørId i PDL og lagres ikke). Samme endepunkt brukes til etterfylling av eksisterende fagsaker. Endret aktørId støttes ikke foreløpig.

## Domain Notes: Merknader til LOS (hastesak m.fl.)
- Portert fra k9-sak med samme kontrakt: `LosRestTjeneste` (`GET/POST /los/merknad`, `GET /los/merknad/fagsak`, `POST /los/merknad/slett`) og `LosMerknadTjeneste`. Endepunktene har `READ` på `FAGSAK`, slik at veileder også har tilgang (som i k9-sak).
- `MerknadType` (`HASTESAK` på behandling; `UTENLANDSSAK` på fagsak) lagres i `behandling_merknad`/`fagsak_merknad`, én aktiv rad per type (unik partiell indeks).
- Lagring og fjerning tar samme pessimistiske fagsakslås før merknadene leses. Låsen holdes til REST-transaksjonen som også lagrer LOS-hendelsen, er ferdig.
- Når en fagsaksmerknad legges til eller fjernes, får hver åpen behandling på fagsaken en egen LOS-hendelse. Hendelsen bruker behandlingens UUID og inneholder både behandlingens egne og fagsakens gjeldende merknadstyper.
- Endret sett av merknadstyper gir `ENDRET_BEHANDLINGMERKNAD` til LOS via `PubliserEventTask` (samme gruppe/sekvens som andre LOS-hendelser). `BehandlingProsessHendelse.merknader` inneholder kun typene. Friteksten sendes aldri til LOS, og endret fritekst alene gir ingen hendelse.

## Domain Notes: Vedtaksbrev-resultat
- Brev-genereringen har ingen resultatklassifisering (tidligere `DetaljertResultatType`). `DefaultDetaljertResultatTidslinjeUtleder` (felles for begge ytelser) produserer kun en tynn grunnlagstidslinje av `DetaljertResultat` (behandlingsårsaker, avslåtte/ikke-vurderte vilkår, tilkjent ytelse, `vurderesIBehandlingen`), og hver brev-strategi utleder selv om den er relevant.
- Grunnlaget krysses (`CROSS_JOIN`) med hele vilkårstidslinjen, så perioder utenfor vurdering er også med — med tomt årsaks-sett og `tilVurdering=false`. Typen `DetaljertResultatTidslinje` gjør skillet eksplisitt: `tilVurdering()` er normalen, `heleBildet()` brukes **kun** av avslagsstrategiene (som må kunne skille fullt avslag fra delvis). `harÅrsak(...)` spør alltid periodene til vurdering.
- Innholdbyggerne får samme `DetaljertResultatTidslinje` som strategiene og velger selv om de trenger hele vilkårsbildet eller kun `tilVurdering()`.
- Resolveren `YtelseVedtaksbrevRegler` kombinerer strategiene i tre faser (`OVERSTYRENDE_INGEN_BREV` → `OVERSTYRENDE_ENKELTBREV` → `NORMAL`); brev slår ut ingen-brev, og `IKKE_IMPLEMENTERT` er sikkerhetsnettet som gir manuell «Fatt vedtak». En strategi skal aldri inspisere andre strategiers resultater.
- Felles utledninger som deles av flere ytelser/byggere ligger i `formidling`-modulen (`EndringInntektUtleder`), ikke duplisert per ytelse.

## Domain Notes: Vedtatt ytelse til andre systemer (TSFF-3395)
- AVP og UPY kan ikke kombineres med andre livsoppholdsytelser (AAP, dagpenger, tiltakspenger o.l.). Andre ytelser og barnebidrag skal kunne hente hvilke perioder en bruker har AVP/UPY, og barnetillegg (antall barn). ung-sak lagrer derfor vedtakene selv med abakus' entitetsmodell (`vedtak_ytelse`/`ve_ytelse_anvist`), i stedet for å la k9-/fp-abakus være kilde. Utad bruker vi en egen kontrakt, ikke abakus' `YtelseV1`. Samordning er første bruk, men dataene kan brukes til andre formål, så navnene sier «vedtatt ytelse», ikke «samordning».
- Modulgrense: `domenetjenester/vedtatt-ytelse` (pakke `no.nav.ung.sak.vedtattytelse`) eier lagring og lesing: entitetene, `VedtakYtelseRepository`, `VedtakYtelseTjeneste` og `pu-default.vedtattytelse.orm.xml`. Modulen skal bare avhenge av felles typer i `behandlingslager-domene` og `kontrakt`, slik at den kan flyttes ut av ung-sak. Ikke importer behandling, fagsak, vilkår eller PDL der. Utledningen fra behandlingen (`VedtakYtelseUtleder`, `BarnetilleggTidslinjeTjeneste`) og taskene ligger i `domenetjenester/vedtak`, og migreringen ligger i `migreringer`. `EntityTest` i `behandlingslager/testutil` ser ikke modulen, men `RapporterUnmappedKolonnerIDatabaseTest` i `web` gjør det.
- Skriving er tilstandsløs: `VedtakFattetEventObserver` oppretter `LagreVedtattYtelseTask` (`vedtak.lagreVedtattYtelse`) for hvert iverksatt ytelsesvedtak. `VedtakYtelseUtleder` bygger hele vedtaket på nytt fra behandlingen, og `VedtakYtelseRepository.lagre` upserter på `vedtak_referanse` (behandling-uuid). Repositoryet avgjør hvilket vedtak som er aktivt per (saksnummer, ytelse): nyest `vedtatt_tidspunkt`, ved likhet høyest id. Skriveprosessen skal ikke se på hva som finnes fra før.
- Innhold: hele den innvilgede vedtaksperioden, ikke bare utbetalte måneder. Innvilget = samlet vilkårsutfall `OPPFYLT` snittet med `KvalifiserteYtelsesperioderTjeneste` (per ytelse). For UPY fjerner snittet perioder som er avslått i uttak (etter dødsfall og etter at 260/300 dager er brukt opp), siden de ikke ligger i vilkårsresultatet. Dette dekker også at maksdato flyttes bakover. For AVP er tjenesten bare vilkårsutfallet, så snittet endrer ingenting. Merk: AVP avslår foreløpig ikke perioder etter søkers død (`SØKER_HAR_AVGÅTT_MED_DØDEN` brukes ikke). Det er et eget hull i AVP og skal ikke kompenseres i `VedtakYtelseUtleder`. Fremtidige, ikke-beregnede måneder får anvisning uten dagsats (`null`), og måneder med 0 kr er med. Barnetillegg (antall barn og dagsats) hentes per ytelse via `BarnetilleggTidslinjeTjeneste` (`@FagsakYtelseTypeRef`) og settes også på måneder som ikke er beregnet. Én anvisning per sammenhengende periode med like verdier. Beløp regnes per anvisning som dagsats × virkedager, ikke som tilkjent beløp per måned, slik at det blir riktig når en måned splittes eller like måneder slås sammen. UPY bruker også vedtaksperioden og oppdateres ved forlengelse.
- Utnulling: et vedtak uten innvilget periode (fullt avslag eller opphør fra start) lagres med periode = vedtaksdato (1 dag) og ingen anvisninger. Det erstatter et tidligere innvilget vedtak som aktivt, slik at konsumenter ikke ser en gammel innvilgelse (samme mønster som k9-sak).
- Dette er bevisst forskjellig fra Kafka-utledningen (`VedtattYtelseTjeneste` → `ung-vedtakhendelse`), som bygger på tilkjent ytelse og filtrerer bort 0 kr. Ikke slå dem sammen uten avklaring.
- Lesing: `VedtakYtelseTjeneste.hentVedtak(aktørIder, periode)` returnerer egen kontrakt i `kontrakt/ekstern/ytelse` (`YtelseResponse`), slik at vi ikke er avhengige av abakus-kontrakten. Barnetillegg er ikke med i `YtelseResponse`, men hentes for seg med `hentBarnetillegg` (`BarnetilleggResponse`), slik at hver konsument bare får opplysningene den trenger. Der er bare perioder med barn med, og like naboperioder slås sammen. Forespørselen har bare fnr og periode, og begge ytelser returneres alltid. Kontrakten har verken status eller utbetalingsgrad: perioder betyr rett på ytelsen, også med 0 kr, og konsumentene skal stole på periodene. Utbetalingsgrad lagres heller ikke, fordi tilkjent beløp delt på full sats gjenspeiler inntektsreduksjon og kan feiltolkes som at ytelsene kan kombineres. Bare vedtak med minst én anvisning som overlapper forespørselen returneres, og periodene kuttes ikke. Kalleren slår opp fnr til alle aktørIder, også historiske (`AktørTjeneste.hentAlleAktørIderForPersonIdent`), slik at modulen ikke avhenger av PDL. Vedtakene lagres med aktørId og følger ikke fagsaken ved oppslag, så `AktørIdSplittTjeneste` flytter dem med `VedtakYtelseRepository.byttAktørId` ved aktørbytte.
- Backfill: `MigrerVedtattYtelseTask` (`migrer.vedtattYtelse`, property `dryrun`) går gjennom alle UPY/AVP-fagsaker i én task og lager én `LagreVedtattYtelseTask` per sak, for siste iverksatte (`IverksettingStatus.IVERKSATT`), ikke-henlagte ytelsesbehandling. Oppslag bruker bare aktivt vedtak, så historiske vedtak backfilles ikke. Historikken bygges opp av observeren fra nå av. Behandlinger i `IVERKSETTER_VEDTAK` hoppes over, siden observeren lagrer dem når iverksettingen er ferdig. Saker der siste vedtak allerede er lagret (`VedtakYtelseRepository.hentVedtakReferanser`), hoppes også over. Lagringstaskene opprettes i én `ProsessTaskGruppe` og kjøres parallelt. Ingen bolker, siden det er få saker. Dryrun logger antall saker uten å opprette lagringstasker.
- Nye entiteter må registreres i `META-INF/pu-default.vedtattytelse.orm.xml` i modulen, ellers ser ikke Hibernate dem.
- REST (`EksternYtelseRestTjeneste`, `EKSTERN_SYSTEM`): `POST /api/ekstern/ytelse/v1/vedtak` for AAP (`behandlingsflyt`), dagpenger (`dp-oppslag-ytelser`) og tiltakspenger (`tiltakspenger-saksbehandling-api`), og `POST /api/ekstern/ytelse/v1/barnetillegg` for barnebidrag (`bidrag-grunnlag`, i dev også `bidrag-grunnlag-feature`). Body `{ident, fom, tom}` for begge. Foreløpig bare i dev, inntil hjemmel er avklart. Prod-konstanter og inbound-regler kommer i egen PR. `azure-token-generator` har tilgang i dev for manuell testing og skal aldri inn i prod. Merk at apper i samme namespace (`k9saksbehandling`) alltid får `EKSTERN_SYSTEM`-tilgang via PepImpl, også i prod.
- Systemkall auditlogges ikke, verken av k9-felles eller i ung-sak. Hvert oppslag gir en infologg med antall vedtak, og konsument, endepunkt og saksnumre i MDC (`EksterntKallLoggkontekst`), som for TS. Aldri fnr eller aktørId.
- `YtelseRequest` har `@StandardAbacAttributt(FNR)` og endepunktene bruker `AbacAttributtSupplier`, selv om `EKSTERN_SYSTEM` bare vurderes på token og ikke bruker attributtene. Da får requesten personsjekk hvis den gjenbrukes i et endepunkt for innloggede brukere. `RestApiAbacTest` sjekker ikke hvilken supplier som brukes.
- Varsling av andre ytelser ved endring kommer senere. Logg aldri fnr/aktørId, bare saksnummer og antall.

## Tech Stack
- Java 25 (hovedkodebase)
- Java 21 (`kodeverk` og `kontrakt`)
- Maven
- PostgreSQL
- Flyway
- Jetty 12 + Jersey

## Build & Test Commands
```bash
mvn clean install
mvn test
mvn clean package -DskipTests
dev/generate-openapi-ts-client.sh
```

## Local Dev Prerequisites
- PostgreSQL maa vaere oppe med schema `ung_sak_unit` for tester.
- Lokal app bruker typisk schema `ung_sak`.
- Start DB via `k9-verdikjede/saksbehandling` (se `README.md`).
- Kjor `no.nav.ung.sak.db.util.Databaseskjemainitialisering` eller `mvn test-compile` ved behov for skjemaendringer.
- Lokal server startes via `JettyDevServer` med working directory `web`.
  Se `.github/instructions/lokal-kjoring.instructions.md`.

## Conventions
- Hold dependency-versjoner sentralt i root `pom.xml` med mindre modulspesifikk grunn finnes.
- Unngaa scopes i `dependencyManagement` med mindre eksisterende mønster tilsier det.
- API-endringer i `web` skal oppdatere OpenAPI og ved behov regenerere TypeScript-klient.
- Flyway-migreringer skal følge eksisterende naming/orden i `migreringer/src/main/resources/db/migration`.
- Behold pakke- og navnekonvensjoner under `no.nav.ung.sak.<module>...` (`*Repository`, `*Tjeneste`, `*Steg`).
- Bruk `Range<LocalDate>` med `@Type(PostgreSQLRangeType.class)` og `columnDefinition = "daterange"` for perioder i JPA-entiteter.
- I nye Flyway-migreringer skal SQL skrives med lowercase. Eksisterende migreringer trenger ikke omskrives kun for casing.
- Ved endringer for forlenget periode: oppdater baade hendelser, grunnlagsmodell (`UngdomsprogramMaksPeriode`), startpunktutledning og brev/API i samme leveranse.

### Lagrede kodeverdier
- Før du fjerner en kodeverdi eller endrer lagringskoden, spor hvordan verdien lagres og leses. Sjekk særlig JPA `AttributeConverter`, inkludert `@Convert` og `@Converter(autoApply = true)`, samt `@Enumerated` og andre kodeverksoppslag.
- Vurder eksisterende data i alle berørte tabeller og kolonner, også historiske og inaktive rader. At koden ikke lenger skriver verdien, eller at tester passerer med nye data, viser ikke at databasen er fri for den.
- Dokumenter vurderingen i PR-beskrivelsen: gammel og eventuell ny lagringskode, berørte tabeller/kolonner, og om data må migreres. Begrunn det konkret hvis migrering ikke er nødvendig. Skill mellom omnavning av en Java-konstant og endring av verdien som faktisk lagres, for eksempel `getKode()` kontra `EnumType.STRING`.
- Hvis eksisterende data blir uleselige eller får endret betydning, legg ved en ny Flyway-migrering eller behold eksplisitt lesestøtte for gammel kode. Vurder kompatibilitet under deployment og rollback. Verifiser lesing av gamle verdier og eventuell migrering med relevante tester.
- Ikke fjern lesestøtten uten en dokumentert migreringsvurdering. Er datatilstanden ukjent, oppgi hva som må avklares før merge.

## Boundaries
### Always
- Folg etablerte mønstre i modulen du endrer.
- Hold endringer smaaa og fokuserte.
- Kjor relevante tester for berorte moduler.
- Verifiser kombinasjonsflyt der forlenget periode samhandler med andre revurderingsaarsaker (f.eks. inntektskontroll).
- Verifiser kombinasjonsflyt der opphevelse av opphør samhandler med andre revurderingsaarsaker (ren behandlingsflyt vs. tilleggsårsaker).

### Ask First
- Store refaktoreringer paa tvers av modulgrenser.
- Innforing av nye rammeverk eller infrastrukturavhengigheter.
- Endringer i deploy/CI-oppsett uten tydelig behov.

### Never
- Commit hemmeligheter, tokens eller credentials.
- Bryt Java 21-kompatibilitet i `kodeverk`/`kontrakt`.
- Lag migreringer som ikke er Flyway-kompatible.

## Key References
- `README.md`
- `.github/workflows/build.yaml`
- `dokumentasjon/arkitekturbeslutninger.md`
- `migreringer/pom.xml`
- `web/README.md`
- PR-historikk for forlenget periode:
  - https://github.com/navikt/ung-sak/pull/1299
  - https://github.com/navikt/ung-sak/pull/1336
  - https://github.com/navikt/ung-sak/pull/1350
  - https://github.com/navikt/ung-sak/pull/1365
  - https://github.com/navikt/ung-sak/pull/1367
  - https://github.com/navikt/ung-sak/pull/1370
- PR-historikk for opphør ved maksdato:
  - https://github.com/navikt/ung-sak/pull/1333
  - https://github.com/navikt/ung-sak/pull/1449
- PR-historikk for opphevelse av opphør:
  - https://github.com/navikt/ung-sak/pull/1453
  - https://github.com/navikt/ung-sak/pull/1454
  - https://github.com/navikt/ung-sak/pull/1463
  - https://github.com/navikt/ung-sak/pull/1468
