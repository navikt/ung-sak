package no.nav.ung.sak.web.app.tjenester.behandling.aksjonspunkt;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.k9.felles.feil.Feil;
import no.nav.k9.felles.feil.FeilFactory;
import no.nav.k9.felles.feil.deklarasjon.DeklarerteFeil;
import no.nav.k9.felles.feil.deklarasjon.FunksjonellFeil;
import no.nav.k9.felles.feil.deklarasjon.TekniskFeil;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingStegDel;
import no.nav.ung.kodeverk.behandling.BehandlingStegType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.AksjonspunktDefinisjon;
import no.nav.ung.kodeverk.behandling.aksjonspunkt.Venteårsak;
import no.nav.ung.kodeverk.historikk.HistorikkAktør;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepositoryProvider;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.kontrakt.AsyncPollingStatus;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.produksjonsstyring.oppgavebehandling.OppgaveTjeneste;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.web.app.tjenester.behandling.SjekkProsessering;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.*;

import static no.nav.k9.felles.feil.LogLevel.*;

@Dependent
public class BehandlingsutredningApplikasjonTjeneste {

    private Period defaultVenteFrist;
    private BehandlingRepository behandlingRepository;
    private OppgaveTjeneste oppgaveTjeneste;
    private EtterlysningRepository etterlysningRepository;
    private BehandlingskontrollTjeneste behandlingskontrollTjeneste;
    private BehandlendeEnhetTjeneste behandlendeEnhetTjeneste;
    private SjekkProsessering sjekkProsessering;

    BehandlingsutredningApplikasjonTjeneste() {
        // for CDI proxy
    }

    @Inject
    public BehandlingsutredningApplikasjonTjeneste(@KonfigVerdi(value = "behandling.default.ventefrist.periode", defaultVerdi = "P4W") Period defaultVenteFrist,
                                                   BehandlingRepositoryProvider behandlingRepositoryProvider,
                                                   OppgaveTjeneste oppgaveTjeneste,
                                                   EtterlysningRepository etterlysningRepository,
                                                   BehandlendeEnhetTjeneste behandlendeEnhetTjeneste,
                                                   SjekkProsessering sjekkProsessering,
                                                   BehandlingskontrollTjeneste behandlingskontrollTjeneste) {
        Objects.requireNonNull(behandlingRepositoryProvider, "behandlingRepositoryProvider");
        this.defaultVenteFrist = defaultVenteFrist;
        this.sjekkProsessering = sjekkProsessering;
        this.behandlingRepository = behandlingRepositoryProvider.getBehandlingRepository();
        this.oppgaveTjeneste = oppgaveTjeneste;
        this.behandlingskontrollTjeneste = behandlingskontrollTjeneste;
        this.behandlendeEnhetTjeneste = behandlendeEnhetTjeneste;
        this.etterlysningRepository = etterlysningRepository;
    }

    /**
     * Hent behandlinger for angitt saksnummer (offisielt GSAK saksnummer)
     */
    public List<Behandling> hentBehandlingerForSaksnummer(Saksnummer saksnummer) {
        List<Behandling> behandlinger = behandlingRepository.hentAbsoluttAlleBehandlingerForSaksnummer(saksnummer);
        return behandlinger;
    }

