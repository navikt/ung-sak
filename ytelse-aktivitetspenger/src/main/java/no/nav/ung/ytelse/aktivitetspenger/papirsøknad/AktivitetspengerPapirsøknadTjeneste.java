package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.k9.felles.exception.HttpStatuskodeException;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.felles.konfigurasjon.konfig.Tid;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Feil;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.AktivitetspengerSøknadValidator;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.dok.DokTjeneste;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.dokument.ArkivFilType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.DokumentStatus;
import no.nav.ung.kodeverk.dokument.VariantFormat;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.aktør.Personinfo;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakLåsRepository;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.dokument.arkiv.DokumentArkivTjeneste;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.bestilling.JournalpostType;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequest;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequestBuilder;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostResponse;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.mottak.SøknadMottakTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.InngåendeSaksdokument;
import no.nav.ung.sak.mottak.dokumentmottak.SaksbehandlingDokumentmottakTjeneste;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;
import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.KONFLIKT;
import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.REGISTRERING_FEILET;
import static no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException.Årsak.UGYLDIG;

/**
 * Registrerer papirsøknader om aktivitetspenger. Tjenesten gjør ingen tilgangskontroll, det er kallerens ansvar.
 */
@ApplicationScoped
public class AktivitetspengerPapirsøknadTjeneste {

    private static final Logger LOG = LoggerFactory.getLogger(AktivitetspengerPapirsøknadTjeneste.class);

    static final String PDF_MAL = "punsjet_papirsøknad_aktivitetspenger";
    static final String PDF_MAL_MAPPE = "soknad";
    static final String KANAL = Kanal.NAV_NO.name();

    private ArkivTjeneste arkivTjeneste;
    private DokumentArkivTjeneste dokumentArkivTjeneste;
    private TilJournalføringTjeneste journalføringTjeneste;
    private PapirsøknadJournalpostKontroll journalpostKontroll;
    private PersoninfoAdapter personinfoAdapter;
    private TpsTjeneste tpsTjeneste;
    private FagsakTjeneste fagsakTjeneste;
    private SøknadMottakTjeneste søknadMottaker;
    private BehandlendeEnhetTjeneste behandlendeEnhetTjeneste;
    private PdfGenKlient pdfGenKlient;
    private DokArkivKlient dokArkivKlient;
    private SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste;
    private MottatteDokumentRepository mottatteDokumentRepository;
    private FagsakLåsRepository fagsakLåsRepository;

    public AktivitetspengerPapirsøknadTjeneste() {
        // CDI
    }

    @Inject
    public AktivitetspengerPapirsøknadTjeneste(ArkivTjeneste arkivTjeneste,
                                               DokumentArkivTjeneste dokumentArkivTjeneste,
                                               TilJournalføringTjeneste journalføringTjeneste,
                                               PapirsøknadJournalpostKontroll journalpostKontroll,
                                               PersoninfoAdapter personinfoAdapter,
                                               TpsTjeneste tpsTjeneste,
                                               FagsakTjeneste fagsakTjeneste,
                                               @FagsakYtelseTypeRef(AKTIVITETSPENGER) Instance<SøknadMottakTjeneste> søknadMottaker,
                                               BehandlendeEnhetTjeneste behandlendeEnhetTjeneste,
                                               PdfGenKlient pdfGenKlient,
                                               DokArkivKlient dokArkivKlient,
                                               SaksbehandlingDokumentmottakTjeneste dokumentmottakTjeneste,
                                               MottatteDokumentRepository mottatteDokumentRepository,
                                               FagsakLåsRepository fagsakLåsRepository) {
        this.arkivTjeneste = arkivTjeneste;
        this.dokumentArkivTjeneste = dokumentArkivTjeneste;
        this.journalføringTjeneste = journalføringTjeneste;
        this.journalpostKontroll = journalpostKontroll;
        this.personinfoAdapter = personinfoAdapter;
        this.tpsTjeneste = tpsTjeneste;
        this.fagsakTjeneste = fagsakTjeneste;
        this.søknadMottaker = søknadMottaker.get();
        this.behandlendeEnhetTjeneste = behandlendeEnhetTjeneste;
        this.pdfGenKlient = pdfGenKlient;
        this.dokArkivKlient = dokArkivKlient;
        this.dokumentmottakTjeneste = dokumentmottakTjeneste;
        this.mottatteDokumentRepository = mottatteDokumentRepository;
        this.fagsakLåsRepository = fagsakLåsRepository;
    }

