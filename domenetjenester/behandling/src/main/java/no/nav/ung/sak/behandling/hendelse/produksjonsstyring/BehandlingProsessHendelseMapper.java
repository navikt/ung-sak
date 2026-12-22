package no.nav.ung.sak.behandling.hendelse.produksjonsstyring;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.fpsak.tidsserie.StandardCombinators;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingStegDel;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.hendelse.EventHendelse;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;
import no.nav.ung.sak.behandling.BehandlingReferanse;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.BehandlingAnsvarlig;
import no.nav.ung.sak.behandlingslager.behandling.aksjonspunkt.Aksjonspunkt;
import no.nav.ung.sak.behandlingslager.behandling.klage.KlageRepository;
import no.nav.ung.sak.behandlingslager.behandling.klage.KlageUtredningEntitet;
import no.nav.ung.sak.behandlingslager.behandling.merknad.BehandlingMerknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingAnsvarligRepository;
import no.nav.ung.sak.behandlingslager.behandling.startdato.VurdertSøktPeriode;
import no.nav.ung.sak.behandlingslager.behandling.startdato.VurdertSøktPeriode.SøktPeriodeData;
import no.nav.ung.sak.behandlingslager.fagsak.merknad.FagsakMerknadRepository;
import no.nav.ung.sak.kontrakt.aksjonspunkt.AksjonspunktTilstandDto;
import no.nav.ung.sak.kontrakt.behandling.BehandlingProsessHendelse;
import no.nav.ung.sak.søknadsfrist.KravDokument;
import no.nav.ung.sak.søknadsfrist.SøktPeriode;
import no.nav.ung.sak.søknadsfrist.VurderSøknadsfristTjeneste;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Dependent
public class BehandlingProsessHendelseMapper {

    private static final Logger logger = LoggerFactory.getLogger(BehandlingProsessHendelseMapper.class);
    private final Instance<VurderSøknadsfristTjeneste<?>> søknadsfristTjenester;
    private final BehandlingAnsvarligRepository behandlingAnsvarligRepository;
    private final KlageRepository klageRepository;
    private final BehandlingMerknadRepository behandlingMerknadRepository;
    private final FagsakMerknadRepository fagsakMerknadRepository;

    @Inject
    public BehandlingProsessHendelseMapper(@Any Instance<VurderSøknadsfristTjeneste<?>> søknadsfristTjenester,
                                           BehandlingAnsvarligRepository behandlingAnsvarligRepository,
                                           KlageRepository klageRepository,
                                           BehandlingMerknadRepository behandlingMerknadRepository,
                                           FagsakMerknadRepository fagsakMerknadRepository) {
        this.søknadsfristTjenester = søknadsfristTjenester;
        this.behandlingAnsvarligRepository = behandlingAnsvarligRepository;
        this.klageRepository = klageRepository;
        this.behandlingMerknadRepository = behandlingMerknadRepository;
        this.fagsakMerknadRepository = fagsakMerknadRepository;
    }

