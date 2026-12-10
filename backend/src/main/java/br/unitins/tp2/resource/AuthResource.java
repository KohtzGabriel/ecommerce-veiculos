package br.unitins.tp2.resource;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.dto.AuthResponse;
import br.unitins.tp2.exception.AuthenticationException;
import br.unitins.tp2.exception.ResourceConflictException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.service.AuthService;
import br.unitins.tp2.service.SessaoKeycloakAugmentor;
import io.quarkus.oidc.OidcSession;
import io.quarkus.oidc.UserInfo;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;

@Path("auth")
public class AuthResource {
    private static final Logger LOG = Logger.getLogger(AuthResource.class);
    private static final TypeReference<Map<String, Object>> PERFIL = new TypeReference<>() {};

    @Inject AuthService auth;
    @Inject SecurityIdentity identity;
    @Inject UserInfo userInfo;
    @Inject OidcSession oidc;
    @Inject ObjectMapper json;

    @GET
    @Path("/login")
    @Authenticated
    public Response login(@QueryParam("area") String area, @QueryParam("returnTo") String retorno) {
        boolean admin = "admin".equals(area);
        String perfil = admin ? "ADMINISTRADOR" : "CLIENTE";
        AuthResponse sessao = identity.getAttribute(SessaoKeycloakAugmentor.SESSAO);
        if (sessao != null && sessao.roles().contains(perfil)) {
            return redirecionar(destino(admin, retorno));
        }
        if (!admin && sessao == null && SessaoKeycloakAugmentor.perfisKeycloak(identity).contains(perfil)) {
            return concluirCadastro(retorno);
        }
        return redirecionar(telaLogin(admin) + "?erro=sem-perfil");
    }

    @GET
    @Path("/cadastro")
    @Authenticated
    public Response cadastro() {
        return concluirCadastro(null);
    }

    @GET
    @Path("/corrigir-cadastro")
    @Authenticated
    public Response corrigirCadastro() {
        return concluirCadastro(null);
    }

    @GET
    @Path("/callback")
    @Authenticated
    public Response callback() {
        // O Quarkus restaura a entrada original somente depois de validar o fluxo OIDC.
        return redirecionar("/loja");
    }

    @GET
    @Path("/me")
    @Authenticated
    public Response me() {
        AuthResponse sessao = identity.getAttribute(SessaoKeycloakAugmentor.SESSAO);
        if (sessao == null) {
            throw new AuthenticationException();
        }
        return Response.ok(sessao).header("Cache-Control", "no-store").build();
    }

    @POST
    @Path("/refresh")
    @Authenticated
    public Response refresh() {
        // O mecanismo OIDC renova os tokens quando necessário, antes de entregar a sessão.
        return me();
    }

    @POST
    @Path("/logout")
    @Authenticated
    public Response logout() {
        // O mecanismo OIDC intercepta esta rota para encerrar as sessões do Quarkus e do Keycloak.
        return redirecionar("/loja");
    }

    @GET
    @Path("/logout-concluido")
    public Response logoutConcluido() {
        return redirecionar("/loja");
    }

    @GET
    @Path("/erro")
    public Response erro(@QueryParam("area") String area) {
        return redirecionar(telaLogin("admin".equals(area)) + "?erro=autenticacao");
    }

    private Response concluirCadastro(String retorno) {
        if (!SessaoKeycloakAugmentor.perfisKeycloak(identity).contains("CLIENTE")) {
            return redirecionar(telaLogin(false) + "?erro=sem-perfil");
        }
        if (identity.hasRole("CLIENTE")) {
            return redirecionar(destino(false, retorno));
        }

        String subject = oidc.getIdToken().getSubject();
        if (!subject.equals(userInfo.getSubject())) {
            throw new AuthenticationException();
        }
        try {
            auth.concluirCadastro(subject, json.readValue(userInfo.getUserInfoString(), PERFIL));
            return redirecionar(destino(false, retorno));
        } catch (ValidationException | ResourceConflictException e) {
            // A sessão do Keycloak permanece ativa para corrigir a mesma conta.
            oidc.logout().await().atMost(Duration.ofSeconds(5));
            return redirecionar(telaLogin(false) + "?erro=cadastro-dados");
        } catch (PersistenceException | com.fasterxml.jackson.core.JsonProcessingException e) {
            LOG.warn("Não foi possível concluir o cadastro da loja. A operação pode ser repetida.");
            return redirecionar(telaLogin(false) + "?erro=cadastro");
        }
    }

    private static String telaLogin(boolean admin) {
        return admin ? "/admin/login" : "/cliente/login";
    }

    private static String destino(boolean admin, String retorno) {
        String fallback = admin ? "/admin/home" : "/loja";
        if (retorno == null) {
            return fallback;
        }
        try {
            URI uri = URI.create(retorno);
            String caminho = uri.getPath();
            String area = admin ? "/admin" : "/loja";
            if (!uri.isAbsolute() && uri.getRawAuthority() == null && caminho != null
                    && (caminho.equals(area) || caminho.startsWith(area + "/")
                        || (!admin && (caminho.equals("/minha-conta") || caminho.equals("/meus-pedidos") || caminho.startsWith("/meus-pedidos/"))))
                    && !caminho.equals(telaLogin(admin))
                    && caminho.equals(URI.create(caminho).normalize().getPath())
                    && caminho.chars().noneMatch(Character::isISOControl)) {
                return retorno;
            }
        } catch (IllegalArgumentException ignored) {
            // Destinos inválidos voltam à página inicial da área.
        }
        return fallback;
    }

    private static Response redirecionar(String destino) {
        return Response.seeOther(URI.create(destino)).header("Cache-Control", "no-store").build();
    }
}