    public PapirsøknadDokument hentOriginal(PersonIdent søker, JournalpostId journalpostId) {
        AktørId aktørId = finnAktørId(søker);
        JournalpostInfo original = arkivTjeneste.hentJournalpostInfo(journalpostId);
        journalpostKontroll.verifiserEier(original, aktørId);

        String dokumentInfoId = Optional.ofNullable(original.getDokumentInfoId())
            .orElseThrow(() -> new PapirsøknadAvvistException(UGYLDIG, "Journalpost " + journalpostId.getVerdi() + " har ingen dokumenter."));
        byte[] dokument = dokumentArkivTjeneste.hentDokument(journalpostId, dokumentInfoId);
        return new PapirsøknadDokument(dokument, "papirsøknad-" + dokumentInfoId + ".pdf");
    }

    /**
     * Finner eller oppretter en sak for ikke-digital bruker og journalfører originalen mot den.
     * Returnerer journalposten som er knyttet til saken. Bruk denne ved registrering av søknaden og ved gjentatte kall.
     */
    public JournalførtOriginal journalførOriginal(PersonIdent søker, JournalpostId journalpostId, LocalDate søknadsdato) {
        AktørId aktørId = finnAktørId(søker);
        JournalpostInfo original = arkivTjeneste.hentJournalpostInfo(journalpostId);
        journalpostKontroll.verifiserEier(original, aktørId);

        Fagsak fagsak = søknadMottaker.finnEllerOpprettFagsakForIkkeDigitalBruker(AKTIVITETSPENGER, aktørId, søknadsdato, null);
        Saksnummer saksnummer = fagsak.getSaksnummer();

        if (journalpostKontroll.erAlleredeJournalførtMotSaken(original, saksnummer)) {
            LOG.info("Papirsøknad AVP: originalen er allerede journalført mot saken. saksnummer={}, journalpostId={}", saksnummer, journalpostId.getVerdi());
            return new JournalførtOriginal(saksnummer, journalpostId);
        }

        journalpostKontroll.validerIkkeJournalførMotAnnenSak(original, saksnummer);

        JournalpostId journalførtJournalpostId;
        if (original.getJournalstatus() == Journalstatus.JOURNALFOERT) {
            journalførtJournalpostId = journalføringTjeneste.knyttTilSak(journalpostId, saksnummer, OmrådeTema.AVP, aktørId.getAktørId());
        } else {
            journalføringTjeneste.tilJournalføring(journalpostId, Optional.of(saksnummer.getVerdi()), OmrådeTema.AVP, aktørId.getAktørId());
            journalførtJournalpostId = journalpostId;
        }
        LOG.info("Papirsøknad AVP: originalen er journalført mot saken. saksnummer={}, journalpostId={}", saksnummer, journalførtJournalpostId.getVerdi());
        return new JournalførtOriginal(saksnummer, journalførtJournalpostId);
    }

    public record JournalførtOriginal(Saksnummer saksnummer, JournalpostId journalpostId) {
    }

    public OpprettJournalpostResponse registrerSøknad(AktivitetspengerPapirsøknad papirsøknad) {
        return registrerSøknad(papirsøknad, null);
    }

    public OpprettJournalpostResponse registrerSøknad(AktivitetspengerPapirsøknad papirsøknad, JournalpostId strukturertJournalpostId) {
        validerStøttetKombinasjon(papirsøknad);

        Personinfo personinfo = tpsTjeneste.hentBrukerForFnr(papirsøknad.søker(), AKTIVITETSPENGER)
            .orElseThrow(() -> new PapirsøknadAvvistException(UGYLDIG, "Finner ikke personen i PDL."));
        Fagsak fagsak = fagsakTjeneste.finnesEnFagsakSomOverlapper(AKTIVITETSPENGER, personinfo.getAktørId(), Tid.TIDENES_BEGYNNELSE, Tid.TIDENES_ENDE)
            .orElseThrow(() -> new PapirsøknadAvvistException(UGYLDIG, "Finner ingen sak om aktivitetspenger. Journalfør papirsøknaden først."));
        JournalpostInfo original = arkivTjeneste.hentJournalpostInfo(papirsøknad.originalJournalpostId());
        journalpostKontroll.verifiserEier(original, personinfo.getAktørId());
        journalpostKontroll.verifiserJournalførtMotSaken(original, fagsak.getSaksnummer());

        if (strukturertJournalpostId != null) {
            return gjenoppta(papirsøknad, strukturertJournalpostId, fagsak, personinfo.getAktørId());
        }

        Søknad søknad = AktivitetspengerPapirsøknadMapper.tilSøknad(papirsøknad);
        validerSøknad(søknad);
        byte[] pdf = lagPdf(papirsøknad, personinfo.getNavn());
        String json = JsonUtils.toString(søknad);

        OpprettJournalpostResponse respons = opprettJournalpost(papirsøknad, personinfo.getNavn(), pdf,
            json.getBytes(StandardCharsets.UTF_8), fagsak.getSaksnummer());
        if (respons == null || respons.journalpostId() == null || !JournalpostId.erGyldig(respons.journalpostId())) {
            throw new PapirsøknadAvvistException(REGISTRERING_FEILET,
                "Dokarkiv returnerte ingen gyldig journalpostId. Finn journalposten i arkivet før du gjenopptar registreringen.");
        }
        JournalpostId journalpostId = new JournalpostId(respons.journalpostId());
        if (!respons.journalpostferdigstilt()) {
            throw registreringFeilet(journalpostId);
        }
        mottaSøknad(fagsak, journalpostId, json, papirsøknad.søknadsdato());
        LOG.info("Papirsøknad AVP registrert. saksnummer={}, originalJournalpostId={}, nyJournalpostId={}, porten={}",
            fagsak.getSaksnummer(), papirsøknad.originalJournalpostId().getVerdi(), respons.journalpostId(), papirsøknad.portenReferanse());
        return respons;
    }

