---
name: vilkaar-med-grunnlag-og-varsling
description: "Nytt eller endret vilkår i aktivitetspenger, steg for steg: enkel variant (aksjonspunkt + vilkår) eller avklaringsvariant med faktaavklaring, varsel til bruker (etterlysning), uttalelse og vurdering ved ny periode eller opphør i den felles vilkårsavklaringsmodellen (VilkårsavklaringGrunnlag). USE FOR: nytt vilkår i AVP, legge varsling eller opphør til et vilkår, endre faktasteg, vurderingssteg, avklaringer, VarselInnhold, OppgaveOppretter eller oppdaterere, feilsøke hvorfor et vilkår venter, avslås automatisk eller får aksjonspunkt. DO NOT USE FOR: aksjonspunkt uten vilkår, inntektskontroll (bruk inntektskontroll), brev og formidling, frontend i k9-sak-web."
---

# Vilkår i aktivitetspenger

Skillen dekker et nytt vilkår fra enkelt aksjonspunkt til fullt vilkår med faktaavklaring, varsel og opphør.

**Referanseimplementasjoner:**

- **Enkel variant:** forutgående medlemskap. `ForutgåendeMedlemskapsvilkårSteg`, `BekreftErMedlemVurderingDto`, `BekreftErMedlemVurderingOppdaterer`.
- **Avklaringsvariant:** aktivitet. Bosted, bistand og andre livsoppholdsytelser følger samme mønster, men aktivitet er nyest og bruker bare den felles modellen.
  - Steg: `ytelse-aktivitetspenger/.../navkontor/steg/aktivitetsvilkår/` (`VurderFaktaOmAktivitetsvilkårSteg`, `VurderAktivitetsvilkårSteg`, `AktivitetAvklaring`, `AktivitetVarselInnhold`, `AktivitetAvklaringDataMapper`)
  - Oppdaterere: `web/.../behandling/aktivitetspenger/` (`VurderFaktaOmAktivitetOppdaterer`, `VurderAktivitetOppdaterer`, `VurderingAvAktivitetsvilkårEtterAvklaringOppdaterer`)
  - Kontrakt: `kontrakt/.../aktivitetspenger/vilkår/aktivitet/`
  - Etterlysning: `domenetjenester/etterlysning/.../aktivitet/AktivitetOppgaveOppretter`

---

## Velg variant

```
Skal saksbehandler kunne registrere en avklaring, varsle bruker og opphøre vilkåret i revurdering?
│
├── NEI  →  Enkel variant
│           Aksjonspunkt + steg + DTO + oppdaterer + vilkår
│           Steg: 0, 1, 2, 6, 7, 8, 9, 12
│
└── JA   →  Avklaringsvariant
            Faktasteg + vurderingssteg + avklaring + varsel + etterlysning + resultatlagring
            Steg: 0–13
```

**(alltid)** gjelder begge varianter. **(avklaring)** gjelder bare avklaringsvarianten. **(betinget)** har betingelsen skrevet ved steget.

---

## Steg 0: samle inn detaljer (alltid)

Still spørsmålene under med `ask_user`. Ikke anta verdier. Bruk svarene som konkrete navn i resten av stegene.

### Overordnet

1. **Variant:** enkel eller avklaring?

### Aksjonspunkt og steg (alltid)

2. **Aksjonspunktnavn**, f.eks. «Avklar om bruker oppfyller vilkåret».
3. **Aksjonspunktkode:** neste ledige i `AksjonspunktKodeDefinisjon` (5xxx manuell, 7xxx autopunkt).
4. **Aksjonspunkttype:** Nav-kontor (`NAV_KONTOR_MANUELL`) eller sentral (`MANUELL`)? Se «Viktige mønstre».
5. **Steg:** nytt steg eller eksisterende? Sjekk `BehandlingStegType` og `ProsessModell`.
6. **Totrinn:** `TOTRINN` eller `ENTRINN`?
7. **Skjermlenke**, eller `UTEN_SKJERMLENKE`.
8. **Automatisk vurdering:** alltid aksjonspunkt, automatisk med fallback til aksjonspunkt, eller alltid automatisk?
9. **DTO-felter** utover begrunnelse.

