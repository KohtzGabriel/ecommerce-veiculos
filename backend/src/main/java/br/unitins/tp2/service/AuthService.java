package br.unitins.tp2.service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import br.unitins.tp2.dto.AuthResponse;

public interface AuthService {
    Optional<AuthResponse> consultar(String subject, Set<String> perfisKeycloak);

    void concluirCadastro(String subject, Map<String, Object> dados);
}
