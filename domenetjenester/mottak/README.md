# Dokumentregistrerer

Modulen forsørger Vedtaksløsningens mottak og registrering av dokumenter. Dette omfatter ustrukturerte dokumenter  som må registreres manuelt. 

## Hensikten

* Motta dokumenter (innsendte søknader, inntektsmeldinger, ustrukturerte dokumenter).
* Registrere ustrukturte dokumenter fra mottak som strukturert informasjon i Vedtaksløsningen.

## Brukes av

Modulen brukes av Vedtaksløsningen (saksbehandlers arbeidsflate) 

## Integrasjoner

* Vedtaksløsningen (applikasjonstjenester og behandlingslager)

## Utsatte aktivitetspengesøknader

Nye aktivitetspengesøknader venter når det finnes endringsperioder med årsaker fra
`VilkårsavklaringÅrsaker.alleÅrsaker()` på ikke-avsluttede ytelsesbehandlinger på samme
fagsak, og søknadsperioden ikke overlapper noen av disse periodene. Dette gjelder også
under iverksetting. Overlappende søknader behandles sammen med endringene. Uten relevante
endringsperioder følger søknadene vanlig mottaksflyt.

Et utsatt dokument får status `UTSATT_BEHANDLING` (lagret som `UTSATT`) uten å knyttes
til behandling. Andre dokumenttyper følger vanlig mottaksflyt.

Når en behandling avsluttes, oppretter `UtsattDokumentbehandlingObserver` tasken
`mottak.gjenopptaUtsatteDokumenter`. Den kontrollerer sperren på nytt under fagsakslås og
setter dokumentet til `MOTTATT` når ingen behandling lenger blokkerer. Statusendring og
eventuell opprettelse av `HåndterMottattDokumentTask` skjer i samme transaksjon.
Eksisterende aktive håndteringstasker gjenbrukes. Feilede eller suspenderte tasker må
håndteres gjennom vanlig forvaltning, ikke erstattes automatisk.

`batch.gjenopptaUtsatteDokumenter` kjører daglig klokken 06 og bruker samme gjenopptak for
utsatte dokumenter. Gjenopptaket og batchen velger bare dokumenter med `UTSATT_BEHANDLING`.
`HåndterMottattDokumentTask` henter fortsatt bare `MOTTATT`. Dokumenter med `BEHANDLER`
berøres ikke av gjenopptaket, siden denne statusen også brukes ved asynkron lagring i Abakus.

Før statusen tas i bruk, må alle appinstanser som kan lese dokumentene støtte koden
`UTSATT`. Ved overlapp mellom gamle og nye instanser trengs en release med lesestøtte før
en release som skriver statusen. Rollback til en versjon uten lesestøtte er ikke trygg
så lenge databasen inneholder denne koden.
