package no.nav.ung.sak.behandlingslager.behandling.merknad;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import no.nav.ung.kodeverk.produksjonsstyring.MerknadType;

@Converter(autoApply = true)
public class MerknadTypeKodeConverter implements AttributeConverter<MerknadType, String> {
    @Override
    public String convertToDatabaseColumn(MerknadType attribute) {
        return attribute == null ? null : attribute.getKode();
    }

    @Override
    public MerknadType convertToEntityAttribute(String dbData) {
        return dbData == null ? null : MerknadType.fraKode(dbData);
    }
}
