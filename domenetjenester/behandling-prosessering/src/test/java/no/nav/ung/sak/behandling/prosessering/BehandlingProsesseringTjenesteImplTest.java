package no.nav.ung.sak.behandling.prosessering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskGruppe;
import no.nav.ung.sak.behandling.prosessering.task.FortsettBehandlingTask;
import no.nav.ung.sak.behandling.prosessering.task.GjenopptaBehandlingTask;
import no.nav.ung.sak.behandlingskontroll.BehandlingskontrollTjeneste;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.EndringsresultatSnapshot;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakProsessTaskRepository;
import no.nav.ung.sak.domene.registerinnhenting.EndringsresultatSjekker;
import no.nav.ung.sak.domene.registerinnhenting.RegisterdataEndringshåndterer;
import no.nav.ung.sak.domene.registerinnhenting.task.DiffOgReposisjonerTask;
import no.nav.ung.sak.typer.AktørId;

class BehandlingProsesseringTjenesteImplTest {

    private static final Long FAGSAK_ID = 1L;
    private static final Long BEHANDLING_ID = 2L;

    private FagsakProsessTaskRepository fagsakProsessTaskRepository;
    private BehandlingProsesseringTjenesteImpl tjeneste;
    private Behandling behandling;

    @BeforeEach
    void setUp() {
        fagsakProsessTaskRepository = mock(FagsakProsessTaskRepository.class);
        var endringsresultatSjekker = mock(EndringsresultatSjekker.class);
        when(endringsresultatSjekker.opprettEndringsresultatPåBehandlingsgrunnlagSnapshot(BEHANDLING_ID)).thenReturn(EndringsresultatSnapshot.opprett());
        tjeneste = new BehandlingProsesseringTjenesteImpl(mock(BehandlingskontrollTjeneste.class), mock(RegisterdataEndringshåndterer.class),
            null, null, endringsresultatSjekker, fagsakProsessTaskRepository);

        behandling = mock(Behandling.class);
        when(behandling.getFagsakId()).thenReturn(FAGSAK_ID);
        when(behandling.getId()).thenReturn(BEHANDLING_ID);
        when(behandling.getAktørId()).thenReturn(AktørId.dummy());
        when(behandling.erYtelseBehandling()).thenReturn(true);
    }

    @Test
    void synkronisering_får_gjenoppta_gruppe_selv_om_behandlingen_har_uferdig_gjenoppta_task() {
        when(fagsakProsessTaskRepository.finnAlleÅpneTasksForAngittSøk(FAGSAK_ID, BEHANDLING_ID, null))
            .thenReturn(List.of(ProsessTaskData.forProsessTask(GjenopptaBehandlingTask.class)));

        assertThat(tjeneste.opprettTaskGruppeForGjenopptaOppdaterFortsett(behandling, false, false, false)).isNull();

        ProsessTaskGruppe gruppe = tjeneste.opprettTaskGruppeForSynkronisering(behandling);

        assertThat(gruppe.getTasks()).extracting(e -> e.getTask().getTaskType())
            .containsExactly(GjenopptaBehandlingTask.TASKTYPE, DiffOgReposisjonerTask.TASKTYPE, FortsettBehandlingTask.TASKTYPE);
    }
}
