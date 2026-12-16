package no.nav.ung.ytelse.aktivitetspenger.formidling.innhold;

import io.opentelemetry.instrumentation.annotations.WithSpan;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.behandlingslager.inngangsvilkår.VilkårsvurderingResultat;
import no.nav.ung.sak.formidling.informasjonsbrev.innhold.MarkdownParser;
import no.nav.ung.sak.formidling.innhold.TemplateInnholdResultat;
import no.nav.ung.sak.formidling.innhold.VedtaksbrevInnholdBygger;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultatTidslinje;
import no.nav.ung.sak.inngangsvilkår.avklaring.VilkårsavklaringMedVurdering;
import no.nav.ung.sak.inngangsvilkår.avklaring.VilkårsavklaringOgVurderingTidslinjeUtleder;
import no.nav.ung.ytelse.aktivitetspenger.formidling.dto.UendretDto;

import java.util.Objects;

@Dependent
public class UendretInnholdBygger implements VedtaksbrevInnholdBygger {

    private final VilkårsavklaringOgVurderingTidslinjeUtleder vilkårsavklaringOgVurderingTidslinjeUtleder;

    @Inject
    public UendretInnholdBygger(VilkårsavklaringOgVurderingTidslinjeUtleder vilkårsavklaringOgVurderingTidslinjeUtleder) {
        this.vilkårsavklaringOgVurderingTidslinjeUtleder = vilkårsavklaringOgVurderingTidslinjeUtleder;
    }

    @WithSpan
    @Override
    public TemplateInnholdResultat bygg(Behandling behandling, DetaljertResultatTidslinje tidslinje) {
        var innvilget = tidslinje.totalTidslinje()
            .filterValue(it -> !it.erAvslåttEllerAvkortet())
            .mapValue(_ -> Boolean.TRUE)
            .compress();

        var innvilgetTilVurdering = innvilget.intersection(tidslinje.tilVurdering());
        if (innvilgetTilVurdering.isEmpty()) {
            throw new IllegalStateException("Fant ingen innvilget periode til vurdering for behandlingId: " + behandling.getId());
        }

        // Maksdato er siste dag i den sammenhengende innvilgede perioden, også når den strekker seg forbi periodene til vurdering.
        var maksdato = innvilget
            .intersection(new LocalDateInterval(innvilgetTilVurdering.getMaxLocalDate(), LocalDateInterval.TIDENES_ENDE))
            .segmenter().getFirst()
            .getTom();

        var fritekster = vilkårsavklaringOgVurderingTidslinjeUtleder.utled(behandling.getId())
            .intersection(tidslinje.tilVurdering())
            .stream()
            .flatMap(segment -> segment.getValue().values().stream())
            .filter(VilkårsavklaringMedVurdering::harVilkårsAvklaring)
            .map(VilkårsavklaringMedVurdering::vilkårsvurdering)
            .filter(Objects::nonNull)
            .map(VilkårsvurderingResultat::fritekstVurderingBrev)
            .filter(fritekst -> fritekst != null && !fritekst.isBlank())
            .distinct()
            .toList();

        if (fritekster.size() > 1) {
            throw new IllegalStateException("Vedtaksbrev ved uendret vedtak forventer kun én fritekst fra vilkårsavklaringene (fant "
                + fritekster.size() + "). behandlingId: " + behandling.getId());
        }

        var fritekstBrev = fritekster.isEmpty() ? null : MarkdownParser.markdownTilHtml(fritekster.getFirst());

        return new TemplateInnholdResultat(
            TemplateType.AKTIVITETSPENGER_UENDRET,
            new UendretDto(maksdato, fritekstBrev)
        );
    }
}
