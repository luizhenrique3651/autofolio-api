package com.autofolio.shared.exception;

import java.io.Serial;

/**
 * Exceção lançada quando o arquivo enviado não é uma imagem PNG ou JPEG válida.
 */
public class InvalidImageException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cria a exceção com a mensagem devolvida ao cliente.
     */
    public InvalidImageException(String message) {
        super(message);
    }
}
