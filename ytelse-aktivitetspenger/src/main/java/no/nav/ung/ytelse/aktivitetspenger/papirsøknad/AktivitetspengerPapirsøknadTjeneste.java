package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.enterprise.event.Event;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingStatusEvent;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;
import no.nav.k9.felles.konfigurasjon.konfig.Tid;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskStatus;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.AktivitetspengerSøknadValidator;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.domenetjenester.arkiv.journal.TilJournalføringTjeneste;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.behandling.BehandlingTema;
import no.nav.ung.kodeverk.dokument.ArkivFilType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.dokument.VariantFormat;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknadRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.domene.person.pdl.PersoninfoAdapter;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.formidling.bestilling.JournalpostType;
import no.nav.ung.sak.formidling.dokarkiv.DokArkivKlient;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequest;
import no.nav.ung.sak.formidling.dokarkiv.dto.OpprettJournalpostRequestBuilder;
import no.nav.ung.sak.formidling.pdfgen.PdfGenKlient;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.JournalførPapirsøknadRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.HentPapirinnsendingRequest;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadOpplysninger;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadResponse;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.SendInnPapirsøknadRequest;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.ytelse.aktivitetspenger.mottak.AktivitetspengerSøknadMottaker;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;

@ApplicationScoped
public class AktivitetspengerPapirsøknadTjeneste {

    private AktivitetspengerPapirsøknadRepository repository;
    private FagsakRepository fagsakRepository;
    private AktivitetspengerSøknadMottaker søknadMottaker;
    private PersoninfoAdapter personinfoAdapter;
    private ArkivTjeneste arkiv;
    private TilJournalføringTjeneste journalføring;
    private ProsessTaskTjeneste prosessTaskTjeneste;
    private TpsTjeneste tps;
    private PdfGenKlient pdfGen;
    private DokArkivKlient dokArkiv;
    private BehandlendeEnhetTjeneste enhetTjeneste;
    private MottatteDokumentRepository dokumentRepository;

    private Event<PapirinnsendingStatusEvent> oppgaveEvent;

    protected AktivitetspengerPapirsøknadTjeneste() {
    }

    @Inject
    public AktivitetspengerPapirsøknadTjeneste(AktivitetspengerPapirsøknadRepository repository,
            FagsakRepository fagsakRepository, AktivitetspengerSøknadMottaker søknadMottaker,
            PersoninfoAdapter personinfoAdapter, ArkivTjeneste arkiv, TilJournalføringTjeneste journalføring,
            ProsessTaskTjeneste prosessTaskTjeneste, TpsTjeneste tps, PdfGenKlient pdfGen,
            DokArkivKlient dokArkiv, BehandlendeEnhetTjeneste enhetTjeneste,
            MottatteDokumentRepository dokumentRepository, Event<PapirinnsendingStatusEvent> oppgaveEvent) {
        this.repository = repository;
        this.fagsakRepository = fagsakRepository;
        this.søknadMottaker = søknadMottaker;
        this.personinfoAdapter = personinfoAdapter;
        this.arkiv = arkiv;
        this.journalføring = journalføring;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
        this.tps = tps;
        this.pdfGen = pdfGen;
        this.dokArkiv = dokArkiv;
        this.enhetTjeneste = enhetTjeneste;
        this.dokumentRepository = dokumentRepository;
        this.oppgaveEvent = oppgaveEvent;
    }

