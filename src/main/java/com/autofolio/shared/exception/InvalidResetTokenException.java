package com.autofolio.shared.exception;

import java.io.Serial;

/**
 * Exceção lançada quando o token de redefinição de senha é inexistente, expirado ou já utilizado.
 * A mensagem é única de propósito, para não revelar o motivo.
 */
public class InvalidResetTokenException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cria a exceção com mensagem única para token inválido, expirado ou já utilizado.
     */
    public InvalidResetTokenException() {
        super("Token de redefinição inválido, expirado ou já utilizado.");
    }
}
