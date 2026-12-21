package no.nav.ung.sak.web.app.tjenester.behandling;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.k9.felles.konfigurasjon.konfig.KonfigVerdi;
import no.nav.k9.sikkerhet.context.SubjectHandler;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingStatus;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.geografisk.Språkkode;
import no.nav.ung.sak.behandling.BehandlingReferanse;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.BehandlingAnsvarlig;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingAnsvarligRepository;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.behandling.søknad.SøknadEntitet;
import no.nav.ung.sak.behandlingslager.behandling.søknad.SøknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtak;
import no.nav.ung.sak.behandlingslager.behandling.vedtak.BehandlingVedtakRepository;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårResultatRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.perioder.UngdomsprogramPeriodeRepository;
import no.nav.ung.sak.domene.registerinnhenting.InformasjonselementerUtleder;
import no.nav.ung.sak.etterlysning.VilkårsavklaringPåVentTjeneste;
import no.nav.ung.sak.kontrakt.AsyncPollingStatus;
import no.nav.ung.sak.kontrakt.ResourceLink;
import no.nav.ung.sak.kontrakt.behandling.*;
import no.nav.ung.sak.kontrakt.vilkår.VilkårResultatDto;
import no.nav.ung.sak.produksjonsstyring.totrinn.TotrinnTjeneste;
import no.nav.ung.sak.web.app.aktivitetspenger.AktivitetspengerRestTjeneste;
import no.nav.ung.sak.web.app.proxy.oppdrag.OppdragProxyRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.aksjonspunkt.AksjonspunktRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.aktivitetspenger.BostedRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.arbeidsforhold.ArbeidsgiverRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.beregningsresultat.BeregningsresultatRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.historikk.HistorikkRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.kontroll.KontrollerInntektRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.personopplysning.PersonRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.søknad.SøknadRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.søknadsfrist.SøknadsfristRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.tilbakekreving.TilbakekrevingRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.vedtak.TotrinnskontrollRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.behandling.vilkår.VilkårRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.etterlysning.EtterlysningRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.fagsak.FagsakRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.klage.KlageRestTjeneste;
import no.nav.ung.sak.web.app.tjenester.kravperioder.PerioderTilBehandlingMedKildeRestTjeneste;
import no.nav.ung.sak.web.app.ungdomsytelse.UngdomsytelseRestTjeneste;
import no.nav.ung.sak.økonomi.tilbakekreving.modell.TilbakekrevingRepository;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static no.nav.ung.sak.web.app.tjenester.behandling.BehandlingDtoUtil.*;

/**
 * Bygger et sammensatt resultat av BehandlingDto ved å samle data fra ulike tjenester, for å kunne levere dette ut på en REST tjeneste.
 */
@Dependent
public class BehandlingDtoTjeneste {

    private final BehandlingRepository behandlingRepository;
    private final BehandlingAnsvarligRepository behandlingAnsvarligRepository;
    private final BehandlingVedtakRepository behandlingVedtakRepository;
    private final SøknadRepository søknadRepository;
    private final TilbakekrevingRepository tilbakekrevingRepository;
    private final VilkårResultatRepository vilkårResultatRepository;
    private final TotrinnTjeneste totrinnTjeneste;
    private final UngdomsprogramPeriodeRepository ungdomsprogramPeriodeRepository;
    private final VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste;
    private final BehandlingsoppretterTjeneste behandlingsoppretterTjeneste;
    private final boolean revurderingAktivitetspengerEnabled;

    private final Instance<InformasjonselementerUtleder> informasjonselementer;

