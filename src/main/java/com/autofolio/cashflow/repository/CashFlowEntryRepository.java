package com.autofolio.cashflow.repository;

import com.autofolio.cashflow.domain.CashFlowEntry;
import com.autofolio.cashflow.domain.CashFlowType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repositório dos lançamentos de caixa. Toda consulta filtra também pelo dono.
 */
@Repository
public interface CashFlowEntryRepository extends JpaRepository<CashFlowEntry, UUID> {

    /**
     * Lançamentos do veículo de um tipo, do mais recente para o mais antigo (id desempata).
     */
    List<CashFlowEntry> findByVehicleIdAndUserIdAndTypeOrderByEntryDateDescIdAsc(UUID vehicleId,
            UUID userId, CashFlowType type);

    /**
     * Soma, calculada no banco, dos lançamentos do veículo de um tipo; {@code null} sem nenhum.
     */
    @Query("select sum(e.amount) from CashFlowEntry e "
            + "where e.vehicleId = :vehicleId and e.userId = :userId and e.type = :type")
    BigDecimal sumAmount(@Param("vehicleId") UUID vehicleId, @Param("userId") UUID userId,
            @Param("type") CashFlowType type);
}
