package br.unitins.tp2.service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import br.unitins.tp2.dto.AuthResponse;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class AuthServiceImpl implements AuthService {
    @Inject UsuarioRepository usuarios;
    @Inject CadastroKeycloakService cadastros;

    @Override
    @Transactional
    public Optional<AuthResponse> consultar(String subject, Set<String> perfisKeycloak) {
        return usuarios.findByKeycloakId(subject)
                .filter(Usuario::isAtivo)
                .flatMap(usuario -> {
                    Set<String> perfis = usuario.getPerfis().stream()
                            .map(Enum::name)
                            .filter(perfisKeycloak::contains)
                            .collect(Collectors.toUnmodifiableSet());
                    if (perfis.isEmpty()) {
                        return Optional.empty();
                    }
                    return Optional.of(new AuthResponse(usuario.getId(), usuario.getLogin(),
                            usuario.getPessoa().getNome(), perfis));
                });
    }

    @Override
    public void concluirCadastro(String subject, Map<String, Object> dados) {
        cadastros.completarCadastro(subject, dados);
    }
}
