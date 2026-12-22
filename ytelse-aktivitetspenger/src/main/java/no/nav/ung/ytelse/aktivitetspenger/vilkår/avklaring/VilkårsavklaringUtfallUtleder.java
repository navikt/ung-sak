package no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring;

import no.nav.ung.kodeverk.varsel.EtterlysningStatus;
import no.nav.ung.kodeverk.vilkår.IkkeOppfyltDetaljertÅrsak;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.behandling.vilkår.VilkårJsonObjectMapper;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.Regelsporing;
import no.nav.ung.sak.behandlingslager.vilkårsavklaring.VilkårPeriodeAvklaring;
import no.nav.ung.sak.etterlysning.EtterlysningData;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring.VilkårsavklaringUtfall.AVSLÅS_AUTOMATISK;
import static no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring.VilkårsavklaringUtfall.VENTER_PÅ_UTTALELSE_FRA_BRUKER;
import static no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring.VilkårsavklaringUtfall.VURDERES_MANUELT_ETTER_AVKLARING;
import static no.nav.ung.ytelse.aktivitetspenger.vilkår.avklaring.VilkårsavklaringUtfall.VURDERES_MANUELT_NY_PERIODE;

public class VilkårsavklaringUtfallUtleder {

    private static final VilkårJsonObjectMapper JSON = new VilkårJsonObjectMapper();

    private final VilkårType vilkårType;
    private final VilkårPeriodeAvklaring foreslåttAvklaring;
    private final List<EtterlysningData> etterlysninger;
    private final boolean nySøknadsperiode;
    private final EtterlysningData etterlysningTilhørendeAvklaring;

    public VilkårsavklaringUtfallUtleder(VilkårType vilkårType, VilkårPeriodeAvklaring foreslåttAvklaring) {
        this(vilkårType, foreslåttAvklaring, List.of(), false);
    }

    private VilkårsavklaringUtfallUtleder(VilkårType vilkårType,
                                          VilkårPeriodeAvklaring foreslåttAvklaring,
                                          List<EtterlysningData> etterlysninger,
                                          boolean nySøknadsperiode) {
        this.vilkårType = Objects.requireNonNull(vilkårType, "vilkårType");
        this.foreslåttAvklaring = foreslåttAvklaring;
        this.etterlysninger = List.copyOf(etterlysninger);
        this.nySøknadsperiode = nySøknadsperiode;
        this.etterlysningTilhørendeAvklaring = finnEtterlysningTilhørendeAvklaring(foreslåttAvklaring, this.etterlysninger);
    }

    private static EtterlysningData finnEtterlysningTilhørendeAvklaring(VilkårPeriodeAvklaring avklaring, List<EtterlysningData> etterlysninger) {
        if (avklaring == null) {
            return null;
        }
        return etterlysninger.stream()
            .filter(etterlysning -> etterlysning.grunnlagsreferanse().equals(avklaring.getReferanse()))
            .findFirst()
            .orElse(null);
    }

    public VilkårsavklaringUtfallUtleder medEtterlysning(EtterlysningData etterlysning) {
        return medEtterlysninger(List.of(Objects.requireNonNull(etterlysning, "etterlysning")));
    }

    public VilkårsavklaringUtfallUtleder medEtterlysninger(List<EtterlysningData> etterlysninger) {
        return new VilkårsavklaringUtfallUtleder(this.vilkårType, this.foreslåttAvklaring, etterlysninger, this.nySøknadsperiode);
    }

    public VilkårsavklaringUtfallUtleder medNySøknadsperiode() {
        return new VilkårsavklaringUtfallUtleder(this.vilkårType, this.foreslåttAvklaring, this.etterlysninger, true);
    }

    // Avklaringen og en ny søknadsperiode gir hvert sitt utfall, siden de vurderes i hvert sitt aksjonspunkt.
    public Set<VilkårsavklaringUtfall> utledUtfall() {
        var utfall = EnumSet.noneOf(VilkårsavklaringUtfall.class);
        if (erVentende()) {
            utfall.add(VENTER_PÅ_UTTALELSE_FRA_BRUKER);
        } else if (foreslåttAvklaring != null) {
            utfall.add(kanAvslåsAutomatisk() ? AVSLÅS_AUTOMATISK : VURDERES_MANUELT_ETTER_AVKLARING);
        }
        if (nySøknadsperiode) {
            utfall.add(VURDERES_MANUELT_NY_PERIODE);
        }
        return utfall;
    }