    public PapirsøknadResponse journalfør(JournalførPapirsøknadRequest request) {
        repository.låsJournalpost(request.journalpostId());
        var aktørId = personinfoAdapter.hentAktørIdForPersonIdent(PersonIdent.fra(request.søkerIdent()))
            .orElseThrow(() -> ugyldig("Finner ikke personen"));
        repository.låsPerson(aktørId.getId());
        var eksisterende = repository.finn(request.journalpostId());
        if (eksisterende.isPresent() && eksisterende.get().getAktørId() != null
            && !eksisterende.get().getAktørId().equals(aktørId)) {
            throw ugyldig("Papirsøknaden tilhører en annen person");
        }
        if (eksisterende.isPresent() && eksisterende.get().getFagsakId() != null) {
            var registrering = eksisterende.get();
            var fagsak = fagsakRepository.finnEksaktFagsak(registrering.getFagsakId());
            if (!fagsak.getAktørId().equals(aktørId) || !registrering.getStartdato().equals(request.startdato())) {
                throw konflikt("Journalposten er allerede registrert med en annen person eller startdato");
            }
            return response(registrering, fagsak);
        }
        var original = arkiv.hentJournalpostMetadata(request.journalpostId());
        if (original.getAktørId().isPresent() && !original.getAktørId().get().equals(aktørId)) {
            throw ugyldig("Journalposten tilhører en annen person");
        }
        validerOriginal(original);
        Fagsak fagsak;
        if (original.getFagsakId().isPresent()) {
            if (!Objects.equals(original.getFagsakSystem().orElse(null), Fagsystem.UNG_SAK.getOffisiellKode())) {
                throw konflikt("Originaljournalposten er allerede knyttet til et annet fagsystem");
            }
            fagsak = hentFagsak(new Saksnummer(original.getFagsakId().get()));
            if (!fagsak.getAktørId().equals(aktørId)) {
                throw ugyldig("Journalpostens fagsak tilhører en annen person");
            }
        } else {
            fagsak = søknadMottaker.finnEllerOpprettFagsak(AKTIVITETSPENGER, aktørId, request.startdato(), Tid.TIDENES_ENDE);
        }
        var registrering = eksisterende.orElseGet(() -> new AktivitetspengerPapirsøknad(
            aktørId, request.journalpostId(), original.getMottattTidspunkt()));
        registrering.knyttTilSak(fagsak.getId(), request.startdato());
        repository.lagre(registrering);
        oppgaveEvent.fire(new PapirinnsendingStatusEvent(registrering,
            eksisterende.isEmpty() ? UngSakPapirinnsendingEventDto.Hendelse.OPPRETTET
                : UngSakPapirinnsendingEventDto.Hendelse.OPPDATERT));
        opprettTask(registrering, fagsak);
        return response(registrering, fagsak);
    }

    public PapirsøknadResponse sendInn(SendInnPapirsøknadRequest request) {
        var fagsak = hentFagsak(new Saksnummer(request.saksnummer()));
        var registrering = hentPåSak(fagsak, request.registreringId(), true);
        if (registrering.getOpplysninger() != null) {
            if (!hentOpplysninger(registrering).equals(request.opplysninger())) {
                throw konflikt("Opplysningene er allerede sendt inn og kan ikke endres");
            }
            return response(registrering, fagsak);
        }
        if (registrering.getStatus() != PapirsøknadStatus.KLAR_FOR_REGISTRERING) {
            throw konflikt("Originaljournalposten må være journalført før opplysningene sendes inn");
        }
        if (!registrering.getStartdato().equals(request.opplysninger().startdato())) {
            throw konflikt("Startdatoen må være den samme som ved journalføring");
        }
        var person = tps.hentBrukerForAktør(fagsak.getAktørId(), AKTIVITETSPENGER).orElseThrow();
        validerOpplysninger(registrering, person.getPersonIdent(), request.opplysninger());
        registrering.sendInn(JsonUtils.toString(new LagredeOpplysninger(
            1, person.getPersonIdent().getIdent(), person.getNavn(), request.opplysninger())), LocalDateTime.now());
        repository.lagre(registrering);
        opprettTask(registrering, fagsak);
        return response(registrering, fagsak);
    }

    public PapirsøknadResponse hent(Saksnummer saksnummer, UUID id) {
        var fagsak = hentFagsak(saksnummer);
        return response(hentPåSak(fagsak, id, false), fagsak);
    }

    public PapirsøknadResponse hentOppgave(HentPapirinnsendingRequest request) {
        var aktør = personinfoAdapter.hentAktørIdForPersonIdent(PersonIdent.fra(request.søkerIdent()))
            .orElseThrow(() -> ugyldig("Finner ikke personen"));
        var r = repository.finn(request.registreringId(), false)
            .orElseThrow(() -> ugyldig("Finner ikke papirinnsendingen"));
        var fagsak = r.getFagsakId() == null ? null : fagsakRepository.finnEksaktFagsak(r.getFagsakId());
        var registrertAktør = fagsak == null ? r.getAktørId() : fagsak.getAktørId();
        if (!aktør.equals(registrertAktør)) {
            throw ugyldig("Finner ikke papirinnsendingen for personen");
        }
        return response(r, fagsak);
    }

    public List<PapirsøknadResponse> hentForSak(Saksnummer saksnummer) {
        var fagsak = hentFagsak(saksnummer);
        return repository.hentForFagsak(fagsak.getId()).stream().map(r -> response(r, fagsak)).toList();
    }

    public void behandle(UUID id) {
        var registrering = repository.finn(id, true).orElseThrow();
        var fagsak = fagsakRepository.finnEksaktFagsak(registrering.getFagsakId());
        if (registrering.getStatus() == PapirsøknadStatus.JOURNALFØRING_PÅGÅR) {
            journalførOriginal(registrering, fagsak);
        } else if (registrering.getStatus() == PapirsøknadStatus.INNSENDING_PÅGÅR) {
            arkiver(registrering, fagsak);
        }
    }

