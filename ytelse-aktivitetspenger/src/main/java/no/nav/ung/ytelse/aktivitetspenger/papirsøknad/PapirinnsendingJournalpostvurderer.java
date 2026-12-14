package no.nav.ung.ytelse.aktivitetspenger.papirsøknad;

import jakarta.enterprise.context.Dependent;
import no.nav.k9.felles.integrasjon.saf.Journalstatus;
import no.nav.ung.domenetjenester.arkiv.JournalføringHendelsetype;
import no.nav.ung.domenetjenester.arkiv.journalpostvurderer.PapirinnsendingVurderer;
import no.nav.ung.domenetjenester.arkiv.journalpostvurderer.Vurderingsgrunnlag;
import no.nav.ung.domenetjenester.arkiv.journalpostvurderer.VurdertJournalpost;
import no.nav.ung.kodeverk.Fagsystem;

import java.util.Set;

@Dependent
public class PapirinnsendingJournalpostvurderer implements PapirinnsendingVurderer {
    @Override
    public Set<JournalføringHendelsetype> relevanteHendelsetyper() {
        return Set.of(JournalføringHendelsetype.MOTTATT, JournalføringHendelsetype.TEMA_ENDRET,
            JournalføringHendelsetype.ENDELING_JOURNALFØRT);
    }

    @Override
    public boolean skalVurdere(Vurderingsgrunnlag grunnlag) {
        var original = grunnlag.journalpostInfo();
        return original.erSkannetAktivitetspengesøknad()
            && (original.getJournalstatus() == Journalstatus.MOTTATT || original.getJournalstatus() == Journalstatus.JOURNALFOERT)
            && original.getFagsakSystem().filter(s -> !Fagsystem.UNG_SAK.getOffisiellKode().equals(s)).isEmpty();
    }

    @Override
    public VurdertJournalpost gjørVurdering(Vurderingsgrunnlag grunnlag) {
        return VurdertJournalpost.håndtert(grunnlag.melding().nesteSteg(OpprettPapirinnsendingTask.TASKTYPE));
    }
}