    @Inject
    public BehandlingDtoTjeneste(BehandlingRepository behandlingRepository,
                                 BehandlingAnsvarligRepository behandlingAnsvarligRepository,
                                 BehandlingVedtakRepository behandlingVedtakRepository,
                                 SøknadRepository søknadRepository,
                                 TilbakekrevingRepository tilbakekrevingRepository,
                                 VilkårResultatRepository vilkårResultatRepository,
                                 TotrinnTjeneste totrinnTjeneste,
                                 UngdomsprogramPeriodeRepository ungdomsprogramPeriodeRepository,
                                 VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste,
                                 BehandlingsoppretterTjeneste behandlingsoppretterTjeneste,
                                 @KonfigVerdi(value = "REVURDERING_AVP_ENABLED", defaultVerdi = "false") boolean revurderingAktivitetspengerEnabled,
                                 @Any Instance<InformasjonselementerUtleder> informasjonselementer) {
        this.behandlingAnsvarligRepository = behandlingAnsvarligRepository;

        this.tilbakekrevingRepository = tilbakekrevingRepository;
        this.vilkårResultatRepository = vilkårResultatRepository;
        this.søknadRepository = søknadRepository;
        this.behandlingRepository = behandlingRepository;
        this.behandlingVedtakRepository = behandlingVedtakRepository;
        this.totrinnTjeneste = totrinnTjeneste;
        this.ungdomsprogramPeriodeRepository = ungdomsprogramPeriodeRepository;
        this.vilkårsavklaringPåVentTjeneste = vilkårsavklaringPåVentTjeneste;
        this.behandlingsoppretterTjeneste = behandlingsoppretterTjeneste;
        this.revurderingAktivitetspengerEnabled = revurderingAktivitetspengerEnabled;
        this.informasjonselementer = informasjonselementer;
    }

    private static Språkkode getSpråkkode(Behandling behandling, SøknadRepository søknadRepository) {
        Optional<SøknadEntitet> søknadOpt = søknadRepository.hentSøknadHvisEksisterer(behandling.getId());
        if (søknadOpt.isPresent()) {
            return søknadOpt.get().getSpråkkode();
        } else {
            return Språkkode.nb; // Defaulter
        }
    }

    private BehandlingDto lagBehandlingDto(Behandling behandling,
                                           Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlige,
                                           BehandlingsresultatDto behandlingsresultatDto,
                                           boolean erBehandlingMedGjeldendeVedtak) {
        var dto = new BehandlingDto();
        var behandlingVedtak = behandlingVedtakRepository.hentBehandlingVedtakForBehandlingId(behandling.getId()).orElse(null);
        BehandlingDtoUtil.setStandardfelter(behandling, behandlingAnsvarlige, dto, behandlingVedtak, erBehandlingMedGjeldendeVedtak, ungdomsprogramPeriodeRepository);
        initBehandlingResourceLinks(behandling, behandlingsresultatDto, dto);

        return dto;
    }

    private void initBehandlingResourceLinks(Behandling behandling, BehandlingsresultatDto behandlingsresultatDto, BehandlingDto dto) {
        dto.setSpråkkode(getSpråkkode(behandling, søknadRepository));
        dto.setBehandlingsresultat(behandlingsresultatDto);

        leggTilRettigheterLinks(dto);
        leggTilHandlingerResourceLinks(behandling, dto);
        leggTilGrunnlagResourceLinks(behandling, dto);
        leggTilStatusResultaterLinks(behandling, dto);

        if (BehandlingType.KLAGE.equals(behandling.getType())) {
            var uuidQueryParams = Map.of(BehandlingUuidDto.NAME, dto.getUuid().toString());
            dto.leggTil(getFraMap(KlageRestTjeneste.KLAGE_V2_PATH, "klage-vurdering", uuidQueryParams));
        }
    }

    private void leggTilRettigheterLinks(BehandlingDto dto) {
        var uuidQueryParams = Map.of(BehandlingUuidDto.NAME, dto.getUuid().toString());
        dto.leggTil(getFraMap(BehandlingRestTjeneste.RETTIGHETER_PATH, "behandling-rettigheter", uuidQueryParams));
    }

