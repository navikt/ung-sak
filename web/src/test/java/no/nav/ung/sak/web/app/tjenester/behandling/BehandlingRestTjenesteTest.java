package no.nav.ung.sak.web.app.tjenester.behandling;

import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import jakarta.servlet.http.HttpServletRequest;
import no.nav.ung.kodeverk.behandling.BehandlingType;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.sak.behandling.FagsakTjeneste;
import no.nav.ung.sak.behandling.prosessering.BehandlingsprosessApplikasjonTjeneste;
import no.nav.ung.sak.behandling.revurdering.OpprettRevurderingEllerOpprettDiffTask;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingAnsvarligRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.domene.behandling.steg.iverksettevedtak.HenleggBehandlingTjeneste;
import no.nav.ung.sak.domene.typer.tid.DatoIntervallEntitet;
import no.nav.ung.sak.etterlysning.VilkårsavklaringPåVentTjeneste;
import no.nav.ung.sak.kontrakt.behandling.NyBehandlingDto;
import no.nav.ung.sak.typer.Saksnummer;
import no.nav.ung.sak.web.app.tjenester.behandling.aksjonspunkt.BehandlingsutredningApplikasjonTjeneste;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BehandlingRestTjenesteTest {

    @Test
    void skalOppretteDiffTaskForEndretForutgåendeMedlemskapPåÅpenBehandling() throws Exception {
        var behandlingsoppretterTjeneste = mock(BehandlingsoppretterTjeneste.class);
        var prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
        var fagsakTjeneste = mock(FagsakTjeneste.class);
        var fagsak = mock(Fagsak.class);
        var saksnummer = new Saksnummer("123456789");
        var periode = DatoIntervallEntitet.fraOgMedTilOgMed(
            LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-31"));
        var dto = new NyBehandlingDto();
        dto.setSaksnummer(saksnummer);
        dto.setBehandlingType(BehandlingType.REVURDERING);
        dto.setBehandlingArsakType(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP);

        when(fagsakTjeneste.finnFagsakGittSaksnummer(saksnummer, true)).thenReturn(Optional.of(fagsak));
        when(fagsak.getId()).thenReturn(42L);
        when(fagsak.getSaksnummer()).thenReturn(saksnummer);
        when(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP)).thenReturn(true);
        when(behandlingsoppretterTjeneste.finnStandardperiodeForÅrsak(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, Optional.empty()))
            .thenReturn(Optional.of(periode));

        var tjeneste = new BehandlingRestTjeneste(
            mock(BehandlingsutredningApplikasjonTjeneste.class),
            mock(BehandlingAnsvarligRepository.class),
            behandlingsoppretterTjeneste,
            mock(BehandlingsprosessApplikasjonTjeneste.class),
            fagsakTjeneste,
            mock(HenleggBehandlingTjeneste.class),
            mock(BehandlingDtoTjeneste.class),
            mock(SjekkProsessering.class),
            mock(VilkårsavklaringPåVentTjeneste.class),
            prosessTaskTjeneste);

        var response = tjeneste.opprettNyBehandling(null, dto);

        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        verify(behandlingsoppretterTjeneste, never()).opprettManuellRevurdering(
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        var task = taskCaptor.getValue();
        assertEquals(42L, task.getFagsakId());
        assertEquals(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP.getKode(),
            task.getPropertyValue(OpprettRevurderingEllerOpprettDiffTask.BEHANDLING_ÅRSAK));
        assertEquals("2026-01-01/2026-01-31",
            task.getPropertyValue(OpprettRevurderingEllerOpprettDiffTask.PERIODER));
        assertEquals(202, response.getStatus());
        assertEquals("/fagsak/status?saksnummer=123456789", response.getLocation().toString());
    }

    @Test
    void skalOppretteManuellRevurderingNårDetIkkeFinnesÅpenBehandling() throws Exception {
        var behandlingsoppretterTjeneste = mock(BehandlingsoppretterTjeneste.class);
        var prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
        var behandlingsprosessTjeneste = mock(BehandlingsprosessApplikasjonTjeneste.class);
        var fagsakTjeneste = mock(FagsakTjeneste.class);
        var fagsak = mock(Fagsak.class);
        var behandling = mock(Behandling.class);
        var saksnummer = new Saksnummer("123456789");
        var dto = new NyBehandlingDto();
        dto.setSaksnummer(saksnummer);
        dto.setBehandlingType(BehandlingType.REVURDERING);
        dto.setBehandlingArsakType(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP);

        when(fagsakTjeneste.finnFagsakGittSaksnummer(saksnummer, true)).thenReturn(Optional.of(fagsak));
        when(behandlingsoppretterTjeneste.kanOppretteRevurderingPåÅpenBehandling(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP)).thenReturn(false);
        when(behandlingsoppretterTjeneste.opprettManuellRevurdering(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, Optional.empty()))
            .thenReturn(behandling);
        when(behandling.getUuid()).thenReturn(UUID.fromString("6e7ef9d5-e6a7-4ab1-bd88-0be3c30e0fc6"));
        when(behandlingsprosessTjeneste.asynkStartBehandlingsprosess(behandling)).thenReturn("gruppe");
        var request = mock(HttpServletRequest.class);
        when(request.getServletPath()).thenReturn("");

        var tjeneste = new BehandlingRestTjeneste(
            mock(BehandlingsutredningApplikasjonTjeneste.class),
            mock(BehandlingAnsvarligRepository.class),
            behandlingsoppretterTjeneste,
            behandlingsprosessTjeneste,
            fagsakTjeneste,
            mock(HenleggBehandlingTjeneste.class),
            mock(BehandlingDtoTjeneste.class),
            mock(SjekkProsessering.class),
            mock(VilkårsavklaringPåVentTjeneste.class),
            prosessTaskTjeneste);

        var response = tjeneste.opprettNyBehandling(request, dto);

        verify(behandlingsoppretterTjeneste).opprettManuellRevurdering(
            fagsak, BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP, Optional.empty());
        verify(prosessTaskTjeneste, never()).lagre(org.mockito.ArgumentMatchers.any(ProsessTaskData.class));
        assertEquals(202, response.getStatus());
    }
}
