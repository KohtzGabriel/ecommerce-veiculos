package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PedidoResponse(Long id, Long veiculoId, String modelo, String marca,
        BigDecimal preco, Instant criadoEm, Instant expiraEm, String estado, Instant encerradoEm, String formaPagamento,
        boolean notaPendente, Long notaId) {}
