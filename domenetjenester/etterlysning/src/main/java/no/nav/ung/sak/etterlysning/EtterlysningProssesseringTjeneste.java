package no.nav.ung.sak.etterlysning;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.k9.prosesstask.api.ProsessTaskData;
import no.nav.k9.prosesstask.api.ProsessTaskTjeneste;
import no.nav.ung.brukerdialog.kontrakt.oppgaver.OppgaveRequest;
import no.nav.ung.kodeverk.varsel.EtterlysningType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.etterlysning.Etterlysning;
import no.nav.ung.sak.behandlingslager.etterlysning.EtterlysningRepository;

@ApplicationScoped
public class EtterlysningProssesseringTjeneste {

    private EtterlysningRepository etterlysningRepository;
    private OpprettOppgaveTjeneste opprettOppgaveTjeneste;
    private UngBrukerdialogOppgaveKlient oppgaveKlient;
    private ProsessTaskTjeneste prosessTaskTjeneste;
    private VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste;

    public EtterlysningProssesseringTjeneste() {
        // CDI
    }

    @Inject
    public EtterlysningProssesseringTjeneste(EtterlysningRepository etterlysningRepository,
                                             OpprettOppgaveTjeneste opprettOppgaveTjeneste,
                                             UngBrukerdialogOppgaveKlient oppgaveKlient,
                                             ProsessTaskTjeneste prosessTaskTjeneste,
                                             VilkårsavklaringPåVentTjeneste vilkårsavklaringPåVentTjeneste) {
        this.etterlysningRepository = etterlysningRepository;
        this.opprettOppgaveTjeneste = opprettOppgaveTjeneste;
        this.oppgaveKlient = oppgaveKlient;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
        this.vilkårsavklaringPåVentTjeneste = vilkårsavklaringPåVentTjeneste;
    }

    public void settTilUtløpt(Behandling behandling) {
        final var etterlysninger = etterlysningRepository.hentUtløpteEtterlysningerSomVenterPåSvar(behandling.getId());
        etterlysninger.stream()
            .map(Etterlysning::getType)
            .distinct()
            .forEach(type -> vilkårsavklaringPåVentTjeneste.lukkÅpentFaktaaksjonspunkt(behandling, type));

        etterlysninger.forEach(e -> {
            oppgaveKlient.oppgaveUtløpt(new OppgaveRequest(new no.nav.ung.brukerdialog.typer.AktørId(behandling.getAktørId().getAktørId()), e.getEksternReferanse()));
            e.utløpt();
        });
        etterlysningRepository.lagre(etterlysninger);
    }

    public void settTilAvbrutt(Behandling behandling) {
        final var etterlysninger = etterlysningRepository.hentEtterlysningerSomSkalAvbrytes(behandling.getId());

        etterlysninger.forEach(e -> {
            oppgaveKlient.avbrytOppgave(new OppgaveRequest(new no.nav.ung.brukerdialog.typer.AktørId(behandling.getAktørId().getAktørId()), e.getEksternReferanse()));
            e.avbryt();
        });

        etterlysningRepository.lagre(etterlysninger);
    }

    public void opprett(Behandling behandling, EtterlysningType etterlysningType) {
        var opprettet = opprettOppgaveTjeneste.opprett(behandling, etterlysningType);
        opprettet.forEach(e -> {
            var prosessTaskData = ProsessTaskData.forProsessTask(SettEtterlysningTilUtløptDersomVenterTask.class);
            prosessTaskData.setBehandling(behandling.getFagsakId(), behandling.getId());
            prosessTaskData.setNesteKjøringEtter(e.getFrist());
            prosessTaskTjeneste.lagre(prosessTaskData);
        });
    }
}