    private void journalførOriginal(AktivitetspengerPapirsøknad registrering, Fagsak fagsak) {
        var original = arkiv.hentJournalpostMetadata(registrering.getOriginalJournalpostId());
        validerOriginal(original);
        validerSakstilknytning(original, fagsak);
        if (original.getAktørId().isPresent() && !original.getAktørId().get().equals(fagsak.getAktørId())) {
            throw ugyldig("Journalposten tilhører en annen person");
        }
        if (original.getJournalstatus() == Journalstatus.MOTTATT) {
            if (!journalføring.tilJournalføring(registrering.getOriginalJournalpostId(),
                Optional.of(fagsak.getSaksnummer().getVerdi()), OmrådeTema.AVP, fagsak.getAktørId().getId())) {
                throw new IllegalStateException("Papirsøknaden kunne ikke journalføres");
            }
        } else if (original.getFagsakId().isEmpty()) {
            throw konflikt("Journalført original mangler tilknytning til riktig fagsak");
        }
        registrering.journalført();
        repository.lagre(registrering);
    }

    private void arkiver(AktivitetspengerPapirsøknad registrering, Fagsak fagsak) {
        var lagret = hentInnhold(registrering);
        var opplysninger = lagret.opplysninger();
        var ident = PersonIdent.fra(lagret.søkerIdent());
        var søknad = PapirsøknadMapper.map(registrering, ident, opplysninger);
        var pdf = pdfGen.lagDokument("punsjet_aktivitetspenger", "soknad",
            PapirsøknadPdfInnhold.fra(lagret.søkerNavn(), ident.getIdent(),
                registrering.getMottattTidspunkt().toLocalDate(), registrering.getInnsendtTidspunkt().toLocalDate(), opplysninger),
            false).pdf();
        var enhet = enhetTjeneste.finnBehandlendeEnhetFor(fagsak, BehandlingDel.NAV_KONTOR);
        var tittel = "Registrert papirsøknad om aktivitetspenger";
        var svar = dokArkiv.opprettJournalpost(new OpprettJournalpostRequestBuilder()
            .journalpostType(JournalpostType.INNGAAENDE)
            .bruker(new OpprettJournalpostRequest.Bruker(ident.getIdent(), OpprettJournalpostRequest.Bruker.BrukerIdType.FNR))
            .avsenderMottaker(new OpprettJournalpostRequest.AvsenderMottaker(
                ident.getIdent(), lagret.søkerNavn(), null, OpprettJournalpostRequest.AvsenderMottaker.IdType.FNR))
            .tema(Tema.AVP.name())
            .behandlingstema(BehandlingTema.AKTIVITESTPENGER_VILKÅR)
            .kanal(Kanal.NAV_NO.name())
            .journalfoerendeEnhet(enhet.getEnhetId())
            .eksternReferanseId("avp-papirsoknad-" + registrering.getId())
            .tittel(tittel)
            .dokumenter(List.of(new OpprettJournalpostRequest.Dokument(
                tittel, Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode(), "SOK",
                List.of(new OpprettJournalpostRequest.DokumentVariantArkivertPDFA(pdf),
                    new OpprettJournalpostRequest.DokumentVariantArkivertPDFA(ArkivFilType.JSON.getKode(),
                        VariantFormat.ORIGINAL.getOffisiellKode(), JsonUtils.toString(søknad).getBytes(StandardCharsets.UTF_8))))))
            .build());
        // Journalhendelsen sender den strukturerte søknaden gjennom ordinær fordel-/mottaksflyt.
        registrering.arkivert(new JournalpostId(svar.journalpostId()));
        repository.lagre(registrering);
    }

    private void opprettTask(AktivitetspengerPapirsøknad registrering, Fagsak fagsak) {
        var task = ProsessTaskData.forProsessTask(AktivitetspengerPapirsøknadTask.class);
        task.setProperty(AktivitetspengerPapirsøknadTask.REGISTRERING_ID, registrering.getId().toString());
        task.setSaksnummer(fagsak.getSaksnummer().getVerdi());
        task.setCallIdFraEksisterende();
        prosessTaskTjeneste.lagre(task);
    }

    private Fagsak hentFagsak(Saksnummer saksnummer) {
        var fagsak = fagsakRepository.hentSakGittSaksnummer(saksnummer)
            .orElseThrow(() -> ugyldig("Finner ikke fagsaken"));
        if (fagsak.getYtelseType() != AKTIVITETSPENGER) {
            throw ugyldig("Fagsaken gjelder ikke aktivitetspenger");
        }
        return fagsak;
    }