    public BehandlingProsessHendelse getProduksjonstyringEventDto(LocalDateTime eventTid, EventHendelse eventHendelse, Behandling behandling, LocalDate vedtaksdato) {
        var fagsak = behandling.getFagsak();

        final boolean nyeKrav = sjekkOmDetHarKommetNyeKrav(behandling);


        Optional<BehandlingAnsvarlig> behandlingAnsvarlig = behandlingAnsvarligRepository.hentBehandlingAnsvarlig(behandling.getId(), BehandlingDel.SENTRAL);
        Optional<BehandlingAnsvarlig> behandlingAnsvarligNavKontor = behandlingAnsvarligRepository.hentBehandlingAnsvarlig(behandling.getId(), BehandlingDel.NAV_KONTOR);

        Set<MerknadType> merknadTyper = new HashSet<>(behandlingMerknadRepository.hentMerknadTyper(behandling.getId()));
        merknadTyper.addAll(fagsakMerknadRepository.hentMerknadTyper(fagsak.getId()));


        return BehandlingProsessHendelse.builder()
            .medEksternId(behandling.getUuid())
            .medEventTid(eventTid)
            .medVedtaksdato(vedtaksdato)
            .medFagsystem(Fagsystem.UNG_SAK)
            .medSaksnummer(behandling.getFagsak().getSaksnummer().getVerdi())
            .medAktørId(behandling.getAktørId().getId())
            .getBehandlingstidFrist(behandling.getBehandlingstidFrist())
            .medEventHendelse(eventHendelse)
            .medBehandlingStatus(behandling.getStatus().getKode())
            .medBehandlingSteg(behandling.getAktivtBehandlingSteg() == null ? null : behandling.getAktivtBehandlingSteg().getKode())
            .medBehandlingenErHosNavKontor(uledOmBaehandlingErHosNavKontor(behandling))
            .medYtelseTypeKode(behandling.getFagsakYtelseType().getKode())
            .medBehandlingTypeKode(behandling.getType().getKode())
            .medPåklagdBehandlingTypeKode(finnPåklagdBehandlingTypeKode(behandling))
            .medOpprettetBehandling(behandling.getOpprettetDato())
            .medEldsteDatoMedEndringFraSøker(finnEldsteMottattdato(behandling))
            .medBehandlingResultat(behandling.getBehandlingResultatType())
            .medBehandlendeEnhet(behandlingAnsvarlig.map(BehandlingAnsvarlig::getBehandlendeEnhet).orElse(null))
            .medFagsakPeriode(fagsak.getPeriode().tilPeriode())
            .medAnsvarligSaksbehandlerForTotrinn(behandlingAnsvarlig.map(BehandlingAnsvarlig::getAnsvarligSaksbehandler).orElse(null))
            .medAnsvarligBeslutterForTotrinn(behandlingAnsvarlig.map(BehandlingAnsvarlig::getAnsvarligBeslutter).orElse(null))
            .medNavKontorBehandlendeEnhet(behandlingAnsvarligNavKontor.map(BehandlingAnsvarlig::getBehandlendeEnhet).orElse(null))
            .medNavKontorAnsvarligSaksbehandler(behandlingAnsvarligNavKontor.map(BehandlingAnsvarlig::getAnsvarligSaksbehandler).orElse(null))
            .medNavKontorBeslutter(behandlingAnsvarligNavKontor.map(BehandlingAnsvarlig::getAnsvarligBeslutter).orElse(null))
            .medAksjonspunktTilstander(lagAksjonspunkttilstander(behandling.getAksjonspunkter()))
            .medNyeKrav(nyeKrav)
            .medBehandlingsårsaker(behandling.getBehandlingÅrsaker().stream().map(årsak -> årsak.getBehandlingÅrsakType().getKode()).distinct().toList())
            .medMerknader(merknadTyper.stream().toList())
            .build();
    }

    private String finnPåklagdBehandlingTypeKode(Behandling behandling) {
        if (!BehandlingType.KLAGE.equals(behandling.getType())) {
            return null;
        }
        return klageRepository.finnKlageUtredning(behandling.getId())
            .flatMap(KlageUtredningEntitet::getpåklagdBehandlingType)
            .map(BehandlingType::getKode)
            .orElse(null);
    }

    private Boolean uledOmBaehandlingErHosNavKontor(Behandling behandling) {
        return BehandlingStegDel.utled(behandling.getFagsakYtelseType(), behandling.getAktivtBehandlingSteg())
            .map(BehandlingDel.NAV_KONTOR::equals)
            .orElse(null);
    }

    public LocalDateTime finnEldsteMottattdato(Behandling behandling) {
        final var behandlingRef = BehandlingReferanse.fra(behandling);
        final var søknadsfristTjeneste = finnVurderSøknadsfristTjeneste(behandlingRef);
        if (søknadsfristTjeneste == null) {
            return null;
        }

        final Set<KravDokument> kravdokumenter;
        try {
            kravdokumenter = søknadsfristTjeneste.relevanteKravdokumentForBehandling(behandlingRef);
        } catch (Exception e) {
            logger.info("Innhenting av kravdokumenter feilet, " + e.getMessage());
            return null;
        }
        return kravdokumenter.stream()
            .filter(kd -> {
                final boolean manglerInnsendingstidspunkt = (kd.getInnsendingsTidspunkt() == null);
                if (manglerInnsendingstidspunkt) {
                    logger.info("Mangler innsendingstidspunkt for: " + behandlingRef.getFagsakYtelseType().getKode() + " " + behandlingRef.getSaksnummer().getVerdi());
                }
                return !manglerInnsendingstidspunkt;
            })
            .min(Comparator.comparing(KravDokument::getInnsendingsTidspunkt))
            .map(KravDokument::getInnsendingsTidspunkt)
            .orElse(null);
    }

