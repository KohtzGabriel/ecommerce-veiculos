package br.unitins.tp2.service;

import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;

import br.unitins.tp2.dto.AuthResponse;
import io.quarkus.oidc.IdTokenCredential;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class SessaoKeycloakAugmentor implements SecurityIdentityAugmentor {
    public static final String SESSAO = "springs.auth.sessao";
    public static final String PERFIS_KEYCLOAK = "springs.auth.perfis-keycloak";

    @Inject AuthService auth;

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.getCredential(IdTokenCredential.class) == null
                || !(identity.getPrincipal() instanceof JsonWebToken token)) {
            return Uni.createFrom().item(identity);
        }
        return context.runBlocking(() -> {
            AuthResponse sessao = auth.consultar(token.getSubject(), identity.getRoles()).orElse(null);
            var builder = QuarkusSecurityIdentity.builder()
                    .setPrincipal(identity.getPrincipal())
                    .addCredentials(identity.getCredentials())
                    .addAttributes(identity.getAttributes())
                    .addAttribute(PERFIS_KEYCLOAK, identity.getRoles());
            if (sessao != null) {
                builder.addRoles(sessao.roles()).addAttribute(SESSAO, sessao);
            }
            return builder.build();
        });
    }

    public static Set<String> perfisKeycloak(SecurityIdentity identity) {
        Set<String> perfis = identity.getAttribute(PERFIS_KEYCLOAK);
        return perfis == null ? Set.of() : perfis;
    }
}