    private AktivitetspengerPapirsøknad hentPåSak(Fagsak fagsak, UUID id, boolean lås) {
        var registrering = repository.finn(id, lås).filter(r -> r.getFagsakId().equals(fagsak.getId()));
        return registrering.orElseThrow(() -> ugyldig("Finner ikke papirsøknaden på saken"));
    }

    private PapirsøknadResponse response(AktivitetspengerPapirsøknad r, Fagsak fagsak) {
        var status = r.getStatus();
        if (status == PapirsøknadStatus.ARKIVERT) {
            if (!dokumentRepository.hentMottatteDokument(fagsak.getId(), List.of(r.getStrukturertJournalpostId())).isEmpty()) {
                status = PapirsøknadStatus.MOTTATT;
            }
        } else if ((status == PapirsøknadStatus.JOURNALFØRING_PÅGÅR || status == PapirsøknadStatus.INNSENDING_PÅGÅR)
            && prosessTaskTjeneste.finnAlle(AktivitetspengerPapirsøknadTask.TASKTYPE, ProsessTaskStatus.FEILET)
            .stream().anyMatch(t -> r.getId().toString().equals(t.getPropertyValue(AktivitetspengerPapirsøknadTask.REGISTRERING_ID)))) {
            status = PapirsøknadStatus.FEILET;
        }
        return new PapirsøknadResponse(r.getId(), fagsak == null ? null : fagsak.getSaksnummer().getVerdi(), r.getOriginalJournalpostId(),
            r.getStrukturertJournalpostId(), r.getMottattTidspunkt().toLocalDate(), r.getStartdato(),
            r.getInnsendtTidspunkt(), status, r.getOppgavestatus(), r.getOpplysninger() == null ? null : hentOpplysninger(r));
    }

    private static PapirsøknadOpplysninger hentOpplysninger(AktivitetspengerPapirsøknad r) {
        return hentInnhold(r).opplysninger();
    }

    private static LagredeOpplysninger hentInnhold(AktivitetspengerPapirsøknad r) {
        var lagret = JsonUtils.fromString(r.getOpplysninger(), LagredeOpplysninger.class);
        if (lagret.versjon() != 1) {
            throw new IllegalStateException("Ukjent versjon av lagret papirsøknad");
        }
        return lagret;
    }

    private static void validerOpplysninger(AktivitetspengerPapirsøknad r, PersonIdent ident,
                                            PapirsøknadOpplysninger opplysninger) {
        try {
            var søknad = PapirsøknadMapper.map(r, ident, opplysninger);
            if (!new AktivitetspengerSøknadValidator().valider(søknad).isEmpty()) {
                throw ugyldig("Søknaden har ugyldige opplysninger. Kontroller medlemskap, perioder og inntekter.");
            }
        } catch (IllegalArgumentException e) {
            throw ugyldig("Søknaden har ugyldig språk, landkode eller perioder");
        }
    }

    private static void validerOriginal(JournalpostInfo original) {
        if (!"I".equals(original.getType()) || original.getTema() != Tema.AVP
            || (original.getJournalstatus() != Journalstatus.MOTTATT && original.getJournalstatus() != Journalstatus.JOURNALFOERT)) {
            throw ugyldig("Forventer en mottatt eller journalført inngående journalpost på tema aktivitetspenger");
        }
        if (original.getMottattTidspunkt() == null) {
            throw ugyldig("Originaljournalposten mangler mottaksdato");
        }
    }

    private static void validerSakstilknytning(JournalpostInfo original, Fagsak fagsak) {
        if (original.getFagsakId().isPresent()
            && (!Objects.equals(original.getFagsakId().get(), fagsak.getSaksnummer().getVerdi())
                || !Objects.equals(original.getFagsakSystem().orElse(null), Fagsystem.UNG_SAK.getOffisiellKode()))) {
            throw konflikt("Originaljournalposten er allerede knyttet til en annen sak");
        }
    }

    private static PapirsøknadValideringsfeil ugyldig(String melding) {
        return new PapirsøknadValideringsfeil(melding, false);
    }

    private static PapirsøknadValideringsfeil konflikt(String melding) {
        return new PapirsøknadValideringsfeil(melding, true);
    }

    public record LagredeOpplysninger(int versjon, String søkerIdent, String søkerNavn,
                                     PapirsøknadOpplysninger opplysninger) {
        @Override
        public String toString() {
            return "LagredeOpplysninger[versjon=" + versjon + "]";
        }
    }
}
