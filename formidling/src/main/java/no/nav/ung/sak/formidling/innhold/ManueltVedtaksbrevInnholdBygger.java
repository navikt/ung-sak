package no.nav.ung.sak.formidling.innhold;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import no.nav.ung.kodeverk.behandling.FagsakYtelseType;
import no.nav.ung.kodeverk.formidling.TemplateType;
import no.nav.ung.sak.formidling.template.dto.ManuellVedtaksbrevDto;

@Dependent
/**
 * Bruker for alle redigerte vedtaksbrev
 */
public class ManueltVedtaksbrevInnholdBygger {

    @Inject
    public ManueltVedtaksbrevInnholdBygger() {
    }

    public TemplateInnholdResultat bygg(FagsakYtelseType ytelseType, String brevHtml) {
        ManueltVedtaksbrevValidator.valider(brevHtml);

        var templateType = switch (ytelseType) {
            case UNGDOMSYTELSE -> TemplateType.MANUELT_VEDTAKSBREV;
            case AKTIVITETSPENGER -> TemplateType.AKTIVITETSPENGER_MANUELT_VEDTAKSBREV;
            default -> throw new IllegalArgumentException("Støtter ikke manuelt vedtaksbrev for " + ytelseType);
        };

        return new TemplateInnholdResultat(
            templateType,
            new ManuellVedtaksbrevDto(brevHtml)
        );
    }


}
