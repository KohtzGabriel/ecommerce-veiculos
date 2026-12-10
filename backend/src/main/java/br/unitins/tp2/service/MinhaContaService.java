package br.unitins.tp2.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public interface MinhaContaService {
    record EnderecoConta(@NotBlank @Pattern(regexp="[0-9]{8}") String cep,
            @NotBlank @Size(max=120) String logradouro, @NotBlank @Size(max=20) String numero,
            @Size(max=120) String complemento, @NotBlank @Size(max=80) String bairro,
            @NotBlank @Size(max=80) String cidade, @NotBlank @Pattern(regexp="[A-Z]{2}") String estado) {}
    record AtualizacaoConta(@NotBlank @Size(max=120) String nome, @NotNull @Valid EnderecoConta endereco) {}
    record Conta(String nome, String email, String cpf, EnderecoConta endereco) {}
    Conta buscar(long usuarioId);
    Conta atualizar(long usuarioId, AtualizacaoConta atualizacao);
}
