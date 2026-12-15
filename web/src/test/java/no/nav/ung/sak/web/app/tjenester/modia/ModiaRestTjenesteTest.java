package no.nav.ung.sak.web.app.tjenester.modia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.behandlingslager.fagsak.FagsakRepository;
import no.nav.ung.sak.domene.person.tps.TpsTjeneste;
import no.nav.ung.sak.kontrakt.behandling.SaksnummerDto;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.PersonIdent;
import no.nav.ung.sak.typer.Saksnummer;

class ModiaRestTjenesteTest {

    private static final String FNR = "17420373147";
    private static final String KODE = "0b8f6c1e-6f5d-4c1a-9f1e-2d3c4b5a6978";

    private final FagsakRepository fagsakRepository = mock(FagsakRepository.class);
    private final TpsTjeneste tpsTjeneste = mock(TpsTjeneste.class);
    private final ModiacontextholderKlient modiacontextholderKlient = mock(ModiacontextholderKlient.class);

    @BeforeEach
    void setUp() {
        var fagsak = Fagsak.opprettNy(FagsakYtelseType.UNGDOMSYTELSE, AktørId.dummy(), new Saksnummer("ABC12"));
        when(fagsakRepository.hentSakGittSaksnummer(any())).thenReturn(Optional.of(fagsak));
        when(tpsTjeneste.hentFnrForAktør(any())).thenReturn(new PersonIdent(FNR));
        when(modiacontextholderKlient.lagFnrKode(any())).thenReturn(KODE);
    }

    @Test
    void skal_lage_lenke_med_kode_og_uten_fnr() {
        var tjeneste = new ModiaRestTjeneste(fagsakRepository, tpsTjeneste, modiacontextholderKlient, "https://modiapersonoversikt.intern.dev.nav.no");

        var lenke = tjeneste.lagModiaLenke(new SaksnummerDto("ABC12"));

        assertThat(lenke.url()).isEqualTo("https://modiapersonoversikt.intern.dev.nav.no/?sokFnrCode=" + KODE);
        assertThat(lenke.url()).doesNotContain(FNR);
    }

    @Test
    void skal_ignorere_sti_i_konfigurert_url() {
        var tjeneste = new ModiaRestTjeneste(fagsakRepository, tpsTjeneste, modiacontextholderKlient, "https://modiapersonoversikt.intern.nav.no/new/");

        var lenke = tjeneste.lagModiaLenke(new SaksnummerDto("ABC12"));

        assertThat(lenke.url()).isEqualTo("https://modiapersonoversikt.intern.nav.no/?sokFnrCode=" + KODE);
    }
}
