# ung-sak

[![](https://github.com/navikt/ung-sak/workflows/Bygg%20og%20deploy/badge.svg)](https://github.com/navikt/ung-sak/actions?query=workflow%3A%22Bygg+og+deploy%22) [![](https://github.com/navikt/k9-verdikjede/workflows/Tester%20saksbehandling/badge.svg)](https://navikt.github.io/k9-verdikjede)

Dette er repository for kildkode applikasjonen for saksbehandling av ungdomsprogramytelsen

# Utvikling
   
## Enhetstester
Start postgres først for å kjøre alle enhetstester. Bruker schema ung_sak_unit i
[Verdikjede](https://github.com/navikt/k9-verdikjede/tree/master/saksbehandling)
`git clone git@github.com:navikt/k9-verdikjede.git; cd k9-verdikjede/saksbehandling; ./update-versions.sh; docker-compose up postgres`  

Kjør `no.nav.ung.sak.db.util.Databaseskjemainitialisering` for å få med skjemaendringer

## Lokal utvikling
1. Start postgres først. Bruker schema ung_sak lokalt
   `cd dev; docker-compose up postgres`

2. Start webserver fra f.eks. IDE
   Start `JettyDevServer` med working directory satt til `web`.
   Konfigurasjonen leses fra `web/app-local.properties` og `web/app-vtp.properties` i working
   directory.

Swagger: http://localhost:8901/ung/sak/swagger

### Generering av openapi spesifikasjon og typescript klient.

I build pipeline blir det automatisk generert en ung-sak.openapi.json fil som beskriver rest apiet på samme måte som 
swagger serveren. Denne fila blir deretter brukt til å automatisk generere et typescript klientbibliotek som kan brukes
til å kommunisere med serveren fra nettleser.

Generert typescript klient blir publisert som **GitHub npm pakke [@navikt/ung-sak-typescript-client](https://github.com/navikt/ung-sak/pkgs/npm/ung-sak-typescript-client)**

Ved behov kan openapi spesifikasjon og typescript klient genereres i lokalt utviklingsmiljø.

Man kan kjøre dette script:

```bash
dev/generate-openapi-ts-client.sh
```

Eller en av intellij run konfigurasjonene som heter `web/generate typescript client`

Dette vil generere fil _web/src/main/resources/openapi-ts-client/ung-sak.openapi.json_. Deretter vil den 
kjøre docker image for å generere typescript klient ut fra generert openapi.json fil.

Generert typescript/javascript blir plassert i _web/target/ts-client_.

Man kan deretter linke direkte til denne plassering fra web koden som skal bruke den, som beskrevet i 
[ung-sak-web/.../backend/README](https://github.com/navikt/ung-sak-web/tree/master/packages/v2/backend#lokal-ung-sak-typescript-client-bruk)

På denne måten kan man teste om backend endringer fører til feil i frontend før man pusher til github.

Se også [openapi-ts-client/README](web/src/main/resources/openapi-ts-client/README.md) for mer teknisk info.

## Tilkobling til database
For å koble til databasen kan man kjøre dette hjelpeskriptet, som bruker [`nais cloudsql`](https://cli.nais.io/nais_cloudsql.html):

```shell script
./scripts/nais-postgres.sh --app ung-sak --environment dev-gcp --team k9saksbehandling --reason "<begrunnelse>"
```

`--environment` kan være `dev-gcp` eller `prod-gcp`. Valgfrie flagg: `--all-privileges` (gir alle rettigheter på skjemaet i `prepare`) og `--port` (lokal port for proxy, default `5432`).

## Papirsøknad om aktivitetspenger

Skannede inngående søknader på tema AVP med søknadens brevkode og kanal
`SKAN_IM`, `SKAN_NETS` eller `SKAN_PEN` oppretter automatisk en punsjeoppgave.
Samme originaljournalpost gir bare én registrering. Oppgaven kan opprettes uten
sak og søkt startdato; journalføringssteget nedenfor knytter den til en sak uten
å endre registrerings-ID. Disse søknadene skal ikke også gi en Gosys-oppgave.
`POST /oppgave` med `{registreringId, søkerIdent}` henter registreringen også
før sakstilknytning, med persontilgangskontroll og kontroll av at oppgaven
tilhører personen. Ident sendes i body, ikke i URL.

API-et under `/api/aktivitetspenger/papirsoknad` bruker en allerede skannet
originaljournalpost på tema AVP. Ingen filer lastes opp, og papirkanalen endrer
ikke om personen er digital bruker.

1. `POST /journalfor` med `{søkerIdent, journalpostId, startdato}` finner eller
   oppretter en aktivitetspengesak og journalfører originalen i samme REST-kall.
2. `POST /send-inn` med `{saksnummer, registreringId, opplysninger}`
   journalfører lesbar PDF og strukturert JSON på saken.
   JSON behandles gjennom ordinær søknadsmottaksflyt. Mottaksdatoen er
   originaljournalpostens registrerte mottaksdato, ikke tidspunktet for punsjing.

Begge POST-kall returnerer `202` med en `PapirsøknadResponse`. Bruk
`GET /registrering?saksnummer=...&registreringId=...` for å følge status og
`GET /registreringer?saksnummer=...` for å finne registreringene på saken igjen.
En automatisk opprettet oppgave starter med `VENTER_PÅ_JOURNALFØRING`.
Ved journalføring går status til `KLAR_FOR_REGISTRERING`. Når den strukturerte
søknaden er journalført, blir status `INNSENDT` og oppgaven `LUKKET`.
`INNSENDT` betyr ikke at søknaden er ferdig mottatt eller behandlet i
saksbehandlingen. Ordinært mottak fortsetter asynkront. Det er ikke nødvendig
å følge en bakgrunnstask for journalføringen.

Feil i journalføring returneres i REST-kallet uten å endre den lagrede
statusen. Saksbehandler kan prøve igjen. Dokarkiv deltar ikke i
databasetransaksjonen, så gjentaking gjenbruker den stabile eksternreferansen
og kontrollerer arkivert JSON mot innsendingen. En delvis opprettet journalpost
ferdigstilles før oppgaven lukkes.

`opplysninger` har samme innhold som ordinær søknad: startdato, språk, bosted i
Trondheim, medlemskapsopplysninger med utenlandsopphold, inntekter og eventuell
begrunnelse for innsending. Se OpenAPI for felter og valideringsregler.
Papirregistreringen lagrer ikke skjemasvar, navn eller fødselsnummer.
Senere oppslag returnerer status og journalpostreferanser, ikke innsendte
skjemasvar. PDF/JSON beholdes i arkivet og behandles gjennom ordinært
søknadsmottak. Det finnes ingen kladdelagring eller retting etter innsending.
Identiske gjentatte POST-kall gjenbruker registreringen. Innholdet kontrolleres
mot arkivert JSON; endrede opplysninger avvises med `409`.

### Oppgavehendelser til LOS

`UngSakPapirinnsendingEventDto` publiseres som JSON på et eget Kafka-topic,
konfigurert med `kafka.papirinnsending.aiven.topic` (standard
`k9saksbehandling.ung-sak-papirinnsending`). Dette er ikke fagsak- eller
behandlingshendelser. Topic og nødvendige Kafka-tilganger må være opprettet før
bruk; LOS-konsument og LOS-grensesnitt inngår ikke i denne endringen.

Eventen inneholder stabil `eksternId` (registrerings-UUID og Kafka-nøkkel),
`aktørId`, nullable `saksnummer`, `eventTid`, `eventHendelse`
(`OPPRETTET`, `OPPDATERT`, `LUKKET`), `status` (`AAPEN`, `LUKKET`),
`ventestatus`, uendret `opprettet` og stigende `versjon` per oppgave.
`opprettet` er oppgavens opprettelsestidspunkt, ikke originalens mottaksdato.
Aktør-ID inngår i kontrakten for personoppslag og tilgangskontroll, men logges
ikke. Skjemasvar og fødselsnummer sendes ikke på topicet.

En egen `Journalpostvurderer` avgjør om den skannede originalen trenger
punsjing og LOS-oppgave. Originalen stoppes da før ordinært mottak og
Gosys-oppgave. Vurdereren velger `avp.opprettPapirinnsending` via `nesteSteg`.
Denne tasken henter originaljournalposten og oppretter registreringen.
Registrering og bestilling av LOS-publisering bruker direkte metodekall,
ikke interne CDI-events.

Oppgaven er `AAPEN` i `VENTER_PÅ_JOURNALFØRING` og `KLAR_FOR_REGISTRERING`.
Den blir `LUKKET` når den strukturerte søknaden er journalført, samtidig som
papirsøknaden blir `INNSENDT`. Ordinært dokumentmottak endrer ikke disse
statusene. Begge returneres av registrerings-API-et.

Eventøyeblikksbildet lagres som prosesstask i samme transaksjon som endringen.
Publisering prøves på nytt ved feil, med samme nøkkel og innhold. Konsumenten
må tåle duplikater og ignorere allerede behandlede eller eldre versjoner.
Ventestatus sendes foreløpig som `{påVent: false}` uten frist, type eller årsak.
Manuell ventsetting er ikke implementert. Reservasjon og reservasjonens levetid
eies av LOS.

## Kode generert av GitHub Copilot

Dette repoet bruker GitHub Copilot til å generere kode.
