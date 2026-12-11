package br.unitins.tp2.service;

import br.unitins.tp2.dto.NotaFiscalRequest;
import br.unitins.tp2.model.NotaFiscal;

public interface NotaFiscalService {
    br.unitins.tp2.model.NotaFiscal criarPorPedido(long pedidoId);
    java.util.List<NotaFiscal> listar();
    NotaFiscal criar(NotaFiscalRequest request);
    NotaFiscal buscar(long id);
    void excluir(long id);
}
