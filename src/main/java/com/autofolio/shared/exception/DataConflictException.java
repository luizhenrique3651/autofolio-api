package com.autofolio.shared.exception;

import java.io.Serial;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Exceção lançada quando ocorre um conflito de dados (ex: e-mail ou slug duplicado).
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class DataConflictException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cria a exceção com a mensagem devolvida ao cliente.
     */
    public DataConflictException(String message) {
        super(message);
    }
}
