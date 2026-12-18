package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.søknad.AktivitetspengerPapirsøknad;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.domene.typer.tid.JsonObjectMapper;
import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;

@ApplicationScoped
public class PapirinnsendingPubliseringTjeneste {
    private ProsessTaskTjeneste tasks;
    private FagsakRepository fagsaker;

    protected PapirinnsendingPubliseringTjeneste() {
    }

    @Inject
    public PapirinnsendingPubliseringTjeneste(ProsessTaskTjeneste tasks, FagsakRepository fagsaker) {
        this.tasks = tasks;
        this.fagsaker = fagsaker;
    }

    public void publiser(AktivitetspengerPapirsøknad r, UngSakPapirinnsendingEventDto.Hendelse hendelse) {
        var fagsak = r.getFagsakId() == null ? null : fagsaker.finnEksaktFagsak(r.getFagsakId());
        var aktør = r.getAktørId() != null ? r.getAktørId() : java.util.Objects.requireNonNull(fagsak).getAktørId();
        var versjon = r.nesteEventVersjon();
        var dto = new UngSakPapirinnsendingEventDto(r.getId(), aktør.getId(),
            fagsak == null ? null : fagsak.getSaksnummer().getVerdi(), LocalDateTime.now(), hendelse,
            r.getOppgavestatus(), new UngSakPapirinnsendingEventDto.Ventestatus(false, null, null, null),
            r.getOpprettetTidspunkt(), versjon);
        var task = ProsessTaskData.forProsessTask(PubliserPapirinnsendingEventTask.class);
        task.setProperty(PubliserPapirinnsendingEventTask.EKSTERN_ID, r.getId().toString());
        task.setGruppe("papirinnsending-" + r.getId());
        task.setSekvens(String.format(java.util.Locale.ROOT, "%020d", versjon));
        task.setCallIdFraEksisterende();
        try {
            task.setPayload(JsonObjectMapper.getJson(dto));
        } catch (IOException e) {
            throw new UncheckedIOException("Kunne ikke serialisere papirinnsendingshendelse", e);
        }
        tasks.lagre(task);
    }
}
