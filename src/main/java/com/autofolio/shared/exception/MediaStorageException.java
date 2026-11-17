package com.autofolio.shared.exception;

import java.io.Serial;

/**
 * Exceção lançada quando o serviço externo de mídia (Cloudinary) falha ou não responde a tempo.
 */
public class MediaStorageException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cria a exceção com a mensagem devolvida ao cliente e a causa original (não exposta).
     */
    public MediaStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
