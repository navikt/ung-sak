package no.nav.ung.sak.mottak.dokumentmottak;

import jakarta.enterprise.inject.Instance;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.motattdokument.MottattDokument;
import no.nav.ung.sak.behandlingslager.fagsak.Fagsak;

import java.util.List;
import java.util.Optional;

public interface UtsattDokumentVurderer {

    static Optional<UtsattDokumentVurderer> finnVurderer(Instance<UtsattDokumentVurderer> instances, FagsakYtelseType ytelseType) {
        return FagsakYtelseTypeRef.Lookup.find(UtsattDokumentVurderer.class, instances, ytelseType);
    }

    UtsattDokumentVurdering vurderUtsettelseAvDokumenter(Fagsak fagsak, List<MottattDokument> dokumenter);
}
