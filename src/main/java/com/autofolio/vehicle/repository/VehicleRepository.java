package com.autofolio.vehicle.repository;

import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repositório dos veículos. As consultas filtradas usam {@code Specification} (filtros
 * opcionais sem os problemas de parâmetro nulo do JPQL).
 */
@Repository
public interface VehicleRepository
        extends JpaRepository<Vehicle, UUID>, JpaSpecificationExecutor<Vehicle> {

    /**
     * Veículo ativo do dono (outro dono ou soft delete = vazio, ADR-003).
     */
    Optional<Vehicle> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

    /**
     * Igual ao anterior, mas com {@code SELECT ... FOR UPDATE}: o PUT segura a linha até o commit
     * e um PATCH/DELETE concorrente espera e reavalia a condição do seu UPDATE.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v "
            + "where v.id = :id and v.userId = :userId and v.deletedAt is null")
    Optional<Vehicle> findActiveForUpdate(@Param("id") UUID id, @Param("userId") UUID userId);

    /**
     * Troca o status só se o veículo ainda está ativo e no status esperado (UPDATE condicional,
     * à prova de corrida). Devolve 0 se mudou ou foi removido no meio. Limpa o contexto.
     */
    @Modifying(clearAutomatically = true)
    @Query("update Vehicle v set v.status = :to, v.updatedAt = :now "
            + "where v.id = :id and v.userId = :userId and v.deletedAt is null "
            + "and v.status = :from")
    int updateStatus(@Param("id") UUID id, @Param("userId") UUID userId,
            @Param("from") VehicleStatus from, @Param("to") VehicleStatus to,
            @Param("now") OffsetDateTime now);

    /**
     * Soft delete condicional: só veículo ativo e em DRAFT. Devolve 0 se não atende (mudou de
     * status, já removido ou de outro dono). Limpa o contexto.
     */
    default int softDeleteDraft(UUID id, UUID userId, OffsetDateTime now) {
        return softDeleteIfStatus(id, userId, VehicleStatus.DRAFT, now);
    }

    /**
     * Base do {@link #softDeleteDraft}. O status vai por parâmetro: literal de enum no HQL vira
     * um cast inexistente no PostgreSQL.
     */
    @Modifying(clearAutomatically = true)
    @Query("update Vehicle v set v.deletedAt = :now, v.updatedAt = :now "
            + "where v.id = :id and v.userId = :userId and v.deletedAt is null "
            + "and v.status = :status")
    int softDeleteIfStatus(@Param("id") UUID id, @Param("userId") UUID userId,
            @Param("status") VehicleStatus status, @Param("now") OffsetDateTime now);
}
