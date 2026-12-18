package no.nav.ung.domenetjenester.arkiv.journal;

import no.nav.k9.felles.integrasjon.saf.SafTjeneste;
import no.nav.ung.domenetjenester.arkiv.dok.DokTjeneste;
import no.nav.ung.domenetjenester.arkiv.dok.model.BrukerIdType;
import no.nav.ung.domenetjenester.arkiv.dok.model.KnyttTilAnnenSakRequest;
import no.nav.ung.domenetjenester.arkiv.dok.model.Sakstype;
import no.nav.ung.kodeverk.Fagsystem;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import no.nav.ung.sak.typer.Saksnummer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TilJournalføringTjenesteTest {

    private static final JournalpostId ORIGINAL = new JournalpostId("999");
    private static final JournalpostId KOPI = new JournalpostId("1000");
    private static final Saksnummer SAKSNUMMER = new Saksnummer("AVP123");
    private static final AktørId AKTØR_ID = AktørId.dummy();

    private final DokTjeneste dokTjeneste = mock(DokTjeneste.class);
    private final TilJournalføringTjeneste tjeneste = new TilJournalføringTjeneste(dokTjeneste, mock(SafTjeneste.class));

    @Test
    void knytter_til_saken_og_ferdigstiller_den_nye_journalposten() {
        when(dokTjeneste.knyttTilAnnenSak(eq(ORIGINAL), any())).thenReturn(KOPI);

        assertThat(tjeneste.knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId())).isEqualTo(KOPI);

        var request = ArgumentCaptor.forClass(KnyttTilAnnenSakRequest.class);
        var rekkefølge = inOrder(dokTjeneste);
        rekkefølge.verify(dokTjeneste).knyttTilAnnenSak(eq(ORIGINAL), request.capture());
        rekkefølge.verify(dokTjeneste).ferdigstillJournalpost(KOPI);
        rekkefølge.verifyNoMoreInteractions();
        assertThat(request.getValue().getSakstype()).isEqualTo(Sakstype.FAGSAK);
        assertThat(request.getValue().getFagsakId()).isEqualTo(SAKSNUMMER.getVerdi());
        assertThat(request.getValue().getFagsaksystem()).isEqualTo(Fagsystem.UNG_SAK.getOffisiellKode());
        assertThat(request.getValue().getTema()).isEqualTo(OmrådeTema.AVP.getOffisiellKode());
        assertThat(request.getValue().getBruker().getId()).isEqualTo(AKTØR_ID.getAktørId());
        assertThat(request.getValue().getBruker().getIdType()).isEqualTo(BrukerIdType.AKTOERID);
        assertThat(request.getValue().getJournalfoerendeEnhet()).isEqualTo(DokTjeneste.MASKINELL_JOURNALFØRENDE_ENHET);
    }

    @Test
    void avviser_tom_aktør_id_før_kobling() {
        assertThatThrownBy(() -> tjeneste.knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, ""))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(dokTjeneste);
    }

    @Test
    void ferdigstiller_ikke_når_koblingen_feiler() {
        when(dokTjeneste.knyttTilAnnenSak(eq(ORIGINAL), any())).thenThrow(new IllegalStateException("kobling feilet"));

        assertThatThrownBy(() -> tjeneste.knyttTilSak(ORIGINAL, SAKSNUMMER, OmrådeTema.AVP, AKTØR_ID.getAktørId()))
            .hasMessage("kobling feilet");

        var rekkefølge = inOrder(dokTjeneste);
        rekkefølge.verify(dokTjeneste).knyttTilAnnenSak(eq(ORIGINAL), any());
        rekkefølge.verifyNoMoreInteractions();
    }
}
