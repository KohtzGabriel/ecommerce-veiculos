package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PedidoAdministrativoResponse(Long id, String clienteNome, Long veiculoId, String modelo,
        String marca, BigDecimal preco, Instant criadoEm, Instant expiraEm, String estado, Instant encerradoEm, String formaPagamento,
        boolean notaPendente, Long notaId) {}
