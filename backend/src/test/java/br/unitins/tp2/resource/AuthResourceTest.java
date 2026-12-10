package br.unitins.tp2.resource;

import static io.restassured.RestAssured.given;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AuthResourceTest {

    @Test
    void sessaoSemAutenticacaoRetorna401() {
        given().get("/auth/me").then().statusCode(401);
    }

    @Test
    void apiNaoAceitaSenhasNoEndpointDeLogin() {
        given().contentType("application/json").body("{}")
                .post("/auth/login").then().statusCode(405);
    }

    @Test
    void logoutExigePost() {
        given().get("/auth/logout").then().statusCode(405);
    }

    @Test
    void logoutRejeitaOrigemExterna() {
        given().header("Origin", "https://externo.example")
                .post("/auth/logout").then().statusCode(403);
    }
}
