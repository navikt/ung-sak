package no.nav.ung.ytelse.aktivitetspenger.formidling.vedtak;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.ung.kodeverk.behandling.BehandlingÅrsakType;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.dokument.DokumentMalType;
import no.nav.ung.sak.behandlingskontroll.FagsakYtelseTypeRef;
import no.nav.ung.sak.behandlingslager.behandling.Behandling;
import no.nav.ung.sak.formidling.vedtak.regler.VedtaksbrevEgenskaper;
import no.nav.ung.sak.formidling.vedtak.regler.strategy.VedtaksbrevInnholdbyggerStrategy;
import no.nav.ung.sak.formidling.vedtak.regler.strategy.VedtaksbrevStrategyResultat;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultat;
import no.nav.ung.sak.formidling.vedtak.resultat.DetaljertResultatTidslinje;
import no.nav.ung.sak.formidling.vedtak.resultat.VedtakEndringSammenligner;
import no.nav.ung.ytelse.aktivitetspenger.formidling.innhold.UendretInnholdBygger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;

/**
 * Brev om uendret vedtak når en revurdering av forutgående medlemskap konkluderer med at vilkåret fortsatt er oppfylt.
 * Forutgående medlemskap mangler vilkårsavklaring, og dekkes derfor ikke av {@link UendretStrategy}.
 * Når vilkårsavklaring støttes, slettes klassen og {@link UendretStrategy} tar over.
 */
@ApplicationScoped
@FagsakYtelseTypeRef(FagsakYtelseType.AKTIVITETSPENGER)
public final class UendretForutgåendeMedlemskapStrategy implements VedtaksbrevInnholdbyggerStrategy {

    private static final Logger LOG = LoggerFactory.getLogger(UendretForutgåendeMedlemskapStrategy.class);

    private UendretInnholdBygger uendretInnholdBygger;
    private VedtakEndringSammenligner vedtakEndringSammenligner;

    public UendretForutgåendeMedlemskapStrategy() {
    }

    @Inject
    public UendretForutgåendeMedlemskapStrategy(UendretInnholdBygger uendretInnholdBygger,
                                                VedtakEndringSammenligner vedtakEndringSammenligner) {
        this.uendretInnholdBygger = uendretInnholdBygger;
        this.vedtakEndringSammenligner = vedtakEndringSammenligner;
    }

    @Override
    public List<VedtaksbrevStrategyResultat> evaluer(Behandling behandling, DetaljertResultatTidslinje resultatTidslinje) {
        var tilVurdering = resultatTidslinje.tilVurdering();
        if (tilVurdering.isEmpty() || !harKunÅrsakEndretForutgåendeMedlemskap(tilVurdering)) {
            return List.of();
        }
        if (tilVurdering.stream().anyMatch(it -> !it.getValue().ikkeVurderteVilkår().isEmpty())) {
            return List.of();
        }
        // Avslag skal alltid bruke mal for avslag/opphør, også når det er likt forrige vedtak.
        if (tilVurdering.stream().anyMatch(it -> it.getValue().erAvslått())) {
            return List.of();
        }

        var endring = vedtakEndringSammenligner.sammenlignMedOriginal(behandling, tilVurdering);
        if (endring.isEmpty()) {
            return List.of();
        }
        if (!endring.get().erUendret()) {
            LOG.info("Hopper over strategi for uendret forutgående medlemskap da vedtaket er endret for behandling {}", behandling.getId());
            return List.of();
        }

        return List.of(new VedtaksbrevStrategyResultat(
            DokumentMalType.INGEN_ENDRING,
            uendretInnholdBygger,
            VedtaksbrevEgenskaper.builder()
                .kanHindre(true)
                .kanOverstyreHindre(true)
                .kanRedigere(true)
                .kanOverstyreRediger(true)
                .build(),
            null,
            "Revurdering av forutgående medlemskap uten endringer"
        ));
    }

    private static boolean harKunÅrsakEndretForutgåendeMedlemskap(LocalDateTimeline<DetaljertResultat> tilVurdering) {
        return tilVurdering.stream()
            .allMatch(it -> it.getValue().behandlingsårsaker().equals(Set.of(BehandlingÅrsakType.ENDRET_FORUTGÅENDE_MEDLEMSKAP)));
    }
}