### Vilkår (alltid)

10. **Vilkårnavn** og **vilkårkode** (`AKT_VK_N`, neste ledige i `VilkårType`).
11. **Lovreferanse**, f.eks. `AktivitetspengerForskrift.paragraf("8")`.
12. **Avslagsårsaker** med navn og kode.
13. **IKKE_RELEVANT-håndtering:** skal perioder som er avslått av andre vilkår settes til `IKKE_RELEVANT`?

### Avklaring og varsel (avklaring)

14. **Årsaker til ikke oppfylt** (`<X>IkkeOppfyltÅrsak`): hvilken avslagsårsak gir hver, og hvilke krever fritekst?
15. **Koder** for fakta-AP, ny periode-AP, opphør-AP og autopunkt (vent på uttalelse).
16. **Innhold i varselet** til bruker. Bare felt som skal gi nytt varsel når de endres.

---

## Steg 1: kodeverk (alltid)

Alle endringer i `kodeverk/`.

### 1a. BehandlingStegType (betinget: nytt steg)

```java
VURDER_MITT_VILKÅR("VURDER_MITT_VILKÅR", "Vurder <vilkår>", BehandlingStatus.UTREDES),
```

Avklaringsvarianten trenger to: `VURDER_FAKTA_OM_<X>` og `VURDER_<X>VILKÅR`.

### 1b. AksjonspunktKodeDefinisjon

```java
public static final String MITT_AKSJONSPUNKT_KODE = "5XXX";
```

Avklaringsvarianten trenger fire koder: fakta, ny periode, opphør og autopunkt.

### 1c. SkjermlenkeType (betinget: skjermlenke oppgitt)

```java
MITT_VILKÅR("MITT_VILKÅR", "Min skjermlenke"),
```

### 1d. AksjonspunktDefinisjon

Kopier formen fra eksisterende linjer. Manuelt aksjonspunkt (sentral):

```java
AVKLAR_GYLDIG_MEDLEMSKAP(
    AksjonspunktKodeDefinisjon.AVKLAR_GYLDIG_MEDLEMSKAP_KODE, AksjonspunktType.MANUELL, "Avklar om bruker har gyldig medlemskap.",
    BehandlingStatus.UTREDES, BehandlingStegType.VURDER_FORUTGÅENDE_MEDLEMSKAPSVILKÅR, VilkårType.FORUTGÅENDE_MEDLEMSKAPSVILKÅRET,
    SkjermlenkeType.FORUTGÅENDE_MEDLEMSKAP, TOTRINN, AVVENTER_SAKSBEHANDLER),
```

Nav-kontor: samme form med `AksjonspunktType.NAV_KONTOR_MANUELL`, f.eks. `VURDER_AKTIVITETSVILKÅR_OPPHØR`.

Autopunkt (avklaring):

```java
AUTO_SATT_PÅ_VENT_ETTERLYST_AKTIVITETUTTALELSE(AksjonspunktKodeDefinisjon.AUTO_SATT_PÅ_VENT_ETTERLYST_AKTIVITET_UTTALELSE_KODE, AksjonspunktType.AUTOPUNKT,
    "Satt på vent i påvente av brukers svar på aktivitetsavklaring", BehandlingStatus.UTREDES, BehandlingStegType.VURDER_AKTIVITETSVILKÅR, UTEN_VILKÅR,
    UTEN_SKJERMLENKE, ENTRINN, TILBAKE, "P2W", AVVENTER_SØKER),
```

### 1e. Avklaring og etterlysning (avklaring)

