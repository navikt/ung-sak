package no.nav.ung.ytelse.aktivitetspenger.mottak;

import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.type.Periode;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottatteDokumentRepository;
import no.nav.ung.sak.mottak.dokumentmottak.HistorikkinnslagTjeneste;
import no.nav.ung.sak.mottak.dokumentmottak.SøknadParser;
import no.nav.ung.sak.typer.JournalpostId;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AktivitetspengerSøknadDokumentMottakerTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void skal_bevare_mottattdato_og_bare_normalisere_punsjet_innsendingstidspunkt(boolean papir) {
        var mottatt = LocalDateTime.of(2026, 4, 20, 0, 30);
        var startdato = LocalDate.of(2026, 5, 1);
        var dokument = new MottattDokument.Builder()
            .medFagsakId(1L)
            .medJournalPostId(new JournalpostId("123456"))
            .medType(Brevkode.AKTIVITETSPENGER_SOKNAD)
            .medMottattDato(mottatt.toLocalDate())
            .medMottattTidspunkt(mottatt)
            .build();
        var søknad = mock(Søknad.class);
        when(søknad.getMottattDato()).thenReturn(ZonedDateTime.parse("2026-04-19T22:30:00Z"));
        when(søknad.getKildesystem()).thenReturn(papir ? Optional.of(Kildesystem.PUNSJ) : Optional.empty());
        var ytelse = mock(Aktivitetspenger.class);
        when(ytelse.getSøknadsperiode()).thenReturn(new Periode(startdato, startdato));
        when(ytelse.getSøknadsperiodeFom()).thenReturn(startdato);
        when(søknad.getYtelse()).thenReturn(ytelse);
        var parser = mock(SøknadParser.class);
        when(parser.parseSøknad(dokument)).thenReturn(søknad);
        var behandling = mock(Behandling.class);
        when(behandling.getId()).thenReturn(2L);
        var persisterer = mock(AktivitetspengerSøknadPersisterer.class);
        var utleder = mock(VirkningstidspunktUtleder.class);
        when(utleder.utledVirkningstidspunkt(startdato, behandling)).thenReturn(startdato);
        var mottaker = new AktivitetspengerSøknadDokumentMottaker(parser, mock(MottatteDokumentRepository.class),
            persisterer, mock(HistorikkinnslagTjeneste.class), utleder);

        mottaker.lagreDokumentinnhold(List.of(dokument), behandling);

        assertThat(dokument.getMottattDato()).isEqualTo(mottatt.toLocalDate());
        assertThat(dokument.getMottattTidspunkt()).isEqualTo(mottatt);
        assertThat(dokument.getInnsendingstidspunkt()).isEqualTo(papir ? mottatt : mottatt.minusHours(2));
        verify(persisterer).lagreSøknadEntitet(søknad, dokument.getJournalpostId(), 2L, startdato, mottatt.toLocalDate());
    }
}
