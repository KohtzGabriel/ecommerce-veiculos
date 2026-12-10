package br.unitins.tp2.exception;

public class ServicoIdentidadeIndisponivelException extends RuntimeException {
    public ServicoIdentidadeIndisponivelException() {
        super("O serviço de identidade não está disponível. Tente novamente mais tarde.");
    }
}
