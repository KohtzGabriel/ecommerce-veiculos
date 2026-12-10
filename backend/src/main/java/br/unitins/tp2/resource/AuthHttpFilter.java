package br.unitins.tp2.resource;

import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.quarkus.arc.Unremovable;
import io.quarkus.oidc.JavaScriptRequestChecker;
import io.quarkus.oidc.OidcRedirectFilter;
import io.quarkus.oidc.Redirect;
import io.quarkus.vertx.http.runtime.filters.Filters;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.vertx.core.http.HttpMethod;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

@ApplicationScoped
@Unremovable
@Redirect(Redirect.Location.OIDC_AUTHORIZATION)
public class AuthHttpFilter implements JavaScriptRequestChecker, OidcRedirectFilter {
    private static final Set<String> NAVEGACAO = Set.of(
            "/auth/login", "/auth/cadastro", "/auth/callback", "/auth/corrigir-cadastro");

    @ConfigProperty(name = "springs.auth.frontend-origin")
    String frontendOrigin;

    @Override
    public boolean isJavaScriptRequest(RoutingContext context) {
        return !NAVEGACAO.contains(context.normalizedPath());
    }

    @Override
    public ChallengeData getChallenge(RoutingContext context) {
        return new ChallengeData(401, "WWW-Authenticate", "OIDC");
    }

    @Override
    public void filter(OidcRedirectContext context) {
        switch (context.routingContext().normalizedPath()) {
            case "/auth/cadastro" -> context.additionalQueryParams().add("prompt", "create");
            case "/auth/corrigir-cadastro" -> context.additionalQueryParams().add("kc_action", "UPDATE_PROFILE");
            default -> { }
        }
    }

    void register(@Observes Filters filters) {
        filters.register(this::validarOrigem, 3000);
    }

    private void validarOrigem(RoutingContext context) {
        HttpMethod metodo = context.request().method();
        String caminho = context.normalizedPath();
        if ("/auth/logout".equals(caminho) && metodo != HttpMethod.POST && metodo != HttpMethod.OPTIONS) {
            context.response().setStatusCode(405).putHeader("Allow", "POST").end();
            return;
        }
        if (NAVEGACAO.contains(caminho) && metodo != HttpMethod.GET && metodo != HttpMethod.OPTIONS) {
            context.response().setStatusCode(405).putHeader("Allow", "GET").end();
            return;
        }
        if (metodo != HttpMethod.GET && metodo != HttpMethod.HEAD && metodo != HttpMethod.OPTIONS) {
            String origem = context.request().getHeader("Origin");
            String origemApi = context.request().scheme() + "://" + context.request().authority();
            String localDaPagina = context.request().getHeader("Sec-Fetch-Site");
            if ("cross-site".equals(localDaPagina)
                    || (origem != null && !origem.equals(frontendOrigin) && !origem.equals(origemApi))
                    || (origem == null && "same-site".equals(localDaPagina))) {
                context.response().setStatusCode(403).end();
                return;
            }
        }
        context.next();
    }
}