- [ ] `<X>IkkeOppfyltÅrsak` som implementerer `IkkeOppfyltDetaljertÅrsak` (`avslagsårsak()`, `kreverFritekst()`), og en ny gren i `IkkeOppfyltDetaljertÅrsak.fraKode`
- [ ] `BehandlingÅrsakType.ENDRET_<X>` og mapping i `VilkårsavklaringÅrsaker`
- [ ] `Venteårsak.VENTER_PÅ_ETTERLYST_<X>UTTALELSE`
- [ ] `EtterlysningType.UTTALELSE_<X>`, med grener i `tilAutopunktDefinisjon()` og `mapTilVenteårsak()`
- [ ] `EndringType.AVKLAR_<X>`

`EtterlysningType` brukes i switcher i flere moduler. Søk etter `UTTALELSE_AKTIVITET` for å finne alle.

---

## Steg 2: VilkårType, Avslagsårsak og vilkårsregistrering (alltid)

### 2a. Avslagsårsak

```java
MIN_AVSLAGSÅRSAK("KODE", "Beskrivelse",
    Map.of(FagsakYtelseType.AKTIVITETSPENGER, AktivitetspengerForskrift.paragraf("X"))),
```

### 2b. VilkårType

```java
MITT_VILKÅR(
    "AKT_VK_N",
    "Vilkårnavn",
    Map.of(FagsakYtelseType.AKTIVITETSPENGER, AktivitetspengerForskrift.paragraf("X")),
    Avslagsårsak.MIN_GENERELLE_AVSLAGSÅRSAK
),
```

### 2c. Vilkårsregistrering

Legg vilkåret til i `YTELSE_VILKÅR` i `domenetjenester/perioder/.../vilkår/AktivitetspengerInngangsvilkårUtleder.java`.

---

## Steg 3: lagring (avklaring)

To modeller, begge versjonert per behandling:

- **Avklaringer** er felles for alle vilkår og nøklet på `VilkårType`: `VilkårsavklaringGrunnlag` med `VilkårPeriodeAvklaringForeslått` og `VilkårPeriodeAvklaringFerdigstilt` (`behandlingslager/.../vilkårsavklaring/`). Et nytt vilkår trenger ingen nye tabeller for avklaringer.
- **Vurderingsresultat** er per vilkår: `<X>ResultatPeriode` og `<X>ResultatHolder` i `behandlingslager/.../inngangsvilkår/`, koblet til `AktivitetspengerInngangsvilkårResultatGrunnlag` (tabell `gr_akt_inngangsvilkaar_res`).

For et nytt vilkår:

- [ ] `<X>ResultatPeriode` og `<X>ResultatHolder`, og felt i `AktivitetspengerInngangsvilkårResultatGrunnlag`
- [ ] Registrer entitetene i `META-INF/pu-default.inngangsvilkaarvurdering.orm.xml`
- [ ] `lagre<X>Vurderinger` og `fjernPerioderFor<X>` i `InngangsvilkårVurderingRepository`
- [ ] `InngangsvilkårVurderingTjeneste`: `sett<X>Resultat` og grenene i switchene på `VilkårType`
- [ ] `<X>Avklaring` (record, `ForeslåttVilkårsavklaring`), `<X>VarselInnhold` (record, `VilkårsvarselInnhold`) og `<X>AvklaringDataMapper`

Bruk tjenestene, ikke repositoryene, fra oppdatererne:

- `VilkårsavklaringTjeneste` (`domenetjenester/inngangsvilkar/.../avklaring/`): `validerAvklartePerioderOverlapperEksisterendeVilkårsperioder`, `hentForeslåtteAvklaringerSomInnhold`, `lagreForeslåtteAvklaringer`
- `InngangsvilkårVurderingTjeneste`: `nullstillOverlappendeVurderingOgGjenopprettTidligereVedBehov`, `sett<X>Resultat`
- `VurderingAvVilkårEtterAvklaringTjeneste` (web): utleder vurderinger for opphør-aksjonspunktet

