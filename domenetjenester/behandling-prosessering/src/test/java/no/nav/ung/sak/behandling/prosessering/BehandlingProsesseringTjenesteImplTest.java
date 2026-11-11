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

}
