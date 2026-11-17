package com.autofolio.shared.persistence;

import com.autofolio.config.LockProperties;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Limita a espera por lock de linha na transação corrente. O Hibernate não aplica timeout
 * positivo em {@code SELECT ... FOR UPDATE} no PostgreSQL, então a espera é limitada com
 * {@code lock_timeout} da sessão, restrito à transação ({@code SET LOCAL}). Chame antes de um
 * {@code FOR UPDATE}; ao estourar, o banco aborta o comando e o handler global responde 409.
 */
@Component
public class LockTimeout {

    @PersistenceContext
    private EntityManager entityManager;

    private final LockProperties properties;

    /**
     * Cria o aplicador com o timeout configurado.
     */
    public LockTimeout(LockProperties properties) {
        this.properties = properties;
    }

    /**
     * Aplica o {@code lock_timeout} até o fim da transação atual (exige transação ativa).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply() {
        // set_config(..., true) equivale a SET LOCAL e aceita parâmetro (SET não aceita)
        entityManager.createNativeQuery("select set_config('lock_timeout', :value, true)")
                .setParameter("value", properties.timeout().toMillis() + "ms")
                .getSingleResult();
    }
}