    private void leggTilStatusResultaterLinks(Behandling behandling, BehandlingDto dto) {
        var uuidQueryParams = Map.of(BehandlingUuidDto.NAME, behandling.getUuid().toString());

        if (BehandlingType.REVURDERING.equals(behandling.getType())) {
            dto.leggTil(getFraMap(BeregningsresultatRestTjeneste.HAR_SAMME_RESULTAT_PATH, "har-samme-resultat", uuidQueryParams));
        }
        dto.leggTil(getFraMap(PerioderTilBehandlingMedKildeRestTjeneste.BEHANDLING_PERIODER, "behandling-perioder-årsak", uuidQueryParams));
        dto.leggTil(getFraMap(PerioderTilBehandlingMedKildeRestTjeneste.BEHANDLING_PERIODER_MED_VILKÅR, "behandling-perioder-årsak-med-vilkår", uuidQueryParams));
        if (behandling.erYtelseBehandling()) {
            dto.leggTil(get(OppdragProxyRestTjeneste.OPPSUMMERING_URL, "oppdrag-oppsummering", uuidQueryParams));
        }
    }

    private void leggTilHandlingerResourceLinks(Behandling behandling, BehandlingDto dto) {

        if (behandling.getStatus().erFerdigbehandletStatus()) {
            return; // skip resten hvis ferdig
        }

        // Behandlingsmeny-operasjoner
        dto.leggTil(post(BehandlingRestTjeneste.BYTT_ENHET_PATH, "bytt-behandlende-enhet", new ByttBehandlendeEnhetDto()));
        dto.leggTil(post(BehandlingRestTjeneste.OPNE_FOR_ENDRINGER_PATH, "opne-for-endringer", new ReåpneBehandlingDto()));
        dto.leggTil(post(BehandlingRestTjeneste.HENLEGG_PATH, "henlegg-behandling", new HenleggBehandlingDto()));
        dto.leggTil(post(BehandlingRestTjeneste.GJENOPPTA_PATH, "gjenoppta-behandling", new GjenopptaBehandlingDto()));
        dto.leggTil(post(BehandlingRestTjeneste.SETT_PA_VENT_PATH, "sett-behandling-pa-vent", new SettBehandlingPaVentDto()));

        var uuidQueryParams = Map.of(BehandlingUuidDto.NAME, behandling.getUuid().toString());
        if (BehandlingType.FØRSTEGANGSSØKNAD.equals(behandling.getType())) {
            // ingenting spesielt p.t.
        } else if (BehandlingType.REVURDERING.equals(behandling.getType())) {
            dto.leggTil(getFraMap(AksjonspunktRestTjeneste.AKSJONSPUNKT_KONTROLLER_REVURDERING_PATH, "har-apent-kontroller-revurdering-aksjonspunkt", uuidQueryParams));
        }

        // Totrinnsbehandlin
        dto.leggTil(getFraMap(TotrinnskontrollRestTjeneste.ARSAKER_PATH, "totrinnskontroll-arsaker", uuidQueryParams));
        dto.leggTil(getFraMap(TotrinnskontrollRestTjeneste.ARSAKER_READ_ONLY_PATH, "totrinnskontroll-arsaker-readOnly", uuidQueryParams));
        if (BehandlingStatus.FATTER_VEDTAK.equals(behandling.getStatus())) {
            dto.leggTil(post(TotrinnskontrollRestTjeneste.BEKREFT_AKSJONSPUNKT_PATH, "bekreft-totrinnsaksjonspunkt", new BehandlingIdDto(behandling.getUuid())));
        }

    }


