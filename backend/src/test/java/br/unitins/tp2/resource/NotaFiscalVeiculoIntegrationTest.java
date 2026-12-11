package br.unitins.tp2.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import br.unitins.tp2.model.Veiculo;
import br.unitins.tp2.model.StatusVeiculo;

@QuarkusTest
class NotaFiscalVeiculoIntegrationTest {
    @Inject EntityManager entityManager;

    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void notaDeEntradaContinuaAceitandoSeriePedido() {
        String sufixo = UUID.randomUUID().toString();
        int id = inserirEntrada(sufixo, criarFornecedor(sufixo), criarMarca(sufixo), "PEDIDO");
        given().get("/admin/notas-fiscais/{id}", id).then().statusCode(200).body("serie", equalTo("PEDIDO"));
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void reservaImpedeNotaDeSaidaEExclusaoDaEntrada() {
        String sufixo = UUID.randomUUID().toString();
        int marcaId = criarMarca(sufixo);
        int fornecedorId = criarFornecedor(sufixo);
        int notaEntrada = inserirEntrada(sufixo, fornecedorId, marcaId);
        int veiculoId = given().queryParam("modelo", "Modelo-" + sufixo)
                .get("/admin/veiculos").then().statusCode(200).extract().path("[0].id");
        int clienteId = criarCliente(sufixo);
        QuarkusTransaction.requiringNew().run(() ->
                entityManager.find(Veiculo.class, (long) veiculoId).setStatus(StatusVeiculo.RESERVADO));

        given().contentType("application/json").body("""
                {"numero":"SR-%s","serie":"1","dataEmissao":"2026-01-15","entrada":false,
                 "clienteId":%d,"itens":[{"produtoId":%d,"quantidade":1,"valorUnitario":12000.00}]}
                """.formatted(sufixo, clienteId, veiculoId))
                .post("/admin/notas-fiscais").then().statusCode(409);
        given().delete("/admin/notas-fiscais/{id}", notaEntrada).then().statusCode(409);
        given().get("/admin/veiculos/{id}", veiculoId).then().statusCode(200)
                .body("status", equalTo("RESERVADO"));
    }
    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void alteraSomentePrecoDeVenda() {
        String sufixo = UUID.randomUUID().toString();
        inserirEntrada(sufixo, criarFornecedor(sufixo), criarMarca(sufixo));
        int id = given().queryParam("modelo", "Modelo-" + sufixo).get("/admin/veiculos")
                .then().statusCode(200).extract().path("[0].id");
        var antes = given().get("/admin/veiculos/{id}", id).then().extract().jsonPath().getMap("");
        given().contentType("application/json").body("{\"valorVenda\":13500.50}")
                .put("/admin/veiculos/{id}", id).then().statusCode(200);
        var depois = given().get("/admin/veiculos/{id}", id).then().extract().jsonPath().getMap("");
        org.junit.jupiter.api.Assertions.assertEquals(13500.5f, depois.remove("valorVenda"));
        antes.remove("valorVenda");
        org.junit.jupiter.api.Assertions.assertEquals(antes, depois);
        for (String body : new String[]{"{}", "{\"valorVenda\":-1}", "{\"valorVenda\":1.234}"}) {
            given().contentType("application/json").body(body).put("/admin/veiculos/{id}", id).then().statusCode(400);
        }
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void entradaCadastraCarroSaidaVendeEExclusoesRevertemEstoque() {
        String sufixo = UUID.randomUUID().toString();
        int marcaId = criarMarca(sufixo);
        int fornecedorId = criarFornecedor(sufixo);
        int notaEntrada = inserirEntrada(sufixo, fornecedorId, marcaId);
        int veiculoId = given().queryParam("modelo", "Modelo-" + sufixo)
                .get("/admin/veiculos").then().statusCode(200)
                .body("size()", equalTo(1)).extract().path("[0].id");

        int clienteId = criarCliente(sufixo);
        int notaSaida = given().contentType("application/json").body("""
                {"numero":"S-%s","serie":"1","dataEmissao":"2026-01-15","entrada":false,
                 "clienteId":%d,"itens":[{"produtoId":%d,"quantidade":1,"valorUnitario":12000.00}]}
                """.formatted(sufixo, clienteId, veiculoId))
                .post("/admin/notas-fiscais").then().statusCode(201).extract().path("id");
        given().get("/admin/veiculos/{id}", veiculoId).then().statusCode(200).body("status", equalTo("VENDIDO"));

        given().get("/admin/notas-fiscais").then().statusCode(200)
                .body("id", hasItems(notaEntrada, notaSaida));

        given().contentType("application/json").body("""
                {"numero":"S2-%s","serie":"1","dataEmissao":"2026-01-15","entrada":false,
                 "clienteId":%d,"itens":[{"produtoId":%d,"quantidade":1,"valorUnitario":12000.00}]}
                """.formatted(sufixo, clienteId, veiculoId))
                .post("/admin/notas-fiscais").then().statusCode(409);

        given().delete("/admin/notas-fiscais/{id}", notaSaida).then().statusCode(204);
        given().get("/admin/veiculos/{id}", veiculoId).then().statusCode(200).body("status", equalTo("DISPONIVEL"));
        given().delete("/admin/notas-fiscais/{id}", notaEntrada).then().statusCode(204);
        given().get("/admin/veiculos/{id}", veiculoId).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMINISTRADOR")
    void naoRemoveNotaDeEntradaQuandoCarroJaFoiVendido() {
        String sufixo = UUID.randomUUID().toString();
        int marcaId = criarMarca(sufixo);
        int fornecedorId = criarFornecedor(sufixo);
        int notaEntrada = inserirEntrada(sufixo, fornecedorId, marcaId);
        int veiculoId = given().queryParam("modelo", "Modelo-" + sufixo)
                .get("/admin/veiculos").then().statusCode(200).extract().path("[0].id");
        int clienteId = criarCliente(sufixo);
        given().contentType("application/json").body("""
                {"numero":"SV-%s","serie":"1","dataEmissao":"2026-01-15","entrada":false,
                 "clienteId":%d,"itens":[{"produtoId":%d,"quantidade":1,"valorUnitario":12000.00}]}
                """.formatted(sufixo, clienteId, veiculoId))
                .post("/admin/notas-fiscais").then().statusCode(201);

        given().delete("/admin/notas-fiscais/{id}", notaEntrada).then().statusCode(409);
        given().get("/admin/veiculos/{id}", veiculoId).then().statusCode(200).body("status", equalTo("VENDIDO"));
        given().get("/admin/notas-fiscais/{id}", notaEntrada).then().statusCode(200);
    }

    private int criarMarca(String sufixo) {
        return given().contentType("application/json").body("""
                {"nome":"Marca-%s"}
                """.formatted(sufixo)).post("/admin/marcas").then().statusCode(201).extract().path("id");
    }

    private int criarFornecedor(String sufixo) {
        int pessoaId = given().contentType("application/json").body("""
                {"tipoPessoa":"JURIDICA","nome":"Fornecedor %s","email":"forn-%s@example.com",
                 "cnpj":"%s","razaoSocial":"Fornecedor %s Ltda"}
                """.formatted(sufixo, sufixo, cnpj(), sufixo))
                .post("/admin/pessoas").then().statusCode(201).extract().path("id");
        return given().contentType("application/json").body("""
                {"pessoaJuridicaId":%d,"ativo":true}
                """.formatted(pessoaId)).post("/admin/fornecedores").then().statusCode(201).extract().path("id");
    }

    private int criarCliente(String sufixo) {
        int pessoaId = given().contentType("application/json").body("""
                {"tipoPessoa":"FISICA","nome":"Cliente %s","email":"cli-%s@example.com",
                 "cpf":"%s","dataNascimento":"1990-01-01"}
                """.formatted(sufixo, sufixo, cpf())).post("/admin/pessoas").then().statusCode(201).extract().path("id");
        return given().contentType("application/json").body("""
                {"pessoaId":%d,"ativo":true}
                """.formatted(pessoaId)).post("/admin/clientes").then().statusCode(201).extract().path("id");
    }

    private int inserirEntrada(String sufixo, int fornecedorId, int marcaId) {
        return inserirEntrada(sufixo, fornecedorId, marcaId, "1");
    }

    private int inserirEntrada(String sufixo, int fornecedorId, int marcaId, String serie) {
        return given().contentType("application/json").body("""
                {"numero":"E-%s","serie":"%s","dataEmissao":"2026-01-15","entrada":true,
                 "fornecedorId":%d,"itens":[{"quantidade":1,"valorUnitario":12000.00,
                 "veiculoNovo":{"descricao":"Veículo %s","valorCusto":10000.00,"valorVenda":12000.00,
                 "modelo":"Modelo-%s","anoFabricacao":2025,"anoModelo":2026,"cor":"Prata",
                 "chassi":"%s","quilometragem":0,"marcaId":%d}}]}
                """.formatted(sufixo, serie, fornecedorId, sufixo, sufixo,
                        UUID.randomUUID().toString().replace("-", "").substring(0, 17).toUpperCase(), marcaId))
                .post("/admin/notas-fiscais").then().statusCode(201).extract().path("id");
    }

    private String cpf() { return String.format("%011d", Math.abs(UUID.randomUUID().getMostSignificantBits()) % 100000000000L); }
    private String cnpj() { return String.format("%014d", Math.abs(UUID.randomUUID().getMostSignificantBits()) % 100000000000000L); }
}