    public BehandlingProsessHendelse getProduksjonstyringEventDto(EventHendelse eventHendelse, Behandling behandling) {
        return getProduksjonstyringEventDto(LocalDateTime.now(), eventHendelse, behandling, null);
    }


    public List<AksjonspunktTilstandDto> lagAksjonspunkttilstander(Collection<Aksjonspunkt> aksjonspunkter) {
        return aksjonspunkter.stream().map(it ->
            new AksjonspunktTilstandDto(
                it.getAksjonspunktDefinisjon().getKode(),
                it.getStatus(),
                it.getVenteårsak(),
                it.getAnsvarligSaksbehandler(),
                it.getFristTid(),
                it.getOpprettetTidspunkt(),
                it.getEndretTidspunkt()
            )
        ).toList();
    }

    private boolean sjekkOmDetHarKommetNyeKrav(Behandling behandling) {
        final var behandlingRef = BehandlingReferanse.fra(behandling);
        final var søknadsfristTjeneste = finnVurderSøknadsfristTjeneste(behandlingRef);
        if (søknadsfristTjeneste == null) {
            return false;
        }

        final Set<KravDokument> kravdokumenter = søknadsfristTjeneste.relevanteKravdokumentForBehandling(behandlingRef);
        if (kravdokumenter.isEmpty()) {
            return false;
        }

        final LocalDateTimeline<KravDokument> eldsteKravTidslinje = hentKravdokumenterMedEldsteKravFørst(behandlingRef, søknadsfristTjeneste);

        return eldsteKravTidslinje
            .stream()
            .anyMatch(it -> kravdokumenter.stream()
                .anyMatch(at -> at.getJournalpostId().equals(it.getValue().getJournalpostId())));
    }

    private LocalDateTimeline<KravDokument> hentKravdokumenterMedEldsteKravFørst(BehandlingReferanse behandlingRef,
                                                                                 VurderSøknadsfristTjeneste<SøktPeriodeData> søknadsfristTjeneste) {
        final Map<KravDokument, List<SøktPeriode<SøktPeriodeData>>> kravdokumenterMedPeriode = søknadsfristTjeneste.hentPerioderTilVurdering(behandlingRef);
        final var kravdokumenterMedEldsteFørst = kravdokumenterMedPeriode.keySet()
            .stream()
            .sorted(Comparator.comparing(KravDokument::getInnsendingsTidspunkt))
            .collect(Collectors.toCollection(LinkedHashSet::new));

        LocalDateTimeline<KravDokument> eldsteKravTidslinje = LocalDateTimeline.empty();
        for (KravDokument kravdokument : kravdokumenterMedEldsteFørst) {
            final List<SøktPeriode<SøktPeriodeData>> perioder = kravdokumenterMedPeriode.get(kravdokument);
            final var segments = perioder.stream()
                .map(it -> new LocalDateSegment<>(it.getPeriode().getFomDato(), it.getPeriode().getTomDato(), kravdokument))
                .collect(Collectors.toList());
            final var tidslinje = new LocalDateTimeline<>(segments, StandardCombinators::coalesceLeftHandSide);
            eldsteKravTidslinje = eldsteKravTidslinje.union(tidslinje, StandardCombinators::coalesceLeftHandSide);
        }
        return eldsteKravTidslinje;
    }

    private VurderSøknadsfristTjeneste<VurdertSøktPeriode.SøktPeriodeData> finnVurderSøknadsfristTjeneste(BehandlingReferanse ref) {
        final FagsakYtelseType ytelseType = ref.getFagsakYtelseType();

        @SuppressWarnings("unchecked") final var tjeneste = (VurderSøknadsfristTjeneste<VurdertSøktPeriode.SøktPeriodeData>) FagsakYtelseTypeRef.Lookup.find(søknadsfristTjenester, ytelseType).orElse(null);
        return tjeneste;
    }
}