    public List<BehandlingDto> lagBehandlingDtoer(List<Behandling> behandlinger) {
        if (behandlinger.isEmpty()) {
            return Collections.emptyList();
        }
        Fagsak fagsak = behandlinger.get(0).getFagsak();
        Optional<BehandlingVedtak> gjeldendeVedtak = behandlingVedtakRepository.hentGjeldendeVedtak(fagsak);
        List<Long> behandlingIder = behandlinger.stream().map(Behandling::getId).toList();
        Map<Long, List<BehandlingAnsvarlig>> behandlingAnsvarligMap = behandlingAnsvarligRepository.hentBehandlingAnsvarlige(behandlingIder);
        Optional<Long> behandlingMedGjeldendeVedtak = gjeldendeVedtak.map(BehandlingVedtak::getBehandlingId);
        return behandlinger.stream().map(behandling -> {
            boolean erBehandlingMedGjeldendeVedtak = erBehandlingMedGjeldendeVedtak(behandling, behandlingMedGjeldendeVedtak);
            var behandlingsresultat = lagBehandlingsresultat(behandling);
            Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlige = behandlingAnsvarligMap.getOrDefault(behandling.getId(), Collections.emptyList())
                .stream()
                .collect(Collectors.toMap(BehandlingAnsvarlig::getBehandlingDel, Function.identity()));
            return lagBehandlingDto(behandling, behandlingAnsvarlige, behandlingsresultat, erBehandlingMedGjeldendeVedtak);
        }).collect(Collectors.toList());
    }

    BehandlingsresultatDto lagBehandlingsresultat(Behandling behandling) {
        var ref = BehandlingReferanse.fra(behandling);
        return lagBehandlingsresultat(ref);
    }

