package no.nav.ung.domenetjenester.arkiv;

import no.nav.k9.felles.integrasjon.saf.Kanal;
import no.nav.k9.felles.integrasjon.saf.Tema;

import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.k9.søknad.JsonUtils;
import no.nav.k9.søknad.Søknad;
import no.nav.k9.søknad.felles.Kildesystem;
import no.nav.k9.søknad.felles.Versjon;
import no.nav.k9.søknad.felles.personopplysninger.Søker;
import no.nav.k9.søknad.felles.type.NorskIdentitetsnummer;
import no.nav.k9.søknad.felles.type.Språk;
import no.nav.k9.søknad.felles.type.SøknadId;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.domenetjenester.arkiv.journalpostvurderer.*;
import no.nav.ung.fordel.handler.FordelProsessTaskTjeneste;
import no.nav.ung.fordel.handler.MottattMelding;
import no.nav.ung.fordel.handler.MottattMeldingTjeneste;
import no.nav.ung.fordel.repo.journalpost.JournalpostMottattEntitet;
import no.nav.ung.fordel.repo.journalpost.JournalpostRepository;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.produksjonsstyring.OmrådeTema;
import no.nav.ung.sak.typer.AktørId;
import no.nav.ung.sak.typer.JournalpostId;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class HentDataFraJoarkAktivitetspengerTaskTest {

    private AtomicInteger counter = new AtomicInteger(0);

    private ProsessTaskTjeneste prosessTaskTjeneste = mock(ProsessTaskTjeneste.class);
    private JournalpostRepository journalpostRepository = mock(JournalpostRepository.class);
    private MottattMeldingTjeneste meldingTjeneste = mock(MottattMeldingTjeneste.class);
    private FordelProsessTaskTjeneste fordelProsessTaskTjeneste;

    @Spy
    private IgnorertJournalpost ignorertJournalpost = new IgnorertJournalpost();
    @Spy
    private AlleredeMottattJournalpost alleredeMottattJournalpost = new AlleredeMottattJournalpost(journalpostRepository);
    @Spy
    private StrukturertJournalpost strukturertJournalpost = new StrukturertJournalpost(true);
    @Spy
    private UhåndtertJournalpost uhåndtertJournalpost = new UhåndtertJournalpost();

    @Mock
    private ArkivTjeneste arkivTjeneste;

    @Mock
    private PapirinnsendingVurderer papirinnsendingVurderer;

    static String hent(String prefix, String navn, String suffix) {
        InputStream inputStream = HentDataFraJoarkAktivitetspengerTaskTest.class.getClassLoader().getResourceAsStream(String.format("%s/%s.%s", prefix, navn, suffix));
        if (inputStream == null)
            throw new IllegalArgumentException("Finner ikke '" + navn + "'.");
        try {
            return IOUtils.toString(inputStream, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("Feil ved lesing av json '" + navn + "'", e);
        }
    }

    @BeforeEach
    public void beforeEach() {
        fordelProsessTaskTjeneste = new FordelProsessTaskTjeneste(prosessTaskTjeneste, meldingTjeneste);
        reset(ignorertJournalpost, alleredeMottattJournalpost, strukturertJournalpost, uhåndtertJournalpost, journalpostRepository, arkivTjeneste);
        when(papirinnsendingVurderer.vurder(any(), any())).thenReturn(VurdertJournalpost.ikkeHåndtert());
    }

    @Test
    void skal_ikke_behandle_dersom_allerede_mottatt() {
        var melding = mottattMeldingFraNavNo("aktivitetspenger/gyldigSøknad");
        //TODO tema for aktivitetspenger
        melding.setTema(OmrådeTema.UNG);
        melding.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());

        var task = initTask(melding, Journalstatus.MOTTATT);

        // allerede mottatt
        when(journalpostRepository.finnJournalpostMottatt(any())).thenReturn(Optional.of(mock(JournalpostMottattEntitet.class)));

        var nyMelding = task.doTask(melding);

        assertThat(nyMelding).isNull();
        verifyBlittVurdertAv(alleredeMottattJournalpost);
        verifyNoInteractions(strukturertJournalpost, uhåndtertJournalpost);
        verifyIkkeLagretIJournalpostRepository();
    }

    @Test
    void skal_route_skannet_søknad_til_egen_task_uten_gosys_eller_digital_ruting() {
        var melding = mottattMeldingFraNavNo("aktivitetspenger/gyldigSøknad");
        melding.setTema(OmrådeTema.AVP);
        var info = journalpostInfoFraMelding(melding, Journalstatus.MOTTATT);
        info.setType("I");
        info.setTema(Tema.AVP);
        info.setKanal(Kanal.SKAN_IM);
        info.setStrukturertPayload(null);
        var task = initTask(info);
        var neste = melding.nesteSteg("avp.opprettPapirinnsending");
        when(papirinnsendingVurderer.vurder(any(), eq(info))).thenReturn(VurdertJournalpost.håndtert(neste));

        task.doTask(melding.getProsessTaskData());

        verify(papirinnsendingVurderer).vurder(any(), eq(info));
        verify(prosessTaskTjeneste).lagre(neste.getProsessTaskData());
        verifyNoInteractions(alleredeMottattJournalpost, strukturertJournalpost, uhåndtertJournalpost);
        verifyIkkeLagretIJournalpostRepository();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void skal_motta_bare_punsjet_søknad_på_journalførthendelse_uten_punsjeoppgave_eller_duplikat(boolean papir) {
        var melding = mottattMeldingFraNavNo("aktivitetspenger/gyldigSøknad");
        melding.setTema(OmrådeTema.AVP);
        melding.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());
        melding.setJournalføringHendelsetype(JournalføringHendelsetype.ENDELING_JOURNALFØRT);
        var søknad = new Søknad()
            .medSøknadId(SøknadId.of("00000000-0000-0000-0000-000000000001"))
            .medVersjon(Versjon.of("1.0.0"))
            .medSpråk(Språk.NORSK_BOKMÅL)
            .medSøker(new Søker(NorskIdentitetsnummer.of("00000000000")))
            .medMottattDato(LocalDate.of(2026, 4, 20).atStartOfDay(ZoneId.of("Europe/Oslo")))
            .medYtelse(new Aktivitetspenger().medSøknadsperiodeFom(LocalDate.of(2026, 5, 1)));
        if (papir) {
            søknad.medKildesystem(Kildesystem.PUNSJ);
        }
        melding.setPayload(JsonUtils.toString(søknad));
        var info = journalpostInfoFraMelding(melding, Journalstatus.JOURNALFOERT);
        info.setFagsakId("12345");
        info.setFagsakSystem(no.nav.ung.kodeverk.Fagsystem.UNG_SAK.getOffisiellKode());
        var task = initTask(info);

        var neste = task.doTask(melding);

        if (!papir) {
            assertThat(neste).isNull();
            verifyIkkeLagretIJournalpostRepository();
            return;
        }
        assertThat(neste.getProsessTaskData().getTaskType()).isEqualTo(VurderStrukturertDokumentTask.TASKTYPE);
        verifyNoInteractions(uhåndtertJournalpost);
        verifyLagretIJournalpostRepository();

        when(journalpostRepository.finnJournalpostMottatt(any())).thenReturn(Optional.of(mock(JournalpostMottattEntitet.class)));
        assertThat(task.doTask(melding)).isNull();
        verify(journalpostRepository, times(1)).lagreMottatt(any());
    }

    @Test
    void skal_route_aktivitetspenger() {
        var melding = mottattMeldingFraNavNo("aktivitetspenger/gyldigSøknad");
        //TODO tema for aktivitetspenger
        melding.setTema(OmrådeTema.UNG);
        melding.setBrevkode(Brevkode.AKTIVITETSPENGER_SOKNAD.getOffisiellKode());

        var task = initTask(melding, Journalstatus.MOTTATT);

        var nyMelding = task.doTask(melding);

        assertThat(nyMelding.getProsessTaskData().getTaskType()).isEqualTo(VurderStrukturertDokumentTask.TASKTYPE);
        verifyBlittVurdertAv(strukturertJournalpost);
        verifyNoInteractions(uhåndtertJournalpost);
        verifyLagretIJournalpostRepository();
    }

    private JournalpostInfo journalpostInfoFraMelding(MottattMelding melding, Journalstatus journalstatus) {
        var journalpostInfo = new JournalpostInfo();
        journalpostInfo.setIdent(melding.getAktørId().map(AktørId::new).orElse(null));
        journalpostInfo.setStrukturertPayload(melding.getPayloadAsString().orElse(null));
        journalpostInfo.setForsendelseTidspunkt(melding.getForsendelseMottattTidspunkt().orElseThrow());
        journalpostInfo.setBrevkode(Optional.ofNullable(melding.getBrevkode()).orElse(Brevkode.AKTIVITETSPENGER_SOKNAD_KODE));
        journalpostInfo.setTema(no.nav.k9.felles.integrasjon.saf.Tema.valueOf(melding.getTema().getKode()));
        journalpostInfo.setJournalstatus(journalstatus);
        return journalpostInfo;
    }

    private HentDataFraJoarkTask initTask(MottattMelding melding, Journalstatus journalstatus) {
        return initTask(journalpostInfoFraMelding(melding, journalstatus));
    }

    private HentDataFraJoarkTask initTask(JournalpostInfo journalpostInfo) {
        when(arkivTjeneste.hentJournalpostInfo(any())).thenReturn(journalpostInfo);
        var task = new HentDataFraJoarkTask(fordelProsessTaskTjeneste, arkivTjeneste, journalpostRepository,
                strukturertJournalpost, alleredeMottattJournalpost, ignorertJournalpost, uhåndtertJournalpost, papirinnsendingVurderer);
        return task;
    }

    private void verifyBlittVurdertAv(Journalpostvurderer journalpostvurderer) {
        inOrder(journalpostvurderer).verify(journalpostvurderer, calls(1)).vurder(any(), any());
    }

    private void verifyLagretIJournalpostRepository() {
        inOrder(journalpostRepository).verify(journalpostRepository, calls(1)).lagreMottatt(any());
    }

    private void verifyIkkeLagretIJournalpostRepository() {
        inOrder(journalpostRepository).verify(journalpostRepository, never()).lagreMottatt(any());
    }

    private MottattMelding mottattMeldingFraNavNo(String navn) {
        var mm = new MottattMelding(new ProsessTaskData(HentDataFraJoarkTask.class).medSekvens("1"));

        mm.setJournalPostId(new JournalpostId("journalpost-" + counter.incrementAndGet()));
        mm.setPayload(hent("søknader", navn, "json"));
        mm.setAktørId("min-aktørid");
        mm.setForsendelseMottattTidspunkt(LocalDateTime.now());
        return mm;
    }
}