    public LocalDateTime getFrist() {
        return etterlysninger.stream()
            .filter(VilkårsavklaringUtfallUtleder::erVentende)
            .map(EtterlysningData::frist)
            .filter(Objects::nonNull)
            .max(Comparator.naturalOrder())
            .orElse(null);
    }

    public VilkårPeriodeAvklaring getForeslåttAvklaring() {
        return foreslåttAvklaring;
    }

    public String utledBegrunnelse() {
        if (etterlysningHindrerAutomatiskUtledning()) {
            throw new IllegalStateException("Begrunnelse krever utløpt etterlysning eller svar uten uttalelse");
        }
        var årsakssetning = etterlysningTilhørendeAvklaring.status() == EtterlysningStatus.UTLØPT
            ? "Svarfrist utløpt. "
            : "Oppgaven besvart uten uttalelse. ";
        return årsakssetning + "Saken behandles automatisk. Legger til grunn samme årsak som i varsel til bruker.";
    }

    private boolean kanAvslåsAutomatisk() {
        if (!foreslåttAvklaring.skalSendeVarsel() || etterlysningHindrerAutomatiskUtledning()) {
            return false;
        }
        var ikkeOppfyltÅrsak = IkkeOppfyltDetaljertÅrsak.fraKode(vilkårType, foreslåttAvklaring.getIkkeOppfyltÅrsakKode());
        return ikkeOppfyltÅrsak != null
            && !ikkeOppfyltÅrsak.kreverFritekst()
            && ikkeOppfyltÅrsak.avslagsårsak().isPresent();
    }

    private boolean erVentende() {
        return etterlysninger.stream().anyMatch(VilkårsavklaringUtfallUtleder::erVentende);
    }

    private static boolean erVentende(EtterlysningData etterlysning) {
        return etterlysning.status() == EtterlysningStatus.OPPRETTET
            || etterlysning.status() == EtterlysningStatus.VENTER;
    }

    private boolean etterlysningHindrerAutomatiskUtledning() {
        if (etterlysningTilhørendeAvklaring == null) {
            return true;
        }
        return switch (etterlysningTilhørendeAvklaring.status()) {
            case UTLØPT -> false;
            case MOTTATT_SVAR -> etterlysningTilhørendeAvklaring.uttalelseData() != null && etterlysningTilhørendeAvklaring.uttalelseData().harUttalelse();
            default -> true;
        };
    }

    // Uttalelsens innhold er utelatt med vilje. Bare om deltakeren har uttalt seg, er relevant.
    public record RegelInput(UUID avklaringReferanse,
                              String ikkeOppfyltÅrsak,
                              boolean skalSendeVarsel,
                              List<EtterlysningRegelInput> etterlysninger,
                              boolean nySøknadsperiode) {
    }

    public record EtterlysningRegelInput(UUID grunnlagsreferanse,
                                         EtterlysningStatus status,
                                         Boolean harUttalelse,
                                         EtterlysningRelevans relevans) {
    }

    public enum EtterlysningRelevans {
        BENYTTET,
        IGNORERT
    }

    public record RegelEvaluering(Set<VilkårsavklaringUtfall> utfall) {
    }

    public RegelInput tilRegelInput() {
        return new RegelInput(
            foreslåttAvklaring != null ? foreslåttAvklaring.getReferanse() : null,
            foreslåttAvklaring != null ? foreslåttAvklaring.getIkkeOppfyltÅrsakKode() : null,
            foreslåttAvklaring != null && foreslåttAvklaring.skalSendeVarsel(),
            etterlysninger.stream().map(this::tilEtterlysningRegelInput).toList(),
            nySøknadsperiode
        );
    }

    private EtterlysningRegelInput tilEtterlysningRegelInput(EtterlysningData etterlysning) {
        var relevans = (etterlysning == etterlysningTilhørendeAvklaring || erVentende(etterlysning)) ? EtterlysningRelevans.BENYTTET : EtterlysningRelevans.IGNORERT;
        var uttalelse = etterlysning.uttalelseData();
        return new EtterlysningRegelInput(
            etterlysning.grunnlagsreferanse(),
            etterlysning.status(),
            uttalelse != null ? uttalelse.harUttalelse() : null,
            relevans
        );
    }

    public RegelEvaluering tilRegelEvaluering() {
        return new RegelEvaluering(utledUtfall());
    }

    public Regelsporing tilRegelsporing() {
        return new Regelsporing(JSON.writeValueAsString(tilRegelInput()), JSON.writeValueAsString(tilRegelEvaluering()));
    }
}
