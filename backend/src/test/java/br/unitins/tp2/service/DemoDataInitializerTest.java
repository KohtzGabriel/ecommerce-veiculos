package br.unitins.tp2.service;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
@TestProfile(DemoDataInitializerTest.DemoProfile.class)
class DemoDataInitializerTest {
    @Inject DemoDataInitializer initializer;
    @Inject EntityManager entityManager;
    @Inject UsuarioRepository usuarios;

    @Test
    void inicializaContaDeAdministracaoECatalogoSemDuplicarAoExecutarNovamente() {
        given().get("/catalogo/veiculos").then().statusCode(200).body("$", hasSize(3));

        initializer.seedIfNeeded();

        assertEquals(3L, entityManager.createQuery("select count(v) from Veiculo v", Long.class).getSingleResult());
        assertEquals(2L, entityManager.createQuery("select count(u) from Usuario u", Long.class).getSingleResult());
        assertEquals(1L, entityManager.createQuery("select count(c) from Cliente c", Long.class).getSingleResult());
        assertEquals(1L, entityManager.createQuery("select count(f) from Fornecedor f", Long.class).getSingleResult());
        assertEquals(3L, entityManager.createQuery("select count(m) from Marca m", Long.class).getSingleResult());
        assertEquals(1L, entityManager.createQuery("select count(a) from Adicional a", Long.class).getSingleResult());
        assertEquals("demo-ADMINISTRADOR",
                usuarios.findByLogin(DemoDataInitializer.ADMIN_LOGIN).getKeycloakId());
    }

    @Test
    void vinculaContaDeDemonstracaoAoPerfilCliente() {
        var cliente = usuarios.findByLogin(DemoDataInitializer.CLIENT_LOGIN);
        assertEquals("demo-CLIENTE", cliente.getKeycloakId());
        assertEquals(Set.of(Perfil.CLIENTE), cliente.getPerfis());
    }

    public static class DemoProfile implements QuarkusTestProfile {
        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(IdentidadesDeDemonstracao.class);
        }

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "app.demo-data.enabled", "true",
                    "quarkus.datasource.jdbc.url", "jdbc:h2:mem:demoSeedTest;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
                    "quarkus.hibernate-orm.schema-management.strategy", "update",
                    "quarkus.hibernate-orm.sql-load-script", "no-file");
        }
    }

    @Alternative
    @ApplicationScoped
    public static class IdentidadesDeDemonstracao extends KeycloakUsuariosService {
        @Override
        public Optional<String> buscarPorLogin(String login) {
            return Optional.empty();
        }

        @Override
        public String criar(String login, String nome, String senha, Set<Perfil> perfis) {
            return "demo-" + perfis.iterator().next().name();
        }
    }
}
