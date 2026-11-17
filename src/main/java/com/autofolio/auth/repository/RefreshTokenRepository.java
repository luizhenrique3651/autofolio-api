package com.autofolio.auth.repository;

import com.autofolio.auth.domain.RefreshToken;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Repositório dos refresh tokens.
 */
@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    /**
     * Busca o refresh token pelo hash SHA-256, carregando o usuário na mesma consulta.
     */
    @EntityGraph(attributePaths = "user")
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Remove por id sem carregar a entidade: idempotente sob concorrência (0 linhas não é erro).
     */
    @Modifying
    @Query("delete from RefreshToken r where r.id = :id")
    void deleteTokenById(@Param("id") UUID id);

    /**
     * Revoga todos os refresh tokens ativos do usuário (força novo login).
     */
    @Transactional
    @Modifying
    @Query("update RefreshToken r set r.revoked = true where r.user.id = :userId "
            + "and r.revoked = false")
    int revokeAllByUserId(@Param("userId") UUID userId);

    /**
     * Remove até {@code limit} tokens expirados e devolve quantos removeu (limpeza em lote, para
     * não segurar um lock longo nem uma transação gigante). O CTE {@code materialized} é
     * necessário: com subselect {@code IN (... limit ... for update skip locked)} o Postgres pode
     * reavaliar o subselect por linha e apagar mais que o limite.
     */
    @Transactional
    @Modifying
    @Query(value = "with batch as materialized (select id from refresh_tokens "
            + "where expires_at <= :now order by id limit :limit for update skip locked) "
            + "delete from refresh_tokens t using batch where t.id = batch.id",
            nativeQuery = true)
    int deleteExpiredBatch(@Param("now") OffsetDateTime now, @Param("limit") int limit);
}
