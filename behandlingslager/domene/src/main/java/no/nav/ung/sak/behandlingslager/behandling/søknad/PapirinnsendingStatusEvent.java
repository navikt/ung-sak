package no.nav.ung.sak.behandlingslager.behandling.søknad;

import no.nav.ung.sak.kontrakt.søknad.aktivitetspenger.UngSakPapirinnsendingEventDto;

public record PapirinnsendingStatusEvent(AktivitetspengerPapirsøknad registrering,
                                         UngSakPapirinnsendingEventDto.Hendelse hendelse) {
}