    private OpprettJournalpostResponse gjenoppta(AktivitetspengerPapirsøknad papirsøknad, JournalpostId journalpostId,
                                                 Fagsak fagsak, AktørId aktørId) {
        var journalpost = arkivTjeneste.hentJournalpostInfo(journalpostId);
        journalpostKontroll.verifiserStrukturertSøknad(journalpost, aktørId, fagsak.getSaksnummer(), papirsøknad);
        if (journalpost.getJournalstatus() == Journalstatus.MOTTATT) {
            try {
                journalføringTjeneste.tilJournalføring(journalpostId, Optional.of(fagsak.getSaksnummer().getVerdi()), OmrådeTema.AVP, aktørId.getAktørId());
                journalpostKontroll.verifiserJournalførtMotSaken(arkivTjeneste.hentJournalpostInfo(journalpostId), fagsak.getSaksnummer());
            } catch (RuntimeException e) {
                throw registreringFeilet(journalpostId);
            }
        }
        mottaSøknad(fagsak, journalpostId, journalpost.getStrukturertPayload(), papirsøknad.søknadsdato());
        return new OpprettJournalpostResponse(journalpostId.getVerdi(), List.of(), true, null);
    }

    private void mottaSøknad(Fagsak fagsak, JournalpostId journalpostId, String json, LocalDate mottattDato) {
        try {
            fagsakLåsRepository.taLås(fagsak.getId());
            var eksisterende = mottatteDokumentRepository.hentMottatteDokument(fagsak.getId(), List.of(journalpostId), DokumentStatus.values());
            if (eksisterende.stream().anyMatch(d -> d.getType() != Brevkode.AKTIVITETSPENGER_SOKNAD
                || d.getStatus() == DokumentStatus.UGYLDIG || d.getStatus() == DokumentStatus.HENLAGT)) {
                throw new PapirsøknadAvvistException(KONFLIKT, "Journalpost " + journalpostId.getVerdi()
                    + " er allerede registrert med en annen dokumenttype, som ugyldig eller henlagt. Den må følges opp manuelt.");
            }
            if (eksisterende.isEmpty()) {
                dokumentmottakTjeneste.dokumenterAnkommet(List.of(InngåendeSaksdokument.builder()
                    .medFagsak(fagsak.getId(), AKTIVITETSPENGER)
                    .medType(Brevkode.AKTIVITETSPENGER_SOKNAD)
                    .medJournalpostId(journalpostId)
                    .medElektroniskSøknad(true)
                    .medPayload(json)
                    .medForsendelseMottatt(mottattDato)
                    .medForsendelseMottatt(mottattDato.atStartOfDay())
                    .build()));
            }
        } catch (PapirsøknadAvvistException e) {
            throw e;
        } catch (RuntimeException e) {
            throw registreringFeilet(journalpostId);
        }
    }

    private static PapirsøknadAvvistException registreringFeilet(JournalpostId journalpostId) {
        return new PapirsøknadAvvistException(REGISTRERING_FEILET, "Registreringen av journalpost " + journalpostId.getVerdi()
            + " er ikke fullført. Gjenoppta med strukturertJournalpostId=" + journalpostId.getVerdi()
            + ". Ikke opprett en ny journalpost.");
    }

    static String eksternReferanseId(AktivitetspengerPapirsøknad papirsøknad) {
        return papirsøknad.portenReferanse() + "-" + papirsøknad.originalJournalpostId().getVerdi();
    }