    private BehandlingsresultatDto lagBehandlingsresultat(BehandlingReferanse ref) {
        var dto = new BehandlingsresultatDto();

        Long behandlingId = ref.getBehandlingId();

        dto.setResultatType(ref.getBehandlingResultat());

        var vilkårResultater = vilkårResultatRepository.hentVilkårResultater(behandlingId);
        var vilkårResultaterMap = vilkårResultater.stream()
            .map(vp -> new AbstractMap.SimpleEntry<>(vp.getVilkårType(), new VilkårResultatDto(vp.getPeriode(), vp.getAvslagsårsak(), vp.getUtfall())))
            .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toSet())));
        dto.setVilkårResultat(vilkårResultaterMap);

        dto.setErRevurderingMedUendretUtfall(erRevurderingMedUendretUtfall(ref));

        var behandlingVedtak = behandlingVedtakRepository.hentBehandlingVedtakFor(ref.getBehandlingUuid());
        behandlingVedtak.ifPresent(bv -> dto.setVedtaksdato(bv.getVedtaksdato()));

        return dto;
    }

    boolean erBehandlingMedGjeldendeVedtak(Behandling behandling, Optional<Long> behandlingMedGjeldendeVedtak) {
        if (behandlingMedGjeldendeVedtak.isEmpty()) {
            return false;
        }
        return Objects.equals(behandlingMedGjeldendeVedtak.get(), behandling.getId());
    }

    public BehandlingDto lagUtvidetBehandlingDto(Behandling behandling, AsyncPollingStatus asyncStatus) {
        Optional<Behandling> sisteAvsluttedeIkkeHenlagteBehandling = behandlingRepository.finnSisteAvsluttedeIkkeHenlagteYtelsebehandling(behandling.getFagsakId());
        Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlige = behandlingAnsvarligRepository.hentBehandlingAnsvarlige(behandling.getId());
        boolean erBehandlingMedGjeldendeVedtak = erBehandlingMedGjeldendeVedtak(behandling, sisteAvsluttedeIkkeHenlagteBehandling.map(Behandling::getId));
        BehandlingDto dto = mapFra(behandling, behandlingAnsvarlige, erBehandlingMedGjeldendeVedtak);
        if (asyncStatus != null && !asyncStatus.isPending()) {
            dto.setAsyncStatus(asyncStatus);
        }
        return dto;
    }

    public BehandlingDto lagUtvidetBehandlingDtoForRevurderingensOriginalBehandling(Behandling revurdering) {
        var dto = new BehandlingDto();

        Optional<Long> originalBehandling = revurdering.getOriginalBehandlingId();

        var erBehandlingMedGjeldendeVedtak = erBehandlingMedGjeldendeVedtak(revurdering, originalBehandling);
        var behandlingVedtak = behandlingVedtakRepository.hentBehandlingVedtakForBehandlingId(revurdering.getId()).orElse(null);
        Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlig = behandlingAnsvarligRepository.hentBehandlingAnsvarlige(revurdering.getId());
        setStandardfelter(revurdering, behandlingAnsvarlig, dto, behandlingVedtak, erBehandlingMedGjeldendeVedtak, ungdomsprogramPeriodeRepository);

        var behandlingsresultatDto = lagBehandlingsresultat(revurdering);
        initBehandlingResourceLinks(revurdering, behandlingsresultatDto, dto);

        return dto;
    }

    private void settStandardfelterUtvidet(Behandling behandling, Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlige, BehandlingDto dto, boolean erBehandlingMedGjeldendeVedtak) {
        var behandlingVedtak = behandlingVedtakRepository.hentBehandlingVedtakForBehandlingId(behandling.getId()).orElse(null);

        BehandlingDtoUtil.settStandardfelterUtvidet(behandling, behandlingAnsvarlige, dto, behandlingVedtak, erBehandlingMedGjeldendeVedtak, ungdomsprogramPeriodeRepository);
    }

    BehandlingDto mapFra(Behandling behandling, Map<BehandlingDel, BehandlingAnsvarlig> behandlingAnsvarlige, boolean erBehandlingMedGjeldendeVedtak) {
        BehandlingDto dto = new BehandlingDto();
        settStandardfelterUtvidet(behandling, behandlingAnsvarlige, dto, erBehandlingMedGjeldendeVedtak);
        var behandlingsresultat = lagBehandlingsresultat(behandling);
        initBehandlingResourceLinks(behandling, behandlingsresultat, dto);

        return dto;
    }

    private void leggTilGrunnlagResourceLinks(Behandling behandling, BehandlingDto dto) {
        var uuidQueryParams = Map.of(BehandlingUuidDto.NAME, behandling.getUuid().toString());
        lagOriginalBehandlingLink(behandling).ifPresent(dto::leggTil);

        dto.leggTil(get(FagsakRestTjeneste.PATH, "fagsak", new SaksnummerDto(behandling.getFagsak().getSaksnummer())));

        dto.leggTil(get(HistorikkRestTjeneste.PATH, "historikk", new SaksnummerDto(behandling.getFagsak().getSaksnummer())));

        dto.leggTil(getFraMap(AksjonspunktRestTjeneste.AKSJONSPUNKT_V2_PATH, "aksjonspunkter", uuidQueryParams));
        dto.leggTil(getFraMap(EtterlysningRestTjeneste.ETTERLYSNINGER_PATH, "etterlysninger", uuidQueryParams));
        dto.leggTil(getFraMap(VilkårRestTjeneste.V3_PATH, "vilkar-v3", uuidQueryParams));

        dto.leggTil(getFraMap(SøknadRestTjeneste.SOKNAD_PATH, "soknad", uuidQueryParams));

        dto.leggTil(getFraMap(SøknadsfristRestTjeneste.SØKNADSFRIST_STATUS_PATH, "soknadsfrist-status", uuidQueryParams));

        dto.leggTil(getFraMap(PersonRestTjeneste.PERSONOPPLYSNINGER_PATH, "soeker-personopplysninger", uuidQueryParams));

        if (behandling.erYtelseBehandling()) {
            leggTilBeregnetYtelseBaserteLinks(behandling, dto, uuidQueryParams);
            if (FagsakYtelseType.UNGDOMSYTELSE.equals(behandling.getFagsakYtelseType())) {
                leggTilUngdomsytelseSpesifikkeLinks(dto, uuidQueryParams);
            } else if (FagsakYtelseType.AKTIVITETSPENGER.equals(behandling.getFagsakYtelseType())) {
                leggTilAktivitetspengerSpesifikkeLinks(dto, uuidQueryParams);
            }
        }
    }

    private static void leggTilUngdomsytelseSpesifikkeLinks(BehandlingDto dto, Map<String, String> uuidQueryParams) {
        dto.leggTil(getFraMap(UngdomsytelseRestTjeneste.SATSER_PATH, "satser", uuidQueryParams));
        dto.leggTil(getFraMap(UngdomsytelseRestTjeneste.MÅNEDSVIS_SATS_OG_UTBETALING_PATH, "månedsvis-sats-og-utbetaling", uuidQueryParams));
        dto.leggTil(getFraMap(UngdomsytelseRestTjeneste.UTTAK_PATH, "uttak", uuidQueryParams));
        dto.leggTil(getFraMap(UngdomsytelseRestTjeneste.UNGDOMSPROGRAM_PATH, "ungdomsprogram-informasjon", uuidQueryParams));
    }

    private static void leggTilAktivitetspengerSpesifikkeLinks(BehandlingDto dto, Map<String, String> uuidQueryParams) {
        dto.leggTil(getFraMap(AktivitetspengerRestTjeneste.BEREGNINGSGRUNNLAG_PATH, "beregningsgrunnlag", uuidQueryParams));
        dto.leggTil(getFraMap(AktivitetspengerRestTjeneste.SATS_OG_UTBETALING_PATH, "månedsvis-sats-og-utbetaling", uuidQueryParams));
        dto.leggTil(getFraMap(BostedRestTjeneste.BOSATT_PATH, "bosatt", uuidQueryParams));
        dto.leggTil(getFraMap(BostedRestTjeneste.BOSATT_FAKTA_PATH, "bosatt-fakta", uuidQueryParams));
    }

    private void leggTilBeregnetYtelseBaserteLinks(Behandling behandling, BehandlingDto dto, Map<String, String> uuidQueryParams) {
        boolean ytelseMedBeregning = InformasjonselementerUtleder.finnTjeneste(informasjonselementer, behandling.getFagsakYtelseType(), behandling.getType()).harBeregnetYtelse(behandling.getType());

        if (ytelseMedBeregning) {
            dto.leggTil(getFraMap(BeregningsresultatRestTjeneste.BEREGNINGSRESULTAT_PATH, "beregningsresultat", uuidQueryParams));
            dto.leggTil(getFraMap(KontrollerInntektRestTjeneste.KONTROLL_PERIODER_PATH, "kontroller-inntekt-perioder", uuidQueryParams));
            dto.leggTil(getFraMap(ArbeidsgiverRestTjeneste.ARBEIDSGIVER_PATH, "arbeidsgivere", uuidQueryParams));
            lagSimuleringResultatLink(behandling).ifPresent(dto::leggTil);
            lagTilbakekrevingValgLink(behandling).forEach(dto::leggTil);
        }
    }


    private Optional<ResourceLink> lagOriginalBehandlingLink(Behandling behandling) {
        if (behandling.getOriginalBehandlingId().isPresent()) {
            var originalBehandling = behandlingRepository.hentBehandling(behandling.getOriginalBehandlingId().get());
            var originalQueryParams = Map.of(BehandlingUuidDto.NAME, originalBehandling.getUuid().toString());
            return Optional.of(getFraMap(BehandlingRestTjeneste.REVURDERING_ORGINAL_PATH, "original-behandling", originalQueryParams));
        } else {
            return Optional.empty();
        }
    }

    private boolean erRevurderingMedUendretUtfall(BehandlingReferanse ref) {
        return ref.getBehandlingResultat().isBehandlingsresultatIkkeEndret();
    }

    private Optional<ResourceLink> lagSimuleringResultatLink(Behandling behandling) {
        var queryParams = Map.of(BehandlingUuidDto.NAME, behandling.getUuid().toString());
        return Optional.of(getFraMap(OppdragProxyRestTjeneste.SIMULERING_RESULTAT_URL, "simuleringResultat", queryParams));
    }

    private List<ResourceLink> lagTilbakekrevingValgLink(Behandling behandling) {
        var queryParams = Map.of(BehandlingUuidDto.NAME, behandling.getUuid().toString());

        List<ResourceLink> links = new ArrayList<>();
        if (tilbakekrevingRepository.hent(behandling.getId()).isPresent()) {
            links.add(getFraMap(TilbakekrevingRestTjeneste.VALG_PATH, "tilbakekrevingvalg", queryParams));
            links.add(getFraMap(TilbakekrevingRestTjeneste.VARSELTEKST_PATH, "tilbakekrevingsvarsel-fritekst", queryParams));
        }

        return links;
    }

    public BehandlingOperasjonerDto lovligeOperasjoner(Behandling b, BehandlingAnsvarlig behandlingAnsvarligLokalDel, BehandlingAnsvarlig behandlingAnsvarligSentralDel) {
        if (b.erSaksbehandlingAvsluttet()) {
            return BehandlingOperasjonerDto.builder(b.getUuid()).build(); // Skal ikke foreta menyvalg lenger
        } else if (BehandlingStatus.FATTER_VEDTAK == b.getStatus()) {
            boolean tilgokjenning = behandlingAnsvarligSentralDel != null
                && behandlingAnsvarligSentralDel.getAnsvarligSaksbehandler() != null
                && !behandlingAnsvarligSentralDel.getAnsvarligSaksbehandler().equalsIgnoreCase(SubjectHandler.getSubjectHandler().getUid());
            return BehandlingOperasjonerDto.builder(b.getUuid())
                .medTilGodkjenning(tilgokjenning)
                .medKanVurdereForutgaendeMedlemskapPaaNytt(kanVurdereForutgåendeMedlemskapPåNytt(b))
                .build();
        } else if (BehandlingStatus.NAV_KONTOR_BESLUTTER_VILKÅR == b.getStatus()) {
            boolean tilgokjenning = behandlingAnsvarligLokalDel != null
                && behandlingAnsvarligLokalDel.getAnsvarligSaksbehandler() != null
                && !behandlingAnsvarligLokalDel.getAnsvarligSaksbehandler().equalsIgnoreCase(SubjectHandler.getSubjectHandler().getUid());
            return BehandlingOperasjonerDto.builder(b.getUuid())
                .medTilGodkjenningVedNavKontor(tilgokjenning)
                .medKanVurdereForutgaendeMedlemskapPaaNytt(kanVurdereForutgåendeMedlemskapPåNytt(b))
                .build();
        } else {
            boolean kanÅpnesForEndring = b.erRevurdering() && !b.isBehandlingPåVent();
            boolean totrinnRetur = totrinnTjeneste.hentTotrinnaksjonspunktvurderinger(b).stream()
                .anyMatch(tt -> !tt.isGodkjent());
            return BehandlingOperasjonerDto.builder(b.getUuid())
                .medTilGodkjenning(false)
                .medTilGodkjenningVedNavKontor(false)
                .medFraBeslutter(!b.isBehandlingPåVent() && totrinnRetur)
                .medKanBytteEnhet(false)
                .medKanHenlegges(false)
                .medKanSettesPaVent(!b.isBehandlingPåVent())
                .medKanGjenopptas(b.isBehandlingPåVent())
                .medKanOpnesForEndringer(kanÅpnesForEndring)
                .medKanApneVilkarsavklaring(vilkårsavklaringPåVentTjeneste.kanÅpnes(b))
                .medKanSendeMelding(!b.isBehandlingPåVent())
                .medKanVurdereForutgaendeMedlemskapPaaNytt(kanVurdereForutgåendeMedlemskapPåNytt(b))
                .build();
        }
    }

    private boolean kanVurdereForutgåendeMedlemskapPåNytt(Behandling behandling) {
        return revurderingAktivitetspengerEnabled
            && behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
                behandling, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP);
    }

}
