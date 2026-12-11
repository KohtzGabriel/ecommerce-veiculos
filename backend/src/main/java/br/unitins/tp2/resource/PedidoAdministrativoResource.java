package br.unitins.tp2.resource;

import java.util.List;
import br.unitins.tp2.dto.PedidoAdministrativoResponse;
import br.unitins.tp2.service.PedidoService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/admin/pedidos")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMINISTRADOR")
public class PedidoAdministrativoResource {
    @Inject PedidoService pedidos;

    @GET
    public List<PedidoAdministrativoResponse> listar() { return pedidos.listarAdministrativo(); }

    @POST @Path("/{id}/confirmar-pagamento-simulado")
    public br.unitins.tp2.dto.PedidoResponse confirmar(@PathParam("id") long id) {
        return pedidos.confirmarPagamentoSimulado(id);
    }
    @POST @Path("/{id}/tentar-nota")
    public br.unitins.tp2.dto.PedidoResponse tentarNota(@PathParam("id") long id) { return pedidos.tentarNotaManualmente(id); }
}