    private static void validerStøttetKombinasjon(AktivitetspengerPapirsøknad papirsøknad) {
        if (!papirsøknad.harBoddINorge() || papirsøknad.harJobbetUtenforNorge()) {
            throw new PapirsøknadAvvistException(UGYLDIG,
                "Du kan bare registrere søknader fra søkere som har bodd sammenhengende i Norge og ikke har jobbet utenfor Norge de siste 5 årene.");
        }
    }

    private static void validerSøknad(Søknad søknad) {
        List<Feil> feil = new AktivitetspengerSøknadValidator().valider(søknad);
        if (!feil.isEmpty()) {
            // Bare felt og feilkode, siden feilmeldingene kan inneholde verdier fra søknaden.
            String felter = feil.stream().map(f -> f.getFelt() + " (" + f.getFeilkode() + ")").collect(Collectors.joining(", "));
            throw new PapirsøknadAvvistException(UGYLDIG, "Søknaden er ugyldig: " + felter);
        }
    }

    private AktørId finnAktørId(PersonIdent søker) {
        return personinfoAdapter.hentAktørIdForPersonIdent(søker)
            .orElseThrow(() -> new PapirsøknadAvvistException(UGYLDIG, "Finner ikke personen i PDL."));
    }

    private byte[] lagPdf(AktivitetspengerPapirsøknad papirsøknad, String søkerNavn) {
        var data = new AktivitetspengerPapirsøknadPdfDto(
            søkerNavn,
            papirsøknad.søker().getIdent(),
            papirsøknad.søknadsdato(),
            papirsøknad.erBosattITrondheim(),
            papirsøknad.harBoddINorge(),
            papirsøknad.harJobbetUtenforNorge(),
            LocalDate.now());
        return pdfGenKlient.lagDokument(PDF_MAL, PDF_MAL_MAPPE, data, false).pdf();
    }

    private OpprettJournalpostResponse opprettJournalpost(AktivitetspengerPapirsøknad papirsøknad,
                                                          String søkerNavn,
                                                          byte[] pdf,
                                                          byte[] json,
                                                          Saksnummer saksnummer) {
        String brevkode = Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode();
        String tittel = "Punsjet søknad om aktivitetspenger - " + brevkode;
        String fnr = papirsøknad.søker().getIdent();

        var request = new OpprettJournalpostRequestBuilder()
            .journalpostType(JournalpostType.INNGAAENDE)
            .bruker(new OpprettJournalpostRequest.Bruker(fnr, OpprettJournalpostRequest.Bruker.BrukerIdType.FNR))
            .avsenderMottaker(new OpprettJournalpostRequest.AvsenderMottaker(fnr, søkerNavn, null, OpprettJournalpostRequest.AvsenderMottaker.IdType.FNR))
            .tema(Tema.AVP.name())
            .tittel(tittel)
            .kanal(KANAL)
            .datoMottatt(papirsøknad.søknadsdato().atStartOfDay())
            .journalfoerendeEnhet(DokTjeneste.MASKINELL_JOURNALFØRENDE_ENHET)
            .sak(OpprettJournalpostRequest.Sak.forSaksnummer(saksnummer.getVerdi()))
            .eksternReferanseId(eksternReferanseId(papirsøknad))
            .dokumenter(List.of(new OpprettJournalpostRequest.Dokument(
                tittel,
                brevkode,
                "SOK",
                List.of(
                    new OpprettJournalpostRequest.DokumentVariantArkivertPDFA(pdf),
                    new OpprettJournalpostRequest.DokumentVariantArkivertPDFA(ArkivFilType.JSON.getKode(), VariantFormat.ORIGINAL.getOffisiellKode(), json)
                ))))
            .build();

        try {
            return dokArkivKlient.opprettJournalpostOgFerdigstill(request);
        } catch (HttpStatuskodeException e) {
            if (e.getHttpStatuskode() == 409) {
                LOG.warn("Papirsøknad AVP er allerede registrert. saksnummer={}, originalJournalpostId={}, porten={}",
                    saksnummer, papirsøknad.originalJournalpostId().getVerdi(), papirsøknad.portenReferanse());
                throw new PapirsøknadAvvistException(KONFLIKT, "Papirsøknaden i journalpost " + papirsøknad.originalJournalpostId().getVerdi()
                    + " er allerede opprettet for Porten-sak " + papirsøknad.portenReferanse()
                    + ". Det betyr ikke at søknaden er mottatt i ung-sak. Finn den strukturerte journalposten i arkivet og gjenoppta med strukturertJournalpostId.");
            }
            throw e;
        }
    }
}
