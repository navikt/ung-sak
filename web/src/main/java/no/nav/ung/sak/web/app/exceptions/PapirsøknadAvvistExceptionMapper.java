package no.nav.ung.sak.web.app.exceptions;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import no.nav.ung.sak.kontrakt.FeilDto;
import no.nav.ung.ytelse.aktivitetspenger.papirsøknad.PapirsøknadAvvistException;

public class PapirsøknadAvvistExceptionMapper implements ExceptionMapper<PapirsøknadAvvistException> {

    @Override
    public Response toResponse(PapirsøknadAvvistException exception) {
        Response.Status status = switch (exception.getÅrsak()) {
            case UGYLDIG -> Response.Status.BAD_REQUEST;
            case KONFLIKT -> Response.Status.CONFLICT;
            case REGISTRERING_FEILET -> Response.Status.INTERNAL_SERVER_ERROR;
            case IKKE_TILGJENGELIG -> Response.Status.NOT_FOUND;
        };
        return Response.status(status)
            .entity(new FeilDto(exception.getMessage()))
            .type(MediaType.APPLICATION_JSON)
            .build();
    }
}
