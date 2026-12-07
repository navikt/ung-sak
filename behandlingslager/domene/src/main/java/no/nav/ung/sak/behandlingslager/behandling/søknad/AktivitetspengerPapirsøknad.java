package no.nav.ung.sak.behandlingslager.behandling.søknad;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import no.nav.ung.sak.behandlingslager.BaseEntitet;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirsøknadStatus;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.PapirinnsendingOppgavestatus;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Entity(name = "AktivitetspengerPapirsøknad")
@Table(name = "AVP_PAPIRSOKNAD")
public class AktivitetspengerPapirsøknad extends BaseEntitet {

    @Id
    private UUID id;

    @Column(name = "fagsak_id")
    private Long fagsakId;

    @Column(name = "aktoer_id", updatable = false)
    private String aktørId;

    @Column(name = "original_journalpost_id", nullable = false, updatable = false)
    private String originalJournalpostId;

    @Column(name = "strukturert_journalpost_id")
    private String strukturertJournalpostId;

    @Column(name = "startdato")
    private LocalDate startdato;

    @Column(name = "mottatt_tidspunkt", nullable = false, updatable = false)
    private LocalDateTime mottattTidspunkt;

    @Column(name = "innsendt_tidspunkt")
    private LocalDateTime innsendtTidspunkt;

    @Column(name = "opplysninger")
    private String opplysninger;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private PapirsøknadStatus status = PapirsøknadStatus.JOURNALFØRING_PÅGÅR;

    @Enumerated(EnumType.STRING)
    @Column(name = "oppgavestatus", nullable = false)
    private PapirinnsendingOppgavestatus oppgavestatus = PapirinnsendingOppgavestatus.AAPEN;

    @Column(name = "event_versjon", nullable = false)
    private long eventVersjon;

    @Version
    @Column(name = "versjon", nullable = false)
    private long versjon;

    protected AktivitetspengerPapirsøknad() {
    }

    public AktivitetspengerPapirsøknad(Long fagsakId, JournalpostId originalJournalpostId,
                                      LocalDate startdato, LocalDateTime mottattTidspunkt) {
        this.id = UUID.randomUUID();
        this.fagsakId = Objects.requireNonNull(fagsakId);
        this.originalJournalpostId = Objects.requireNonNull(originalJournalpostId).getVerdi();
        this.startdato = Objects.requireNonNull(startdato);
        this.mottattTidspunkt = Objects.requireNonNull(mottattTidspunkt);
        setOpprettetTidspunkt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
    }

    public AktivitetspengerPapirsøknad(AktørId aktørId, JournalpostId originalJournalpostId,
                                       LocalDateTime mottattTidspunkt) {
        this.id = UUID.randomUUID();
        this.aktørId = Objects.requireNonNull(aktørId).getId();
        this.originalJournalpostId = Objects.requireNonNull(originalJournalpostId).getVerdi();
        this.mottattTidspunkt = Objects.requireNonNull(mottattTidspunkt);
        this.status = PapirsøknadStatus.VENTER_PÅ_JOURNALFØRING;
        setOpprettetTidspunkt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
    }

    public void knyttTilSak(Long fagsakId, LocalDate startdato) {
        if (this.fagsakId != null || this.startdato != null) {
            throw new IllegalStateException("Papirsøknaden er allerede knyttet til en sak");
        }
        this.fagsakId = Objects.requireNonNull(fagsakId);
        this.startdato = Objects.requireNonNull(startdato);
        this.status = PapirsøknadStatus.JOURNALFØRING_PÅGÅR;
    }

    public boolean lukkOppgave() {
        if (oppgavestatus == PapirinnsendingOppgavestatus.LUKKET) {
            return false;
        }
        if (status != PapirsøknadStatus.ARKIVERT) {
            throw new IllegalStateException("Papirsøknaden er ikke arkivert");
        }
        oppgavestatus = PapirinnsendingOppgavestatus.LUKKET;
        return true;
    }

    public long nesteEventVersjon() {
        return ++eventVersjon;
    }

    public void journalført() {
        if (status != PapirsøknadStatus.JOURNALFØRING_PÅGÅR || fagsakId == null || startdato == null) {
            throw new IllegalStateException("Papirsøknaden venter ikke på journalføring");
        }
        status = PapirsøknadStatus.KLAR_FOR_REGISTRERING;
    }

    public void sendInn(String opplysninger, LocalDateTime tidspunkt) {
        if (status != PapirsøknadStatus.KLAR_FOR_REGISTRERING) {
            throw new IllegalStateException("Papirsøknaden er ikke klar for registrering");
        }
        this.opplysninger = Objects.requireNonNull(opplysninger);
        this.innsendtTidspunkt = Objects.requireNonNull(tidspunkt);
        status = PapirsøknadStatus.INNSENDING_PÅGÅR;
    }

    public void arkivert(JournalpostId journalpostId) {
        if (status != PapirsøknadStatus.INNSENDING_PÅGÅR) {
            throw new IllegalStateException("Papirsøknaden venter ikke på arkivering");
        }
        this.strukturertJournalpostId = Objects.requireNonNull(journalpostId).getVerdi();
        status = PapirsøknadStatus.ARKIVERT;
    }

    public UUID getId() { return id; }
    public Long getFagsakId() { return fagsakId; }
    public JournalpostId getOriginalJournalpostId() { return new JournalpostId(originalJournalpostId); }
    public JournalpostId getStrukturertJournalpostId() {
        return strukturertJournalpostId == null ? null : new JournalpostId(strukturertJournalpostId);
    }
    public LocalDate getStartdato() { return startdato; }
    public LocalDateTime getMottattTidspunkt() { return mottattTidspunkt; }
    public LocalDateTime getInnsendtTidspunkt() { return innsendtTidspunkt; }
    public String getOpplysninger() { return opplysninger; }
    public PapirsøknadStatus getStatus() { return status; }
    public AktørId getAktørId() { return aktørId == null ? null : new AktørId(aktørId); }
    public PapirinnsendingOppgavestatus getOppgavestatus() { return oppgavestatus; }
}
