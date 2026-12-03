package no.nav.ung.ytelse.aktivitetspenger.navkontor.steg.aktivitetsvilkår;

import no.nav.ung.kodeverk.vilkår.Avklaringtype;
import no.nav.ung.sak.behandlingslager.vilkårsavklaring.VilkårPeriodeAvklaringForeslått;
import no.nav.ung.sak.inngangsvilkår.avklaring.ForeslåttVilkårsavklaring;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * En aktivitetsavklaring slik den lagres.
 */
public record AktivitetAvklaring(
    AktivitetVarselInnhold innhold,
    String begrunnelseIkkeVarsel,
    String vurdertAv,
    LocalDateTime vurdertTidspunkt
) implements ForeslåttVilkårsavklaring {

    public boolean erGyldigAvklaring() {
        return !innhold.ikkeOppfyltÅrsak().erÅrsakSomKunGjelderOpphør() || innhold.avklaringtype() == Avklaringtype.OPPHØR;
    }

    @Override
    public VilkårPeriodeAvklaringForeslått tilEntitet(UUID referanse) {
        return AktivitetAvklaringDataMapper.mapTilVilkårPeriodeAvklaring(this, referanse);
    }
}
