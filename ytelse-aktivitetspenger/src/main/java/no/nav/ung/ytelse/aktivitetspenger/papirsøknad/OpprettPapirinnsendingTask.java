package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTask;
import no.nav.ung.domenetjenester.arkiv.ArkivTjeneste;
import no.nav.ung.fordel.handler.FordelProsessTaskTjeneste;
import no.nav.ung.fordel.handler.MottattMelding;
import no.nav.ung.fordel.handler.WrappedProsessTaskHandler;

@ProsessTask(OpprettPapirinnsendingTask.TASKTYPE)
@ApplicationScoped
public class OpprettPapirinnsendingTask extends WrappedProsessTaskHandler {
    public static final String TASKTYPE = "avp.opprettPapirinnsending";

    private final ArkivTjeneste arkiv;
    private final AktivitetspengerPapirsøknadTjeneste tjeneste;

    @Inject
    public OpprettPapirinnsendingTask(FordelProsessTaskTjeneste fordelProsessTaskTjeneste,
                                      ArkivTjeneste arkiv, AktivitetspengerPapirsøknadTjeneste tjeneste) {
        super(fordelProsessTaskTjeneste);
        this.arkiv = arkiv;
        this.tjeneste = tjeneste;
    }

    @Override
    public void precondition(MottattMelding melding) {
        if (melding.getJournalPostId() == null) {
            throw new IllegalStateException("Mangler journalpostId for papirinnsending");
        }
    }

    @Override
    public MottattMelding doTask(MottattMelding melding) {
        tjeneste.opprettFraOriginal(arkiv.hentJournalpostMetadata(melding.getJournalPostId()));
        return null;
    }
}
