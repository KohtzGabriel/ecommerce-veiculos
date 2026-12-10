package br.unitins.tp2.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.exception.ResourceConflictException;
import br.unitins.tp2.exception.ServicoIdentidadeIndisponivelException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Perfil;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class KeycloakUsuariosService {

    private static final Logger LOG = Logger.getLogger(KeycloakUsuariosService.class);
    private static final Duration LIMITE = Duration.ofSeconds(8);
    private static final String GRUPO_CADASTRO_PUBLICO = "/clientes-springs";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(LIMITE).build();

    @Inject ObjectMapper json;
    @ConfigProperty(name = "springs.keycloak.url", defaultValue = "http://localhost:8180")
    String url;
    @ConfigProperty(name = "springs.keycloak.realm", defaultValue = "springs")
    String realm;
    @ConfigProperty(name = "springs.keycloak.admin-client-id", defaultValue = "springs-admin")
    String clientId;
    @ConfigProperty(name = "springs.keycloak.admin-client-secret")
    Optional<String> clientSecret;

    public String criar(String login, String nome, String senha, Set<Perfil> perfis) {
        String token = autenticar();
        String[] partesNome = nome.strip().split("\\s+", 2);
        var resposta = enviar("POST", "/users", token, Map.of(
                "username", login,
                "email", login,
                "firstName", partesNome[0],
                "lastName", partesNome.length == 2 ? partesNome[1] : partesNome[0],
                "enabled", false,
                "credentials", List.of(credencial(senha))));
        if (resposta.statusCode() == 409) {
            throw new ResourceConflictException("Já existe uma conta com esse e-mail.");
        }
        if (resposta.statusCode() == 400) {
            throw ValidationException.of("senha", "Verifique os requisitos da senha e os dados da conta.");
        }
        exigirStatus(resposta, 201);

        String id = resposta.headers().firstValue("Location").map(URI::create).map(URI::getPath)
                .map(path -> path.substring(path.lastIndexOf('/') + 1))
                .filter(valor -> !valor.isBlank())
                .orElseGet(() -> buscarPorLogin(login, token).orElseThrow(ServicoIdentidadeIndisponivelException::new));
        try {
            sincronizarPerfis(id, perfis, token);
            habilitar(id, true, token);
            return id;
        } catch (RuntimeException e) {
            try {
                excluir(id, token);
            } catch (RuntimeException ignorada) {
                LOG.warn("Não foi possível limpar uma conta recém-criada após falha de provisionamento.");
            }
            throw e;
        }
    }

    public Optional<String> buscarPorLogin(String login) {
        return buscarPorLogin(login, autenticar());
    }

    private Optional<String> buscarPorLogin(String login, String token) {
        var resposta = ler(enviar("GET", "/users?username=" + codificar(login) + "&exact=true", token, null));
        for (JsonNode usuario : resposta) {
            if (login.equalsIgnoreCase(usuario.path("username").asText())
                    && login.equalsIgnoreCase(usuario.path("email").asText())) {
                return Optional.of(usuario.path("id").asText()).filter(id -> !id.isBlank());
            }
        }
        return Optional.empty();
    }

    public void atualizar(String id, boolean ativo, Set<Perfil> perfis, String senha) {
        String token = autenticar();
        var caminho = caminhoUsuario(id);
        boolean estavaAtivo = ler(enviar("GET", caminho, token, null)).path("enabled").asBoolean();
        Set<Perfil> perfisAnteriores = perfisDiretos(id, token).keySet();
        boolean estavaNoGrupo = grupoCadastro(id, token).isPresent();
        try {
            sincronizarPerfis(id, perfis, token);
            habilitar(id, ativo, token);
            if (senha != null) {
                var resposta = enviar("PUT", caminho + "/reset-password", token, credencial(senha));
                if (resposta.statusCode() == 400) {
                    throw ValidationException.of("senha", "A senha não atende à política do Keycloak.");
                }
                exigirStatus(resposta, 204);
            }
        } catch (RuntimeException e) {
            try {
                sincronizarPerfis(id, perfisAnteriores, token);
                if (estavaNoGrupo && grupoCadastro(id, token).isEmpty()) {
                    restaurarGrupoCadastro(id, token);
                }
                habilitar(id, estavaAtivo, token);
            } catch (RuntimeException ignorada) {
                LOG.warn("Não foi possível restaurar a configuração anterior de uma conta.");
            }
            throw e;
        }
    }

    public void excluir(String id) {
        excluir(id, autenticar());
    }

    private void excluir(String id, String token) {
        var resposta = enviar("DELETE", caminhoUsuario(id), token, null);
        if (resposta.statusCode() != 404) {
            exigirStatus(resposta, 204);
        }
    }

    private void sincronizarPerfis(String id, Set<Perfil> desejados, String token) {
        var caminho = caminhoUsuario(id) + "/role-mappings/realm";
        var atuais = perfisDiretos(id, token);
        var remover = atuais.entrySet().stream()
                .filter(atual -> !desejados.contains(atual.getKey())).map(Map.Entry::getValue).toList();
        List<JsonNode> adicionar = new ArrayList<>();
        for (Perfil perfil : desejados) {
            if (!atuais.containsKey(perfil)) {
                adicionar.add(ler(enviar("GET", "/roles/" + perfil.name(), token, null)));
            }
        }
        if (!adicionar.isEmpty()) {
            exigirStatus(enviar("POST", caminho, token, adicionar), 204);
        }
        if (!remover.isEmpty()) {
            exigirStatus(enviar("DELETE", caminho, token, remover), 204);
        }
        if (!desejados.contains(Perfil.CLIENTE)) {
            grupoCadastro(id, token).ifPresent(grupo -> exigirStatus(
                    enviar("DELETE", caminhoUsuario(id) + "/groups/" + codificar(grupo), token, null), 204));
        }
    }

    private Map<Perfil, JsonNode> perfisDiretos(String id, String token) {
        var perfis = new EnumMap<Perfil, JsonNode>(Perfil.class);
        var resposta = ler(enviar("GET", caminhoUsuario(id) + "/role-mappings/realm", token, null));
        for (JsonNode item : resposta) {
            Arrays.stream(Perfil.values()).filter(perfil -> item.path("name").asText().equals(perfil.name()))
                    .findFirst().ifPresent(perfil -> perfis.put(perfil, item));
        }
        return perfis;
    }

    private Optional<String> grupoCadastro(String id, String token) {
        return idGrupoCadastro(ler(enviar("GET", caminhoUsuario(id) + "/groups?max=100", token, null)));
    }

    private void restaurarGrupoCadastro(String id, String token) {
        String nome = GRUPO_CADASTRO_PUBLICO.substring(1);
        var grupos = ler(enviar("GET", "/groups?search=" + codificar(nome) + "&exact=true", token, null));
        idGrupoCadastro(grupos).ifPresent(grupo -> exigirStatus(
                enviar("PUT", caminhoUsuario(id) + "/groups/" + codificar(grupo), token, null), 204));
    }

    private static Optional<String> idGrupoCadastro(JsonNode grupos) {
        for (JsonNode grupo : grupos) {
            if (GRUPO_CADASTRO_PUBLICO.equals(grupo.path("path").asText())) {
                return Optional.of(grupo.path("id").asText()).filter(id -> !id.isBlank());
            }
        }
        return Optional.empty();
    }

    private void habilitar(String id, boolean ativo, String token) {
        exigirStatus(enviar("PUT", caminhoUsuario(id), token, Map.of("enabled", ativo)), 204);
    }

    private String autenticar() {
        String segredo = clientSecret.filter(valor -> !valor.isBlank())
                .orElseThrow(ServicoIdentidadeIndisponivelException::new);
        var request = HttpRequest.newBuilder(endereco("/realms/" + codificar(realm) + "/protocol/openid-connect/token"))
                .timeout(LIMITE).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials&client_id="
                        + codificar(clientId) + "&client_secret=" + codificar(segredo))).build();
        String token = ler(executar(request)).path("access_token").asText();
        if (token.isBlank()) {
            throw new ServicoIdentidadeIndisponivelException();
        }
        return token;
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String token, Object dados) {
        try {
            var publicador = dados == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(dados));
            var request = HttpRequest.newBuilder(endereco("/admin/realms/" + codificar(realm) + caminho))
                    .timeout(LIMITE).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json").method(metodo, publicador).build();
            return executar(request);
        } catch (JsonProcessingException e) {
            throw new ServicoIdentidadeIndisponivelException();
        }
    }

    private HttpResponse<String> executar(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ServicoIdentidadeIndisponivelException();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServicoIdentidadeIndisponivelException();
        }
    }

    private JsonNode ler(HttpResponse<String> resposta) {
        exigirStatus(resposta, 200);
        try {
            return json.readTree(resposta.body());
        } catch (JsonProcessingException e) {
            throw new ServicoIdentidadeIndisponivelException();
        }
    }

    private static void exigirStatus(HttpResponse<?> resposta, int esperado) {
        if (resposta.statusCode() != esperado) {
            LOG.warnf("O Keycloak retornou HTTP %d em uma operação de contas.", resposta.statusCode());
            throw new ServicoIdentidadeIndisponivelException();
        }
    }

    private URI endereco(String caminho) {
        return URI.create(url.replaceFirst("/+$", "") + caminho);
    }

    private static String caminhoUsuario(String id) {
        return "/users/" + codificar(id);
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static Map<String, Object> credencial(String senha) {
        return Map.of("type", "password", "value", senha, "temporary", false);
    }
}