    public void settBehandlingPaVent(Long behandlingsId, LocalDate frist, Venteårsak venteårsak, String venteårsakVariant) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingsId);
        validerVenteårsakGjelderYtelse(behandling, venteårsak);
        AksjonspunktDefinisjon aksjonspunktDefinisjon = AksjonspunktDefinisjon.AUTO_MANUELT_SATT_PÅ_VENT;

        doSetBehandlingPåVent(behandlingsId, aksjonspunktDefinisjon, frist, venteårsak, venteårsakVariant);
    }

    private void doSetBehandlingPåVent(Long behandlingsId,
                                       AksjonspunktDefinisjon apDef,
                                       LocalDate frist,
                                       Venteårsak venteårsak,
                                       String venteårsakVariant) {

        LocalDateTime fristTid = bestemFristForBehandlingVent(frist);

        Behandling behandling = behandlingRepository.hentBehandling(behandlingsId);
        oppgaveTjeneste.opprettTaskAvsluttOppgave(behandling);
        BehandlingStegType behandlingStegFunnet = behandling.getAksjonspunktMedDefinisjonOptional(apDef)
            .map(Aksjonspunkt::getBehandlingStegFunnet)
            .orElse(null); // Dersom autopunkt ikke allerede er opprettet, så er det ikke tilknyttet steg
        behandlingskontrollTjeneste.settBehandlingPåVent(behandling, apDef, behandlingStegFunnet, fristTid, venteårsak, venteårsakVariant);
    }

    public void endreBehandlingPaVent(Long behandlingsId, LocalDate frist, Venteårsak venteårsak, String venteårsakVariant) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingsId);
        if (!behandling.isBehandlingPåVent()) {
            throw BehandlingsutredningApplikasjonTjenesteFeil.FACTORY.kanIkkeEndreVentefristForBehandlingIkkePaVent(behandlingsId)
                .toException();
        }
        if (venteårsak != null && venteårsak != behandling.getVenteårsak()) {
            validerVenteårsakGjelderYtelse(behandling, venteårsak);
        }
        AksjonspunktDefinisjon aksjonspunktDefinisjon = behandling.getBehandlingPåVentAksjonspunktDefinisjon();
        doSetBehandlingPåVent(behandlingsId, aksjonspunktDefinisjon, frist, venteårsak, venteårsakVariant);
    }

    private void validerVenteårsakGjelderYtelse(Behandling behandling, Venteårsak venteårsak) {
        if (venteårsak != null && !venteårsak.getYtelseTyper().contains(behandling.getFagsakYtelseType())) {
            throw BehandlingsutredningApplikasjonTjenesteFeil.FACTORY.venteårsakGjelderIkkeYtelse(venteårsak, behandling.getFagsakYtelseType())
                .toException();
        }
    }

    /** Endrer frist for behandling basert på endring i frist for gitt etterlysningstype.
     *
     *  Finner siste frist for etterlysning av gitt type, og oppdaterer autopunktets ventefrist til denne datoen.
     *
     * @param behandlingsId BehandlingId
     * @param etterlysningType Etterlysningstype som er endret
     */
    public void endreBehandlingPaVent(Long behandlingsId, EtterlysningType etterlysningType) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingsId);
        if (!behandling.isBehandlingPåVent()) {
            throw BehandlingsutredningApplikasjonTjenesteFeil.FACTORY.kanIkkeEndreVentefristForBehandlingIkkePaVent(behandlingsId)
                .toException();
        }
        AksjonspunktDefinisjon aksjonspunktDefinisjon = etterlysningType.tilAutopunktDefinisjon();

        List<EtterlysningType> typerMedSammeAutopunktDefinisjon = Arrays.stream(EtterlysningType.values()).filter(it -> it.tilAutopunktDefinisjon() == aksjonspunktDefinisjon).toList();


        Optional<LocalDateTime> sisteFristForType = etterlysningRepository.hentEtterlysningerSomVenterPåSvar(behandlingsId).stream()
            .filter(it -> typerMedSammeAutopunktDefinisjon.contains(it.getType()))
            .map(Etterlysning::getFrist)
            .max(Comparator.naturalOrder());

        doSetBehandlingPåVent(behandlingsId, aksjonspunktDefinisjon, sisteFristForType.map(LocalDateTime::toLocalDate).orElse(null), etterlysningType.mapTilVenteårsak(), null);
    }


    private LocalDateTime bestemFristForBehandlingVent(LocalDate frist) {
        return frist != null
            ? LocalDateTime.of(frist, LocalDateTime.now().toLocalTime())
            : LocalDateTime.now().plus(defaultVenteFrist);
    }

    public void byttBehandlendeEnhet(Long behandlingId, OrganisasjonsEnhet enhet, String begrunnelse, HistorikkAktør aktør) {
        Behandling behandling = behandlingRepository.hentBehandling(behandlingId);
        BehandlingDel aktivDel = BehandlingStegDel.utled(behandling.getFagsakYtelseType(), behandling.getAktivtBehandlingSteg())
            .orElse(BehandlingDel.SENTRAL);
        behandlendeEnhetTjeneste.oppdaterBehandlendeEnhet(behandling, aktivDel, enhet, aktør, begrunnelse);
    }

    public void kanEndreBehandling(Long behandlingId, Long versjon) {
        Boolean uendret = behandlingRepository.erVersjonUendret(behandlingId, versjon);
        var beh = behandlingRepository.hentBehandling(behandlingId);
        if (!uendret) {
            throw BehandlingsutredningApplikasjonTjenesteFeil.FACTORY.endringerHarForekommetPåBehandlingen(behandlingId, versjon, beh.getVersjon()).toException();
        }
        validerIngenPågåendeProsess(beh);
    }

    private void validerIngenPågåendeProsess(Behandling behandling) {
        var res = sjekkProsessering.sjekkProsessTaskPågårForBehandling(behandling, null);
        if (res.isPresent()) {
            Fagsak fagsak = behandling.getFagsak();
            throw BehandlingsutredningApplikasjonTjenesteFeil.FACTORY.prosessUnderveisKanIkkeEndreTilKlart(fagsak.getYtelseType(), behandling.getId(), fagsak.getSaksnummer(), res.get()).toException();
        }
    }

    interface BehandlingsutredningApplikasjonTjenesteFeil extends DeklarerteFeil {
        BehandlingsutredningApplikasjonTjenesteFeil FACTORY = FeilFactory.create(BehandlingsutredningApplikasjonTjenesteFeil.class); // NOSONAR

        @FunksjonellFeil(feilkode = "K9-992332", feilmelding = "BehandlingId %s er ikke satt på vent, og ventefrist kan derfor ikke oppdateres", løsningsforslag = "Forsett saksbehandlingen", logLevel = ERROR)
        Feil kanIkkeEndreVentefristForBehandlingIkkePaVent(Long behandlingId);

        @FunksjonellFeil(feilkode = "K9-346900", feilmelding = "Venteårsak %s kan ikke brukes for ytelse %s", løsningsforslag = "Velg en annen venteårsak", logLevel = WARN)
        Feil venteårsakGjelderIkkeYtelse(Venteårsak venteårsak, FagsakYtelseType ytelseType);

        @TekniskFeil(feilkode = "K9-760741", feilmelding = "Behandling [ytelseType=%s, behandlingId=%s, saksnummer=%s] pågår eller feilet, kan ikke gjøre endringer inntil det er klart: %s", logLevel = WARN)
        Feil prosessUnderveisKanIkkeEndreTilKlart(FagsakYtelseType ytelseType, Long behandlingId, Saksnummer saksnummer, AsyncPollingStatus st);

        @FunksjonellFeil(feilkode = "K9-837578", feilmelding = "Behandlingen [%s] har blitt oppdatert med ny informasjon av systemet, eller er endret av en annen saksbehandler. Prøv å laste inn behandlingen på nytt, hvis problemet vedvarer ta kontakt på teams. Fikk versjon [%s], har versjon [%s]", løsningsforslag = "Last inn behandlingen på nytt.", logLevel = INFO, exceptionClass = BehandlingEndretKonfliktException.class)
        Feil endringerHarForekommetPåBehandlingen(Long behandlingId, Long versjonInn, Long versjonEksisterende);
    }
}
