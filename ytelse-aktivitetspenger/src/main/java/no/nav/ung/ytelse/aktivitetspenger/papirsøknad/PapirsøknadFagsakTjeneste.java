package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import no.nav.k9.felles.konfigurasjon.konfig.Tid;
import no.nav.ung.domenetjenester.arkiv.JournalpostInfo;
import no.nav.ung.kodeverk.behandling.BehandlingDel;
import no.nav.ung.kodeverk.produksjonsstyring.OrganisasjonsEnhet;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.mottak.SøknadMottakTjeneste;
import no.nav.ung.sak.produksjonsstyring.behandlingenhet.BehandlendeEnhetTjeneste;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.Saksnummer;

import java.time.LocalDate;
import java.util.Optional;

import static no.nav.ung.kodeverk.behandling.FagsakYtelseType.AKTIVITETSPENGER;

@Dependent
class PapirsøknadFagsakTjeneste {

    private final FagsakTjeneste fagsakTjeneste;
    private final SøknadMottakTjeneste søknadMottaker;
    private final PapirsøknadJournalpostKontroll journalpostKontroll;
    private final BehandlendeEnhetTjeneste behandlendeEnhetTjeneste;

    @Inject
    PapirsøknadFagsakTjeneste(FagsakTjeneste fagsakTjeneste, @FagsakYtelseTypeRef(AKTIVITETSPENGER) SøknadMottakTjeneste søknadMottaker,
                             PapirsøknadJournalpostKontroll journalpostKontroll, BehandlendeEnhetTjeneste behandlendeEnhetTjeneste) {
        this.fagsakTjeneste = fagsakTjeneste;
        this.søknadMottaker = søknadMottaker;
        this.journalpostKontroll = journalpostKontroll;
        this.behandlendeEnhetTjeneste = behandlendeEnhetTjeneste;
    }

    // Saken må være lagret før dokarkiv kan utløse mottak av den strukturerte søknaden.
    @Transactional
    Saksopplysninger klargjørForRegistrering(AktørId aktørId, LocalDate søknadsdato, JournalpostInfo original) {
        Optional<Fagsak> eksisterendeSak = fagsakTjeneste.finnesEnFagsakSomOverlapper(AKTIVITETSPENGER, aktørId, Tid.TIDENES_BEGYNNELSE, Tid.TIDENES_ENDE);
        journalpostKontroll.erAlleredeJournalførtMotSaken(original, eksisterendeSak.map(Fagsak::getSaksnummer));
        Fagsak fagsak = eksisterendeSak.orElseGet(() -> søknadMottaker.finnEllerOpprettFagsakForIkkeDigitalBruker(
            AKTIVITETSPENGER, aktørId, søknadsdato, null));
        return new Saksopplysninger(fagsak.getSaksnummer(), behandlendeEnhetTjeneste.finnBehandlendeEnhetFor(fagsak, BehandlingDel.SENTRAL));
    }

    record Saksopplysninger(Saksnummer saksnummer, OrganisasjonsEnhet journalførendeEnhet) {
    }
}
