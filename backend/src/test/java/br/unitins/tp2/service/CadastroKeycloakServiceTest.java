package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import br.unitins.tp2.exception.ResourceConflictException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.repository.ClienteRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class CadastroKeycloakServiceTest {
    @Inject CadastroKeycloakService cadastro;
    @Inject UsuarioRepository usuarios;
    @Inject ClienteRepository clientes;

    @Test
    void vinculaClienteAoSubjectERepeteSemDuplicar() {
        var dados = dados("vinculo@example.test", "583.067.320-68");
        dados.put("roles", List.of("ADMINISTRADOR"));
        var usuario = cadastro.completarCadastro("cadastro-vinculo", dados);

        assertEquals(Set.of(Perfil.CLIENTE), usuario.getPerfis());
        assertEquals("58306732068", usuario.getPessoa().getCpf());
        assertEquals(usuario.getId(), cadastro.completarCadastro("cadastro-vinculo", Map.of()).getId());
        assertEquals(usuario.getId(), usuarios.findByKeycloakId("cadastro-vinculo").orElseThrow().getId());
        assertEquals(1, clientes.count("pessoa.id", usuario.getPessoa().getId()));
    }

    @Test
    void bloqueiaCpfOuEmailExistenteParaOutraIdentidade() {
        cadastro.completarCadastro("cadastro-original", dados("original@example.test", "04048218020"));

        assertThrows(ResourceConflictException.class, () -> cadastro.completarCadastro(
                "cadastro-cpf", dados("outro@example.test", "04048218020")));
        assertThrows(ResourceConflictException.class, () -> cadastro.completarCadastro(
                "cadastro-email", dados("ORIGINAL@example.test", "62175598072")));
        assertTrue(usuarios.findByKeycloakId("cadastro-cpf").isEmpty());
        assertTrue(usuarios.findByKeycloakId("cadastro-email").isEmpty());
    }

    @Test
    void permiteCorrigirDadosAntesDeConcluirOMesmoCadastro() {
        var dados = dados("corrigir@example.test", "79854848005");
        dados.put("dataNascimento", "data inválida");
        assertThrows(ValidationException.class, () -> cadastro.completarCadastro("cadastro-corrigir", dados));
        assertTrue(usuarios.findByKeycloakId("cadastro-corrigir").isEmpty());

        dados.put("dataNascimento", "1988-06-12");
        assertEquals("cadastro-corrigir", cadastro.completarCadastro("cadastro-corrigir", dados).getKeycloakId());
    }

    private static Map<String, Object> dados(String email, String cpf) {
        return new HashMap<>(Map.ofEntries(
                Map.entry("email", email),
                Map.entry("given_name", "Pessoa"),
                Map.entry("family_name", "Demonstração"),
                Map.entry("cpf", cpf),
                Map.entry("dataNascimento", "1988-06-12"),
                Map.entry("telefone", "(63) 99912-4567"),
                Map.entry("cep", "77001000"),
                Map.entry("logradouro", "Rua da Demonstração"),
                Map.entry("numero", "12"),
                Map.entry("bairro", "Centro"),
                Map.entry("cidade", "Palmas"),
                Map.entry("estado", "TO")));
    }
}
