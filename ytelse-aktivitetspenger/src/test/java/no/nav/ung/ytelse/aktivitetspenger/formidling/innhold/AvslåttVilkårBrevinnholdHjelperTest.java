package no.nav.ung.ytelse.aktivitetspenger.formidling.innhold;

import no.nav.ung.kodeverk.vilkår.AktivitetsvilkåretIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.AndreLivsoppholdsytelserIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.BistandsvilkårIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.BostedsvilkårIkkeOppfyltÅrsak;
import no.nav.ung.kodeverk.vilkår.IkkeOppfyltDetaljertÅrsak;
import no.nav.ung.kodeverk.vilkår.VilkårType;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.AndreLivsoppholdsytelserVurderingResultat;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.GenereltVilkårsvurderingResultat;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.VilkårsvurderingResultat;
import no.nav.ung.sak.typer.Periode;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAktivitet.Aktivitetsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAndreLivsoppholdsytelser;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttAndreLivsoppholdsytelser.Livsoppholdsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBistand.Bistandsårsak;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.AvslåttBosted.Bostedsårsak;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvslåttVilkårBrevinnholdHjelperTest {

    private static final String FRITEKST = "Saksbehandlers begrunnelse.";
    private static final Periode PERIODE = new Periode(LocalDate.of(2025, 8, 1), LocalDate.of(2025, 8, 31));

    // AVKORTET er kun et teknisk avslag, som ikke brevet skal begrunne, og UDEFINERT er ingen årsak. IKKE_14A_VEDTAK skal utgå
    private static final Set<String> IKKE_I_BREVET = Set.of("AVKORTET", "UDEFINERT", "IKKE_14A_VEDTAK");

    @DisplayName("Hver bostedsårsak i kodeverket oversettes til sin egen årsak i brevet")
    @Test
    void bostedsårsakerOversettesEntydig() {
        var brevårsaker = oversett(BostedsvilkårIkkeOppfyltÅrsak.class, VilkårType.BOSTEDSVILKÅR,
            vurdering -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttBosted(new AvslåttVurdering(vurdering, PERIODE)).årsak());

        assertThat(brevårsaker).doesNotHaveDuplicates().containsExactlyInAnyOrder(Bostedsårsak.values());
    }

    @DisplayName("Hver bistandsårsak i kodeverket oversettes til sin egen årsak i brevet")
    @Test
    void bistandsårsakerOversettesEntydig() {
        var brevårsaker = oversett(BistandsvilkårIkkeOppfyltÅrsak.class, VilkårType.BISTANDSVILKÅR,
            vurdering -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttBistand(new AvslåttVurdering(vurdering, PERIODE)).årsak());

        assertThat(brevårsaker).doesNotHaveDuplicates().containsExactlyInAnyOrder(Bistandsårsak.values());
    }

    @DisplayName("Hver aktivitetsårsak i kodeverket oversettes til sin egen årsak i brevet")
    @Test
    void aktivitetsårsakerOversettesEntydig() {
        var brevårsaker = oversett(AktivitetsvilkåretIkkeOppfyltÅrsak.class, VilkårType.AKTIVITETSVILKÅR,
            vurdering -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttAktivitet(new AvslåttVurdering(vurdering, PERIODE)).årsak());

        assertThat(brevårsaker).doesNotHaveDuplicates().containsExactlyInAnyOrder(Aktivitetsårsak.values());
    }

    @DisplayName("Hver livsoppholdsårsak i kodeverket oversettes til sin egen årsak i brevet")
    @Test
    void livsoppholdsårsakerOversettesEntydig() {
        var brevårsaker = oversett(AndreLivsoppholdsytelserIkkeOppfyltÅrsak.class, VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR,
            vurdering -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttPgaAndreLivsoppholdsytelser(new AvslåttVurdering(vurdering, PERIODE)).årsak());

        assertThat(brevårsaker).doesNotHaveDuplicates().containsExactlyInAnyOrder(Livsoppholdsårsak.values());
    }

    @DisplayName("Alle livsoppholdsårsaker navngir ytelsen i brevet")
    @Test
    void livsoppholdsårsakerNavngirYtelsen() {
        for (var årsak : Livsoppholdsårsak.values()) {
            assertThat(AvslåttAndreLivsoppholdsytelser.av(årsak, FRITEKST, PERIODE).ytelseNavn()).isNotBlank();
        }
    }

    @DisplayName("Fritekst følger med standardårsaken, den erstatter den ikke")
    @Test
    void fritekstKommerITilleggTilStandardårsaken() {
        var livsopphold = AvslåttVilkårBrevinnholdHjelper.lagAvslåttPgaAndreLivsoppholdsytelser(
            new AvslåttVurdering(vurdering(VilkårType.ANDRE_LIVSOPPHOLDSYTELSER_VILKÅR, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_DAGPENGER, FRITEKST), PERIODE));

        assertThat(livsopphold.årsak()).isEqualTo(Livsoppholdsårsak.MOTTAR_DAGPENGER);
        assertThat(livsopphold.ytelseNavn()).isEqualTo("dagpenger");
        assertThat(livsopphold.fritekstBrev()).isEqualTo("<p>" + FRITEKST + "</p>\n");
        assertThat(livsopphold.periode()).isEqualTo(PERIODE);
    }

    @DisplayName("Fritekst i brev støtter enkel markdown-formatering")
    @Test
    void fritekstStøtterMarkdown() {
        var bosted = AvslåttVilkårBrevinnholdHjelper.lagAvslåttBosted(
            new AvslåttVurdering(vurdering(
                VilkårType.BOSTEDSVILKÅR,
                BostedsvilkårIkkeOppfyltÅrsak.ANNET,
                "**Viktig:**\n\n- første grunn\n- andre grunn"
            ), PERIODE));

        assertThat(bosted.fritekstBrev())
            .contains("<strong>Viktig:</strong>")
            .contains("<ul>")
            .contains("<li>første grunn</li>");
    }

    @DisplayName("Ytelsenavn fra vurderingen brukes ved MOTTAR_ANNEN_YTELSE, ellers standardteksten")
    @Test
    void ytelseNavnFraVurderingBrukesVedAnnenYtelse() {
        var medNavn = AvslåttVilkårBrevinnholdHjelper.lagAvslåttPgaAndreLivsoppholdsytelser(
            new AvslåttVurdering(livsoppholdVurdering("sosialhjelp"), PERIODE));
        var utenNavn = AvslåttVilkårBrevinnholdHjelper.lagAvslåttPgaAndreLivsoppholdsytelser(
            new AvslåttVurdering(livsoppholdVurdering(null), PERIODE));

        assertThat(medNavn.ytelseNavn()).isEqualTo("sosialhjelp");
        assertThat(utenNavn.ytelseNavn()).isEqualTo("en annen livsoppholdsytelse");
    }

    @DisplayName("Årsak som ikke krever fritekst kan stå uten")
    @Test
    void fritekstErValgfriNårÅrsakenIkkeKreverDen() {
        var bosted = AvslåttVilkårBrevinnholdHjelper.lagAvslåttBosted(
            new AvslåttVurdering(vurdering(VilkårType.BOSTEDSVILKÅR, BostedsvilkårIkkeOppfyltÅrsak.IKKE_BOSATTADRESSE_I_TRONDHEIM, null), PERIODE));

        assertThat(bosted.årsak()).isEqualTo(Bostedsårsak.YTELSE_IKKE_TILGJENGELIG_PÅ_BOSTED);
        assertThat(bosted.fritekstBrev()).isNull();
        assertThat(bosted.periode()).isEqualTo(PERIODE);
    }

    @DisplayName("Årsak som krever fritekst feiler uten")
    @Test
    void fritekstErPåkrevdNårÅrsakenKreverDen() {
        var vurdering = vurdering(VilkårType.BISTANDSVILKÅR, BistandsvilkårIkkeOppfyltÅrsak.ANNET, null);

        assertThatThrownBy(() -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttBistand(new AvslåttVurdering(vurdering, PERIODE)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("ANNET");
    }

    @DisplayName("Årsak fra et annet vilkår feiler")
    @Test
    void årsakFraFeilVilkårFeiler() {
        var vurdering = vurdering(VilkårType.BOSTEDSVILKÅR, BistandsvilkårIkkeOppfyltÅrsak.KOMMET_I_ARBEID, FRITEKST);

        assertThatThrownBy(() -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttBosted(new AvslåttVurdering(vurdering, PERIODE)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Ukjent ikkeOppfyltÅrsak");
    }

    @DisplayName("AVKORTET og UDEFINERT skal være filtrert bort før brevet bygges")
    @Test
    void årsakUtenBrevtekstFeiler() {
        var avkortet = vurdering(VilkårType.BOSTEDSVILKÅR, BostedsvilkårIkkeOppfyltÅrsak.AVKORTET, FRITEKST);

        assertThatThrownBy(() -> AvslåttVilkårBrevinnholdHjelper.lagAvslåttBosted(new AvslåttVurdering(avkortet, PERIODE)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("AVKORTET");
    }

    private static <K extends Enum<K> & IkkeOppfyltDetaljertÅrsak, B> List<B> oversett(Class<K> kodeverk,
                                                                                      VilkårType vilkårType,
                                                                                      Function<VilkårsvurderingResultat, B> tilBrevårsak) {
        return Arrays.stream(kodeverk.getEnumConstants())
            .filter(årsak -> !IKKE_I_BREVET.contains(årsak.name()))
            .map(årsak -> tilBrevårsak.apply(vurdering(vilkårType, årsak, FRITEKST)))
            .toList();
    }

    private static VilkårsvurderingResultat vurdering(VilkårType vilkårType, IkkeOppfyltDetaljertÅrsak årsak, String fritekstBrev) {
        return new GenereltVilkårsvurderingResultat(vilkårType, false, årsak, true, "begrunnelse", fritekstBrev, "Z123456", null);
    }

    private static VilkårsvurderingResultat livsoppholdVurdering(String ytelseNavn) {
        return new AndreLivsoppholdsytelserVurderingResultat(false, AndreLivsoppholdsytelserIkkeOppfyltÅrsak.MOTTAR_ANNEN_YTELSE, true, "begrunnelse", null, ytelseNavn, "Z123456", null);
    }
}
