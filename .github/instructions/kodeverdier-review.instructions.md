---
applyTo: "**"
excludeAgent: "cloud-agent"
---

# Review av lagrede kodeverdier

Ved fjerning av kodeverdier eller endring av lagringskoder: følg sjekklisten «Lagrede kodeverdier» i `AGENTS.md`. Spor bruken til entiteter og tabeller, særlig via JPA `AttributeConverter` (`@Convert` eller `autoApply = true`), `@Enumerated` og kodeverksoppslag.

Flagg manglende migreringsvurdering i PR-beskrivelsen, også når ingen SQL-filer er endret. Vurderingen skal angi berørte lagringskoder og tabeller/kolonner, og begrunne migrering eller hvorfor den ikke trengs. Flagg også hvis eksisterende eller historiske rader blir uleselige eller får endret betydning uten en migrering eller eksplisitt lesestøtte. Ikke anta at en verdi er ubrukt fordi den ikke lenger skrives.
