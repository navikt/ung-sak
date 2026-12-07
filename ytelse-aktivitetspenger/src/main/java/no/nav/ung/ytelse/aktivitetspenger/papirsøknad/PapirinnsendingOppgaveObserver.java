package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.ung.domenetjenester.arkiv.PapirsøknadMottattEvent;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknadRepository;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingDokumentMottattEvent;
import no.nav.ung.sak.behandlingslager.behandling.søknad.PapirinnsendingStatusEvent;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto.Hendelse;
import no.nav.ung.sak.typer.JournalpostId;

@ApplicationScoped
public class PapirinnsendingOppgaveObserver {
    private AktivitetspengerPapirsøknadRepository repository;
    private Event<PapirinnsendingStatusEvent> events;

    protected PapirinnsendingOppgaveObserver() {
    }

    @Inject
    public PapirinnsendingOppgaveObserver(AktivitetspengerPapirsøknadRepository repository,
                                          Event<PapirinnsendingStatusEvent> events) {
        this.repository = repository;
        this.events = events;
    }

    public void mottattOriginal(@Observes PapirsøknadMottattEvent event) {
        var original = event.journalpost();
        if (!original.erSkannetAktivitetspengesøknad()
            || (original.getJournalstatus() != Journalstatus.MOTTATT && original.getJournalstatus() != Journalstatus.JOURNALFOERT)
            || original.getFagsakSystem().filter(s -> !Fagsystem.UNG_SAK.getOffisiellKode().equals(s)).isPresent()) {
            throw new IllegalArgumentException("Forventer en skannet aktivitetspengesøknad for ung-sak");
        }
        var journalpostId = new JournalpostId(original.getJournalpostId());
        repository.låsJournalpost(journalpostId);
        if (repository.finn(journalpostId).isPresent()) {
            return;
        }
        var registrering = new AktivitetspengerPapirsøknad(original.getAktørId().orElseThrow(
            () -> new IllegalStateException("Papirsøknaden mangler person")),
            journalpostId, java.util.Objects.requireNonNull(original.getMottattTidspunkt(), "Papirsøknaden mangler mottaksdato"));
        repository.lagre(registrering);
        events.fire(new PapirinnsendingStatusEvent(registrering, Hendelse.OPPRETTET));
    }

    public void mottattStrukturert(@Observes PapirinnsendingDokumentMottattEvent event) {
        var søknad = JsonUtils.fromString(event.payload(), Søknad.class);
        if (søknad.getKildesystem().filter(Kildesystem.PUNSJ::equals).isEmpty()) {
            return;
        }
        var registrering = repository.finnSøknadId(søknad.getSøknadId().getId());
        if (registrering.isEmpty()) {
            return;
        }
        var papir = registrering.get();
        if (!event.fagsakId().equals(papir.getFagsakId())
            || !event.journalpostId().equals(papir.getStrukturertJournalpostId())) {
            throw new IllegalStateException("Mottatt papirsøknad stemmer ikke med registreringen");
        }
        if (papir.lukkOppgave()) {
            repository.lagre(papir);
            events.fire(new PapirinnsendingStatusEvent(papir, Hendelse.LUKKET));
        }
    }
}