`GrunnlagKopiererAktivitetspenger` kopierer allerede `VilkårsavklaringGrunnlag` og `InngangsvilkårVurderingRepository` ved revurdering. Nye tabeller under `AktivitetspengerInngangsvilkårResultatGrunnlag` følger med uten ekstra kode.

---

## Steg 4: Flyway-migrering (avklaring)

Tabeller for `<X>ResultatHolder` og `<X>ResultatPeriode`, og en kolonne i `gr_akt_inngangsvilkaar_res`. Kopier `V1.0_094__aktivitet_vurdering_grunnlag.sql`. Neste versjonsnummer: siste fil i `migreringer/src/main/resources/db/postgres/defaultDS/1.0/`. Se `database.instructions.md`.

---

## Steg 5: andre repoer (avklaring)

- [ ] k9-format: `Bekreftelse.Type.AVP_<X>_AVKLARING`
- [ ] ung-brukerdialog-api: oppgavetype og `Bekreft<X>OppgavetypeDataDto` (og opphørsvarianten). Oppdater `ung-brukerdialog-api.version` i `pom.xml`.
- [ ] k9-sak-web: faktapanel, vurderingspanel og den nye behandlingsårsaken i menyen for ny revurdering
- [ ] k9-verdikjede: systemtest som går gjennom Nav-kontor-flyten med det nye vilkåret

---

## Steg 6: kontrakt-DTO

Plassering: `kontrakt/.../aktivitetspenger/vilkår/`.

### Enkel variant (alltid)

DTO-en utvider `BekreftetAksjonspunktDto`, har `@JsonTypeName(<KODE>)` og validerer med `@AssertTrue` ved behov:

```java
@JsonTypeName(AksjonspunktKodeDefinisjon.MITT_AKSJONSPUNKT_KODE)
public class MittAksjonspunktDto extends BekreftetAksjonspunktDto {
    @NotNull
    private Boolean erVilkarOk;
    private Avslagsårsak avslagsårsak;

    @AssertTrue(message = "Avslagsårsak må oppgis ved avslag")
    public boolean isAvslagsårsakGyldig() {
        return Boolean.TRUE.equals(erVilkarOk) || avslagsårsak != null;
    }
}
```

Referanse: `BekreftErMedlemVurderingDto`.

### Avklaringsvariant (avklaring)

I `kontrakt/.../aktivitetspenger/vilkår/<x>/`:

- `VurderFaktaOm<X>Dto` og `<X>FaktaavklaringPeriodeDto` (fakta-AP)
- `<X>AvklaringIkkeOppfyltDto`
- DTO for ny periode-AP
- `VurderingAv<X>EtterAvklaringDto` (opphør-AP)

Fritekst kreves når årsaken krever det og varsel sendes. `begrunnelseIkkeVarsel` kreves hvis, og bare hvis, varsel ikke sendes. Begge valideres med `@AssertTrue`.

---

## Steg 7: behandlingssteg

### Enkel variant (alltid)

Utvid `VilkårVurderingSteg`. Basisklassen finner periodene til vurdering og setter `IKKE_RELEVANT` på perioder der et vilkår i `getVilkårAvhengigheter` er avslått. Du implementerer `utførResten`:

```java
@ApplicationScoped
@BehandlingStegRef(value = VURDER_MITT_VILKÅR)
@BehandlingTypeRef
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
public class MittVilkårSteg extends VilkårVurderingSteg {

    @Override
    public VilkårType getAktuellVilkårType() {
        return VilkårType.MITT_VILKÅR;
    }

    @Override
    public Set<VilkårType> getVilkårAvhengigheter(FagsakYtelseType ytelseType, BehandlingType behandlingType) {
        EnumSet<VilkårType> avhengigheter = EnumSet.noneOf(VilkårType.class);
        avhengigheter.addAll(manuelleVilkårRekkefølgeTjeneste.finnManuelleVilkårSomErFør(getAktuellVilkårType(), ytelseType, behandlingType));
        return avhengigheter;
    }

    @Override
    public BehandleStegResultat utførResten(BehandlingskontrollKontekst kontekst) {
        var perioderTilVurdering = finnPerioderSomSkalVurderes(kontekst);
        // Vurder automatisk der det er mulig, ellers aksjonspunkt
        return BehandleStegResultat.utførtMedAksjonspunkter(List.of(AksjonspunktDefinisjon.MITT_AKSJONSPUNKT));
    }
}
```

