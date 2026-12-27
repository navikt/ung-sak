package no.nav.ung.ytelse.aktivitetspenger.mottak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.fpsak.tidsserie.StandardCombinators;
import no.nav.k9.søknad.felles.type.Periode;
import no.nav.k9.søknad.ytelse.aktivitetspenger.v1.Aktivitetspenger;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.Brevkode;
import no.nav.ung.kodeverk.vilkår.VilkårsavklaringÅrsaker;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.behandling.repository.BehandlingRepository;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;
import no.nav.ung.sak.mottak.dokumentmottak.SøknadParser;
import no.nav.ung.sak.mottak.dokumentmottak.UtsattDokumentVurderer;
import no.nav.ung.sak.mottak.dokumentmottak.UtsattDokumentVurdering;
import no.nav.ung.sak.perioder.ProsessTriggerPeriodeUtleder;
import no.nav.ung.ytelse.aktivitetspenger.perioder.AktivitetspengerSøknadsperiodeTjeneste;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@ApplicationScoped
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
public class AktivitetspengerUtsattDokumentVurderer implements UtsattDokumentVurderer {

    private static final Logger log = LoggerFactory.getLogger(AktivitetspengerUtsattDokumentVurderer.class);

    private BehandlingRepository behandlingRepository;
    private Instance<ProsessTriggerPeriodeUtleder> prosessTriggerPeriodeUtledere;
    private SøknadParser søknadParser;

    @Inject
    public AktivitetspengerUtsattDokumentVurderer(BehandlingRepository behandlingRepository, @Any Instance<ProsessTriggerPeriodeUtleder> prosessTriggerPeriodeUtledere, SøknadParser søknadParser) {
        this.behandlingRepository = behandlingRepository;
        this.prosessTriggerPeriodeUtledere = prosessTriggerPeriodeUtledere;
        this.søknadParser = søknadParser;
    }

    public AktivitetspengerUtsattDokumentVurderer() {
    }

    @Override
    public UtsattDokumentVurdering vurderUtsettelseAvDokumenter(Fagsak fagsak, List<MottattDokument> dokumenter) {
        LocalDateTimeline<Set<BehandlingÅrsakType>> endringerTilVurdering = finnEndringerTilVurdering(fagsak);
        if (endringerTilVurdering.isEmpty()) {
            return UtsattDokumentVurdering.ingenUtsettelse(dokumenter);
        }
        List<MottattDokument> skalUtsettes = new ArrayList<>();
        List<MottattDokument> skalIkkeUtsettes = new ArrayList<>();
        for (MottattDokument dokument : dokumenter) {
            if (!erAktivitetspengesøknadUtenBehandling(dokument) ) {
                skalIkkeUtsettes.add(dokument);
            } else {
                var søknadsperiode = finnSøknadsperiode(dokument);
                var overlappendePerioder = endringerTilVurdering.intersection(søknadsperiode);
                if (!overlappendePerioder.isEmpty()) {
                    log.warn("Utsetter behandling av søknad som overlapper med endringer til vurdering. Overlappende perioder til vurdering var " + overlappendePerioder.getLocalDateIntervals());
                    skalUtsettes.add(dokument);
                } else {
                    skalUtsettes.add(dokument);
                }
            }
        }
        return new UtsattDokumentVurdering(skalUtsettes, skalIkkeUtsettes);
    }

    private LocalDateTimeline<Boolean> finnSøknadsperiode(MottattDokument dokument) {
        var søknad = søknadParser.parseSøknad(dokument);
        Aktivitetspenger ytelse = søknad.getYtelse();
        return AktivitetspengerSøknadsperiodeTjeneste.tidslinjeFraVirkningstidspunkt(ytelse.getSøknadsperiodeFom());
    }


    private LocalDateTimeline<Set<BehandlingÅrsakType>> finnEndringerTilVurdering(Fagsak fagsak) {
        var endringsårsaker = VilkårsavklaringÅrsaker.alleÅrsaker();
        ProsessTriggerPeriodeUtleder prosessTriggerPeriodeUtleder = ProsessTriggerPeriodeUtleder.finnTjeneste(prosessTriggerPeriodeUtledere, fagsak.getYtelseType());
        List<Behandling> ikkeAvsluttetBehandlinger = behandlingRepository.hentBehandlingerSomIkkeErAvsluttetForFagsakId(fagsak.getId());
        LocalDateTimeline<Set<BehandlingÅrsakType>> behandlingårsakTidslinje = ikkeAvsluttetBehandlinger.stream().filter(Behandling::erYtelseBehandling)
            .map(Behandling::getId)
            .map(prosessTriggerPeriodeUtleder::utledTidslinje)
            .reduce((t1, t2) -> t1.crossJoin(t2, StandardCombinators::union))
            .orElse(LocalDateTimeline.empty());
        return behandlingårsakTidslinje.filterValue(årsakerPåBehandling ->
            årsakerPåBehandling.stream().anyMatch(endringsårsaker::contains));
    }

    static boolean erAktivitetspengesøknadUtenBehandling(MottattDokument dokument) {
        return dokument.getType() == Brevkode.AKTIVITETSPENGER_SOKNAD
            && dokument.getBehandlingId() == null;
    }

}
