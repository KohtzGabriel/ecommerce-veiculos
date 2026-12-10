package br.unitins.tp2.service;

import br.unitins.tp2.exception.ValidationException;

/** Valida tamanho e assinatura antes de enviar dados ao armazenamento. */
public final class ValidacaoImagem {
    public static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
    private ValidacaoImagem() {}

    public static void validar(String tipo, byte[] dados) {
        if (dados == null || dados.length == 0 || dados.length > TAMANHO_MAXIMO)
            throw ValidationException.of("imagem", "A imagem deve ter entre 1 byte e 5 MiB.");
        boolean valido = switch (tipo == null ? "" : tipo) {
            case "image/jpeg" -> prefixo(dados, new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff});
            case "image/png" -> prefixo(dados, PNG);
            case "image/webp" -> dados.length >= 12 && prefixo(dados, new byte[]{'R', 'I', 'F', 'F'})
                    && dados[8] == 'W' && dados[9] == 'E' && dados[10] == 'B' && dados[11] == 'P';
            default -> false;
        };
        if (!valido) throw ValidationException.of("imagem", "Use uma imagem JPEG, PNG ou WebP com conteúdo compatível.");
    }
    private static boolean prefixo(byte[] dados, byte[] assinatura) {
        if (dados.length < assinatura.length) return false;
        for (int i = 0; i < assinatura.length; i++) if (dados[i] != assinatura[i]) return false;
        return true;
    }
}