Uten avhengigheter til andre vilkår kan steget implementere `BehandlingSteg` direkte, som `VurderAldersvilkåretSteg`.

Referanse: `ForutgåendeMedlemskapsvilkårSteg` (avhengigheter, automatisk vurdering med fallback til aksjonspunkt).

### Avklaringsvarianten (avklaring)

To steg:

- **Faktasteg** (`VURDER_FAKTA_OM_<X>`, bare i revurdering) utvider `VurderFaktaOmVilkårSteg`. Det trenger bare annotasjoner og konstruktør. Steget gir fakta-AP når prosesstriggerne inneholder `ENDRET_<X>`.
- **Vurderingssteg** (`VURDER_<X>VILKÅR`) utvider `VilkårVurderingSteg`. Kopier `VurderAktivitetsvilkårSteg`, og fjern unntaket der aktivitet innvilges automatisk i førstegangsbehandling.

#### Slik flyter det

**Førstegangsbehandling:** bare vurderingssteget kjører. Uten avklaringer får alle perioder `VURDERES_MANUELT_NY_PERIODE` og ny periode-AP (f.eks. 5143).

**Revurdering og opphør:** opphør er ikke egen behandlingstype. Saksbehandler oppretter en revurdering med `ENDRET_<X>`. Faktasteget gir fakta-AP, og saksbehandler registrerer en avklaring: periode, årsak, om bruker skal varsles, og fritekst. Vurderingssteget slår sammen perioder til vurdering, foreslåtte avklaringer, gjeldende etterlysninger og nye søknadsperioder. `VilkårsavklaringUtfallUtleder` gir utfall per periode:

| Utfall | Når | Steget gjør |
|---|---|---|
| `VENTER_PÅ_UTTALELSE_FRA_BRUKER` | Varsel sendt, ikke svart, frist ikke ute | Autopunkt med frist lik seneste etterlysningsfrist, ellers 14 dager |
| `AVSLÅS_AUTOMATISK` | Varsel sendt, fristen er ute eller bruker svarte uten uttalelse, årsaken har avslagsårsak og krever ikke fritekst | Lagrer avslag i `InngangsvilkårVurderingRepository` |
| `VURDERES_MANUELT_ETTER_AVKLARING` | Avklaring som verken venter eller kan avslås automatisk, f.eks. uten varsel eller med uttalelse | Opphør-AP (f.eks. 5150) |
| `VURDERES_MANUELT_NY_PERIODE` | Ny søknadsperiode. Kan komme i tillegg til et av utfallene over. | Ny periode-AP (f.eks. 5143) |

Steget kaster `UnsupportedOperationException` hvis både etter avklaring og ny periode gjelder i samme behandling. Uten aksjonspunkt setter det vilkårsresultatet fra lagrede vurderinger og skriver historikk. Sporing lagres med `Vilkårsutfallsporing`.

#### Kode og nummer per vilkår

