package br.unitins.tp2.dto;

import java.util.Set;

public record AuthResponse(Long id, String email, String nome, Set<String> roles) {}
