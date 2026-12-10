package br.unitins.tp2.exception;

import java.time.OffsetDateTime;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
@ApplicationScoped
public class ServicoIdentidadeIndisponivelExceptionMapper
        implements ExceptionMapper<ServicoIdentidadeIndisponivelException> {
    @ConfigProperty(name = "problem.base-url")
    String baseUrl;
    @Context UriInfo uriInfo;

    @Override
    public Response toResponse(ServicoIdentidadeIndisponivelException exception) {
        var problem = new Problem();
        problem.type = baseUrl + "/errors/identity-unavailable";
        problem.title = "Serviço de identidade indisponível";
        problem.status = Response.Status.SERVICE_UNAVAILABLE.getStatusCode();
        problem.detail = exception.getMessage();
        problem.instance = uriInfo.getRequestUri().getPath();
        problem.timestamp = OffsetDateTime.now();
        return Response.status(problem.status).type("application/problem+json").entity(problem).build();
    }
}