| Vilkår | Årsak | Fakta-AP | Ny periode | Opphør | Vent | EtterlysningType |
|---|---|---|---|---|---|---|
| Bosted | `ENDRET_BOSTED` | 5130 | 5140 | 5145 | 7041 | `UTTALELSE_BOSTED` |
| Bistand | `ENDRET_BISTANDSBEHOV` | 5144 | 5141 | 5146 | 7042 | `UTTALELSE_BISTAND` |
| Andre livsoppholdsytelser | `ENDRET_LIVSOPPHOLDSYTELSE` | 5148 | 5142 | 5147 | 7043 | `UTTALELSE_ANDRE_LIVSOPPHOLDSYTELSER` |
| Aktivitet | `ENDRET_AKTIVITET` | 5149 | 5143 | 5150 | 7044 | `UTTALELSE_AKTIVITET` |

Fakta-AP har entrinn. Vurderings-AP har totrinn. Alle er `NAV_KONTOR_MANUELL`.

---

## Steg 8: prosessmodell (betinget: nytt steg)

Fil: `ytelse-aktivitetspenger/.../prosess/ProsessModell.java`. Den har én modell for førstegangsbehandling og én for revurdering.

- **Nav-kontor-steg** står før `NAV_KONTOR_FORESLÅ_VILKÅR`.
- **Sentrale steg** står etter `NAV_KONTOR_BESLUTTER_VILKÅR`.
- **Avklaringsvarianten:** vurderingssteget i begge modellene. Faktasteget bare i revurdering, rett før vurderingssteget.

---

## Steg 9: oppdaterere

Plassering: `web/.../behandling/aktivitetspenger/`. Alle oppdaterere returnerer `OppdateringResultat.nyttResultat()`. Behandlingskontroll kjører stegene etter aksjonspunktet på nytt.

### Enkel variant (alltid)

```java
@ApplicationScoped
@DtoTilServiceAdapter(dto = MittAksjonspunktDto.class, adapter = AksjonspunktOppdaterer.class)
public class MittAksjonspunktOppdaterer implements AksjonspunktOppdaterer<MittAksjonspunktDto> {

    @Override
    public OppdateringResultat oppdater(MittAksjonspunktDto dto, AksjonspunktOppdaterParameter param) {
        var resultatBuilder = param.getVilkårResultatBuilder();
        var vilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.MITT_VILKÅR);
        // Sett utfall, avslagsårsak og begrunnelse per periode
        resultatBuilder.leggTil(vilkårBuilder);
        return OppdateringResultat.nyttResultat();
    }
}
```

**IKKE_RELEVANT (betinget):** filtrer bort perioder med `Utfall.IKKE_RELEVANT` før du setter utfall, og valider at DTO-en dekker nøyaktig de relevante periodene. Se `finnOgValiderPeriodeVurdert` i `BekreftErMedlemVurderingOppdaterer`.

### Avklaringsvarianten (avklaring)

Tre oppdaterere:

- **Fakta** (`VurderFaktaOm<X>Oppdaterer`): validerer og lagrer avklaringen med `VilkårsavklaringTjeneste`, og nullstiller overlappende vurderinger med `nullstillOverlappendeVurderingOgGjenopprettTidligereVedBehov`.
- **Ny periode** (`Vurder<X>Oppdaterer`): lagrer vurderingen og kaller `sett<X>Resultat`.
- **Etter avklaring** (`VurderingAv<X>EtterAvklaringOppdaterer`): bruker `VurderingAvVilkårEtterAvklaringTjeneste`, lagrer og kaller `sett<X>Resultat`.

Legg også til:

- [ ] `EndringType.AVKLAR_<X>` i `VilkårsavklaringRestTjeneste`
- [ ] Endepunkt i `InngangsvilkårVurderingRestTjeneste`
- [ ] Regenerer `openapi-ts-client/ung-sak.openapi.json`
- [ ] Brev: `AvslåttVilkårBrevinnholdHjelper`, `FørstegangsAvslagInnholdBygger` og `EndringAvslagInnholdBygger`

---

## Steg 10: etterlysning og mottak (avklaring)

