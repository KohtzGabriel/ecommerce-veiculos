package br.unitins.tp2.resource;

import static io.restassured.RestAssured.given;
import org.junit.jupiter.api.Test;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class PedidoAdministrativoResourceTest {
    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void administradorPodeConsultar() { given().get("/admin/pedidos").then().statusCode(200); }

    @Test
    @TestSecurity(user = "cliente", roles = "CLIENTE")
    void clienteNaoPodeConsultarTodosOsPedidos() { given().get("/admin/pedidos").then().statusCode(403); }

    @Test
    @TestSecurity(user = "cliente", roles = "CLIENTE")
    void clienteNaoPodeConfirmarPagamentoAdministrativo() {
        given().post("/admin/pedidos/1/confirmar-pagamento-simulado").then().statusCode(403);
    }
}
