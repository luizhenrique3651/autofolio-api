package com.autofolio.shared.exception;

import java.io.Serial;

/**
 * Exceção lançada em credenciais inválidas. A mensagem é genérica de propósito,
 * para não revelar qual campo está incorreto.
 */
public class InvalidCredentialsException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cria a exceção com mensagem genérica, que não revela qual credencial falhou.
     */
    public InvalidCredentialsException() {
        super("Credenciais inválidas.");
    }
}