`VilkårsavklaringEtterlysningTjeneste.oppdaterEtterlysninger` sammenligner tidligere og nye avklaringer. For nye varsler kjører `OpprettEtterlysningTask`, deretter `OpprettOppgaveTjeneste` og `<X>OppgaveOppretter`, som sender oppgaven til ung-brukerdialog-api. Svaret kommer inn gjennom `GenerellOppgaveBekreftelseHåndterer` og gir triggeren `UTTALELSE_FRA_BRUKER`. `SettEtterlysningTilUtløptDersomVenterTask` setter etterlysningen til utløpt når fristen går ut. Ved vedtak flytter `VilkårsavklaringFerdigstillerTask` foreslåtte avklaringer til ferdigstilte.

- [ ] `<X>OppgaveOppretter` i `domenetjenester/etterlysning/`, og gren i `OpprettOppgaveTjeneste`
- [ ] `EtterlysningOgUttalelseTjeneste`: `EtterlysningType` til `EndringType`
- [ ] `GenerellOppgaveBekreftelseHåndterer`: `@OppgaveTypeRef(Bekreftelse.Type.AVP_<X>_AVKLARING)` og mapping til `EndringType`
- [ ] `HistorikkinnslagTjeneste`: tekst for `AVKLAR_<X>`

---

## Steg 11: finn resten (avklaring)

Søk etter `AKTIVITETSVILKÅR`, `UTTALELSE_AKTIVITET`, `AVKLAR_AKTIVITET` og `ENDRET_AKTIVITET`. Hvert treff utenfor `aktivitetsvilkår/`-pakken er et sted du må legge til det nye vilkåret.

---

## Steg 12: tester (alltid)

Plassering: samme pakke som klassen under test.

### Oppsett

```java
@ExtendWith(JpaExtension.class)
@ExtendWith(CdiAwareExtension.class)
class MittVilkårStegTest {

    @Inject
    private EntityManager entityManager;

    @Inject
    private @Any Instance<VilkårsPerioderTilVurderingTjeneste> perioderTilVurderingTjenester;

    @BeforeEach
    void setUp() {
        var repoProvider = new BehandlingRepositoryProvider(entityManager);
        // Lag repositoryene og steget med new
    }
}
```

### AktivitetspengerTestScenarioBuilder

Bygg testscenarioer med `ytelse-aktivitetspenger/src/test/.../testdata/AktivitetspengerTestScenarioBuilder.java`:

```java
var behandling = AktivitetspengerTestScenarioBuilder.builderMedSøknad()
    .leggTilVilkår(VilkårType.MITT_VILKÅR, Utfall.IKKE_VURDERT, VILKÅR_PERIODE)
    .medVirkningstidspunkt(FOM)
    .lagre(entityManager);
```

Mangler builderen noe du trenger, utvid den i stedet for å bygge testdata for hånd.

### Testcaser (alltid)

- Steget gir riktig aksjonspunkt
- Steget løser seg selv når det kan
- Riktig avslagsårsak ved avslag
- IKKE_RELEVANT (betinget): perioder avslått av andre vilkår blir `IKKE_RELEVANT`, delvis avslåtte perioder vurderes fortsatt

Referanse: `ForutgåendeMedlemskapsvilkårStegTest`.

### Avklaringsvarianten (avklaring)

Kopier testene for aktivitet:

- `ytelse-aktivitetspenger/src/test/.../steg/aktivitetsvilkår/VurderAktivitetsvilkårStegTest`
- `web/src/test/.../aktivitetspenger/VurderFaktaOmAktivitetOppdatererTest` og `VurderingAvAktivitetsvilkårEtterAvklaringOppdatererTest`
- `domenetjenester/etterlysning/src/test/.../aktivitet/AktivitetOppgaveOppretterTest`

Kjør med `mvn test -pl <modul> -am`.

---

## Steg 13: systemtest (avklaring)

Utvid systemtestene i k9-verdikjede slik at de går gjennom fakta-AP, varsel, uttalelse og opphør for det nye vilkåret. Se steg 5.

---

