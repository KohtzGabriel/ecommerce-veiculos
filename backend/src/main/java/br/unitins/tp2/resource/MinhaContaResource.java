package br.unitins.tp2.resource;

import br.unitins.tp2.dto.AuthResponse;
import br.unitins.tp2.exception.AuthenticationException;
import br.unitins.tp2.service.MinhaContaService;
import br.unitins.tp2.service.SessaoKeycloakAugmentor;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@Path("/minha-conta") @Produces(MediaType.APPLICATION_JSON) @Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("CLIENTE")
public class MinhaContaResource {
    @Inject MinhaContaService contas;
    @Inject SecurityIdentity identity;
    @GET public MinhaContaService.Conta buscar() { return contas.buscar(usuarioId()); }
    @PUT public MinhaContaService.Conta atualizar(@NotNull @Valid MinhaContaService.AtualizacaoConta entrada) { return contas.atualizar(usuarioId(), entrada); }
    private long usuarioId() {
        AuthResponse sessao = identity.getAttribute(SessaoKeycloakAugmentor.SESSAO);
        if (sessao == null) throw new AuthenticationException();
        return sessao.id();
    }
}
