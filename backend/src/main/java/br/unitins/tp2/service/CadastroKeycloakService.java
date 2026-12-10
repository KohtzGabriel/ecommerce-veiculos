package br.unitins.tp2.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import br.unitins.tp2.dto.ClienteRequestDTO;
import br.unitins.tp2.dto.EnderecoRequestDTO;
import br.unitins.tp2.dto.TelefoneRequestDTO;
import br.unitins.tp2.exception.Problem;
import br.unitins.tp2.exception.ResourceConflictException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.PessoaRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Validator;

@ApplicationScoped
public class CadastroKeycloakService {

    @Inject UsuarioRepository usuarios;
    @Inject PessoaRepository pessoas;
    @Inject ClienteService clientes;
    @Inject Validator validator;

    public Usuario completarCadastro(String subject, Map<String, Object> dados) {
        if (subject == null || subject.isBlank() || subject.length() > 255) {
            throw ValidationException.of("conta", "Identidade de cadastro inválida.");
        }
        try {
            return QuarkusTransaction.requiringNew().call(() -> persistir(subject, dados));
        } catch (RuntimeException e) {
            if (!violouUnicidade(e)) {
                throw e;
            }
            return QuarkusTransaction.requiringNew().call(() -> usuarios.findByKeycloakId(subject)
                    .orElseThrow(() -> new ResourceConflictException(
                            "Os dados informados já estão associados a outro cadastro.")));
        }
    }

    private Usuario persistir(String subject, Map<String, Object> dados) {
        var existente = usuarios.findByKeycloakId(subject);
        if (existente.isPresent()) {
            return existente.get();
        }

        var cadastro = dadosCadastro(dados);
        if (usuarios.findByLogin(cadastro.email()) != null
                || pessoas.possuiEmailIgnoreCase(cadastro.email())
                || pessoas.findByCpf(cadastro.cpf()) != null) {
            throw new ResourceConflictException("Os dados informados já estão associados a outro cadastro.");
        }

        var cliente = clientes.create(cadastro);
        var usuario = new Usuario();
        usuario.setPessoa(cliente.getPessoa());
        usuario.setLogin(cadastro.email());
        usuario.setKeycloakId(subject);
        usuario.setPerfis(Set.of(Perfil.CLIENTE));
        usuarios.persistAndFlush(usuario);
        return usuario;
    }

    private ClienteRequestDTO dadosCadastro(Map<String, Object> dados) {
        String email = texto(dados, "email").toLowerCase(Locale.ROOT);
        if (email.length() > 120) {
            throw ValidationException.of("email", "O e-mail deve conter no máximo 120 caracteres.");
        }

        String nome = texto(dados, "name");
        if (nome.isBlank()) {
            nome = (texto(dados, "given_name") + " " + texto(dados, "family_name")).strip();
        }
        String cpf = texto(dados, "cpf").replace(".", "").replace("-", "");
        if (!cpf.matches("[0-9]{11}")) {
            throw ValidationException.of("cpf", "O CPF deve conter 11 dígitos.");
        }

        var endereco = new EnderecoRequestDTO(
                texto(dados, "cep"), texto(dados, "logradouro"), texto(dados, "numero"),
                texto(dados, "complemento"), texto(dados, "bairro"), texto(dados, "cidade"), texto(dados, "estado"));
        var cadastro = new ClienteRequestDTO(nome, email, List.of(telefone(dados)), cpf,
                dataNascimento(dados), null, endereco);
        var erros = validator.validate(cadastro).stream()
                .map(v -> new Problem.FieldError(v.getPropertyPath().toString(), v.getMessage()))
                .sorted(Comparator.comparing(e -> e.field))
                .toList();
        if (!erros.isEmpty()) {
            throw new ValidationException("Dados inválidos", erros);
        }
        return cadastro;
    }

    private static LocalDate dataNascimento(Map<String, Object> dados) {
        try {
            return LocalDate.parse(texto(dados, "dataNascimento"));
        } catch (DateTimeParseException exception) {
            throw ValidationException.of("dataNascimento", "Informe uma data de nascimento válida.");
        }
    }

    private static TelefoneRequestDTO telefone(Map<String, Object> dados) {
        String numero = texto(dados, "telefone").replaceAll("[+(). -]", "");
        if (numero.matches("55[0-9]{10,11}")) {
            numero = numero.substring(2);
        }
        if (!numero.matches("[0-9]{10,11}")) {
            throw ValidationException.of("telefone", "Informe o DDD e o número de telefone.");
        }
        return new TelefoneRequestDTO(numero.substring(0, 2), numero.substring(2), false);
    }

    private static String texto(Map<String, Object> dados, String nome) {
        return dados.get(nome) instanceof String valor ? valor.strip() : "";
    }

    private static boolean violouUnicidade(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof org.hibernate.exception.ConstraintViolationException violacao
                    && "23505".equals(violacao.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