## Viktige mønstre

### Nav-kontor eller sentral aksjonspunkttype

| Type | AksjonspunktType | Plassering i prosessmodellen |
|---|---|---|
| Nav-kontor | `NAV_KONTOR_MANUELL` | Før `NAV_KONTOR_FORESLÅ_VILKÅR` |
| Sentral (Nay) | `MANUELL` | Etter `NAV_KONTOR_BESLUTTER_VILKÅR` |

### VilkårResultatBuilder

```java
var resultatBuilder = Vilkårene.builderFraEksisterende(vilkårene);
var vilkårBuilder = resultatBuilder.hentBuilderFor(VilkårType.MITT_VILKÅR);
vilkårBuilder.leggTil(vilkårBuilder.hentBuilderFor(periode)
    .medUtfall(Utfall.OPPFYLT)
    .medRegelInput("..."));
resultatBuilder.leggTil(vilkårBuilder);
vilkårResultatRepository.lagre(behandlingId, resultatBuilder.build());
```

I oppdaterere henter du builderen med `param.getVilkårResultatBuilder()` og lagrer ikke selv.

### CDI

Steg og oppdaterere oppdages med CDI-annotasjonene. Prosessmodellen er det eneste stedet du registrerer et steg.

### Regler for avklaringsvarianten

- **`<X>VarselInnhold` styrer om bruker varsles på nytt.** `oppdaterEtterlysninger` sammenligner innhold med `equals`. Ta bare med felt som endrer varselet. Felt som begrunnelse eller vurdertAv gir nytt varsel hver gang saksbehandler lagrer.
- **Åpen tom betyr opphør.** `<X>AvklaringDataMapper` gir `Avklaringtype.OPPHØR` og setter tom til siste dato i vilkårsperiodene. Lukket tom gir `AVSLAG`. `<X>OppgaveOppretter` velger oppgavetype ut fra dette.
- **Én avklaring om gangen.** Fakta-oppdatereren kaster hvis DTO-en har mer enn én avklaring.
- **Fakta-oppdatereren må nullstille vurderinger.** `nullstillOverlappendeVurderingOgGjenopprettTidligereVedBehov` fjerner vurderinger som overlapper ny avklaring, og gjenoppretter vurderinger fra forrige behandling når en avklaring fjernes.
- **Automatisk avslag krever at årsaken har en avslagsårsak og ikke krever fritekst.** Ellers går perioden til manuell vurdering.
- **Grunnlagsreferansen kobler avklaring og etterlysning.** Vurderingssteget kaster hvis de har ulik referanse.

---

## Gotchas

| Problem | Løsning |
|---|---|
| `DatoIntervallEntitet` ikke funnet | Bruk `no.nav.ung.sak.domene.typer.tid` |
| Switch dekker ikke alle verdier | Søk etter en eksisterende verdi (f.eks. `UTTALELSE_AKTIVITET`) og legg til grenen overalt |
| `UnknownEntityException: Could not resolve root entity` i tester | Entiteten mangler i `pu-default.inngangsvilkaarvurdering.orm.xml` |
| `method does not override` i tester | Kjør med `-am`: `mvn test -pl <modul> -am` |
| `getAksjonspunktDefinisjon()` finnes ikke | `getAksjonspunktListe()` returnerer `List<AksjonspunktDefinisjon>` |
| Bruker får nytt varsel hver gang saksbehandler lagrer | `<X>VarselInnhold` har felt som ikke hører til varselet |
| Ingen etterlysning i stedet for brukerdialog-oppgave | Gren mangler i `OpprettOppgaveTjeneste` eller `<X>OppgaveOppretter` mangler `@OppgaveTypeRef` |

---

## Utenfor scope

- Inntektskontroll: bruk skillen `inntektskontroll`
- Brevmaler og formidling
- Frontend i k9-sak-web
- Ungdomsprogramytelsen, som har et annet vilkårsmønster
