package no.nav.ung.ytelse.aktivitetspenger.formidling.dto;

import no.nav.ung.sak.formidling.innhold.TemplateInnholdDto;

public record AvslagInngangsvilkårDto(
    AvslåttBosted bosted,
    AvslåttBistand bistand,
    AvslåttAktivitet aktivitet,
    AvslåttAndreLivsoppholdsytelser andreLivsoppholdsytelser,
    AvslåttMedlemskap medlemskap
) implements TemplateInnholdDto { }
