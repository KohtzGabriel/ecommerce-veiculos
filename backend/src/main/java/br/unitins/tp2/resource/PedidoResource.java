package br.unitins.tp2.resource;

import java.util.List;
import br.unitins.tp2.dto.AuthResponse;
import br.unitins.tp2.dto.PedidoResponse;
import br.unitins.tp2.exception.AuthenticationException;
import br.unitins.tp2.service.PedidoService;
import br.unitins.tp2.service.SessaoKeycloakAugmentor;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/pedidos")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("CLIENTE")
public class PedidoResource {
    @Inject PedidoService pedidos;
    @Inject SecurityIdentity identity;

    public record ReservaRequest(@NotNull @Positive Long veiculoId) {}
    public record PagamentoRequest(@NotNull String forma) {}

    @POST
    public Response reservar(@NotNull @Valid ReservaRequest request) {
        return Response.status(Response.Status.CREATED).entity(pedidos.reservar(usuarioId(), request.veiculoId())).build();
    }

    @GET
    public List<PedidoResponse> listar() { return pedidos.listar(usuarioId()); }

    @GET @Path("/{id}")
    public PedidoResponse buscar(@PathParam("id") long id) { return pedidos.buscar(usuarioId(), id); }

    @GET @Path("/{id}/nota")
    public br.unitins.tp2.dto.NotaFiscalResponse consultarNota(@PathParam("id") long id) { return pedidos.consultarNota(usuarioId(), id); }

    @POST @Path("/{id}/cancelar")
    public PedidoResponse cancelar(@PathParam("id") long id) { return pedidos.cancelar(usuarioId(), id); }

    @POST @Path("/{id}/pagamento-simulado")
    public PedidoResponse pagar(@PathParam("id") long id, @NotNull @Valid PagamentoRequest request) {
        return pedidos.iniciarPagamentoSimulado(usuarioId(), id, request.forma());
    }

    private long usuarioId() {
        AuthResponse sessao = identity.getAttribute(SessaoKeycloakAugmentor.SESSAO);
        if (sessao == null) throw new AuthenticationException();
        return sessao.id();
    }
}
