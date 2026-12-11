package br.unitins.tp2.service;

import java.util.List;
import br.unitins.tp2.dto.PedidoResponse;
import br.unitins.tp2.dto.PedidoAdministrativoResponse;

public interface PedidoService {
    PedidoResponse reservar(long usuarioId, long veiculoId);
    List<PedidoResponse> listar(long usuarioId);
    PedidoResponse buscar(long usuarioId, long pedidoId);
    PedidoResponse cancelar(long usuarioId, long pedidoId);
    List<PedidoAdministrativoResponse> listarAdministrativo();
    PedidoResponse iniciarPagamentoSimulado(long usuarioId, long pedidoId, String forma);
    PedidoResponse confirmarPagamentoSimulado(long pedidoId);
    br.unitins.tp2.dto.NotaFiscalResponse consultarNota(long usuarioId, long pedidoId);
    PedidoResponse tentarNotaManualmente(long pedidoId);
    void expirarPendentes();
}
