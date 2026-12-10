package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import br.unitins.tp2.exception.ValidationException;

class ValidacaoImagemTest {
    @Test void aceitaAssinaturasDeTiposPermitidos() {
        assertDoesNotThrow(() -> ValidacaoImagem.validar("image/jpeg", new byte[]{(byte)0xff,(byte)0xd8,(byte)0xff,0}));
        assertDoesNotThrow(() -> ValidacaoImagem.validar("image/png", new byte[]{(byte)0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a}));
        assertDoesNotThrow(() -> ValidacaoImagem.validar("image/webp", new byte[]{'R','I','F','F',4,0,0,0,'W','E','B','P'}));
    }
    @Test void rejeitaConteudoIncompativelVazioOuExcessivo() {
        assertThrows(ValidationException.class, () -> ValidacaoImagem.validar("image/jpeg", new byte[]{0,1,2,3}));
        assertThrows(ValidationException.class, () -> ValidacaoImagem.validar("image/svg+xml", "<svg/>".getBytes()));
        assertThrows(ValidationException.class, () -> ValidacaoImagem.validar("image/png", new byte[0]));
        assertThrows(ValidationException.class, () -> ValidacaoImagem.validar("image/png", new byte[5 * 1024 * 1024 + 1]));
    }
}
