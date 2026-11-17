package com.autofolio.vehicle;

import com.autofolio.cashflow.domain.CashFlowType;
import com.autofolio.cashflow.repository.CashFlowEntryRepository;
import com.autofolio.config.BusinessProperties;
import com.autofolio.shared.exception.DataConflictException;
import com.autofolio.shared.exception.EntityNotFoundException;
import com.autofolio.shared.exception.FieldValidationError;
import com.autofolio.shared.exception.RequestValidationException;
import com.autofolio.shared.persistence.LockTimeout;
import com.autofolio.shared.web.PageResponse;
import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleStatus;
import com.autofolio.vehicle.dto.CreateVehicleRequest;
import com.autofolio.vehicle.dto.VehicleDetailDto;
import com.autofolio.vehicle.dto.VehicleListDto;
import com.autofolio.vehicle.dto.VehicleListFilter;
import com.autofolio.vehicle.dto.VehicleResponse;
import com.autofolio.vehicle.repository.VehiclePhotoRepository;
import com.autofolio.vehicle.repository.VehicleRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro, listagem, detalhe, edição, troca de status e remoção de veículos do usuário
 * autenticado. Veículo de outro dono ou removido é sempre 404 (ADR-003).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleService {

    static final int MIN_YEAR_FAB = 1900;
    static final int MAX_PAGE_SIZE = 50;
    static final String DEFAULT_SORT = "createdAt,desc";

    // Whitelist do ?sort=: nome público -> campo da entidade (askingPrice é a coluna price)
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "createdAt", "createdAt", "askingPrice", "askingPrice", "km", "km");

    // Transições manuais permitidas; SOLD só pelo endpoint de venda
    private static final Map<VehicleStatus, Set<VehicleStatus>> TRANSITIONS = Map.of(
            VehicleStatus.DRAFT, Set.of(VehicleStatus.FOR_SALE),
            VehicleStatus.FOR_SALE, Set.of(VehicleStatus.RESERVED),
            VehicleStatus.RESERVED, Set.of(VehicleStatus.FOR_SALE));

    private final VehicleRepository vehicleRepository;
    private final VehiclePhotoRepository photoRepository;
    private final CashFlowEntryRepository cashFlowRepository;
    private final Clock clock;
    private final BusinessProperties business;
    private final LockTimeout lockTimeout;

    /**
     * Cadastra o veículo do usuário, sempre como DRAFT (o vendedor publica depois), depois de
     * validar os anos contra a data atual.
     */
    @Transactional
    public VehicleResponse create(UUID userId, CreateVehicleRequest request) {
        validateYears(userId, null, request);
        var vehicle = new Vehicle();
        vehicle.setUserId(userId);
        vehicle.setStatus(VehicleStatus.DRAFT);
        applyEditableFields(vehicle, request);
        Vehicle saved;
        try {
            // Flush aqui para que a violação do banco seja logada com o userId (a stacktrace fica
            // no handler global, ADR-001 §1.8)
            saved = vehicleRepository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException e) {
            log.warn("Cadastro de veículo recusado pelo banco (userId={})", userId);
            throw e;
        }
        log.info("Veículo criado (userId={}, vehicleId={})", userId, saved.getId());
        return VehicleResponse.from(saved);
    }

    /**
     * Lista os veículos ativos do usuário (nunca de outro dono, ADR-003) com filtros opcionais,
     * paginação e ordenação restrita à whitelist. Parâmetro inválido vira 400.
     */
    @Transactional(readOnly = true)
    public PageResponse<VehicleListDto> list(UUID userId, VehicleListFilter filter) {
        var page = filter.page();
        var size = filter.size();
        var minPrice = filter.minPrice();
        var maxPrice = filter.maxPrice();
        var errors = new ArrayList<FieldValidationError>();
        if (page < 0) {
            errors.add(new FieldValidationError("page", "Página deve ser maior ou igual a 0."));
        } else if ((long) page * size > Integer.MAX_VALUE) {
            // O offset vai para o banco como int: acima disso o Spring Data estoura (500)
            errors.add(new FieldValidationError("page", "Página fora do limite suportado."));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.add(new FieldValidationError("size",
                    "Tamanho da página deve estar entre 1 e " + MAX_PAGE_SIZE + "."));
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            errors.add(new FieldValidationError("minPrice",
                    "Preço mínimo não pode ser maior que o máximo."));
        }
        var parsedSort = parseSort(filter.sort(), errors);
        if (!errors.isEmpty()) {
            log.warn("Listagem de veículos recusada: {} (userId={})",
                    errors.stream().map(FieldValidationError::field).toList(), userId);
            throw new RequestValidationException(List.copyOf(errors));
        }
        var spec = VehicleSpecifications.of(userId, filter.status(),
                blankToNull(filter.brand()), minPrice, maxPrice);
        // id como desempate: paginação estável quando o campo de ordenação repete
        var pageable = PageRequest.of(page, size, parsedSort.and(Sort.by("id")));
        return PageResponse.from(vehicleRepository.findAll(spec, pageable), VehicleListDto::from);
    }

    /**
     * Detalhe do veículo do usuário: fotos por posição, despesas e custo total (SUM no banco).
     */
    @Transactional(readOnly = true)
    public VehicleDetailDto get(UUID userId, UUID vehicleId) {
        var vehicle = vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(vehicleId, userId)
                .orElseThrow(() -> notFound(userId, vehicleId, "Consulta"));
        var photos = photoRepository.findByVehicleIdOrderByPositionAscIdAsc(vehicleId);
        var expenses = cashFlowRepository.findByVehicleIdAndUserIdAndTypeOrderByEntryDateDescIdAsc(
                vehicleId, userId, CashFlowType.EXPENSE);
        var total = cashFlowRepository.sumAmount(vehicleId, userId, CashFlowType.EXPENSE);
        return VehicleDetailDto.of(vehicle, photos, expenses,
                total == null ? BigDecimal.ZERO : total);
    }

    /**
     * Atualiza todos os campos editáveis (não o status). A linha fica travada
     * ({@code FOR UPDATE}) até o commit, para um PATCH/DELETE concorrente não ser sobrescrito
     * nem o veículo removido no meio voltar a existir.
     */
    @Transactional
    public VehicleResponse update(UUID userId, UUID vehicleId, CreateVehicleRequest request) {
        validateYears(userId, vehicleId, request);
        lockTimeout.apply();
        var vehicle = vehicleRepository.findActiveForUpdate(vehicleId, userId)
                .orElseThrow(() -> notFound(userId, vehicleId, "Edição"));
        if (vehicle.getStatus() == VehicleStatus.SOLD) {
            // A venda fecha o histórico: editar preço/km corromperia lucro e portfólio
            log.warn("Edição de veículo recusada: veículo vendido (userId={}, vehicleId={}, "
                    + "status={})", userId, vehicleId, vehicle.getStatus());
            throw new DataConflictException("Veículo vendido não pode ser editado.");
        }
        applyEditableFields(vehicle, request);
        Vehicle saved;
        try {
            saved = vehicleRepository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException e) {
            log.warn("Edição de veículo recusada pelo banco (userId={}, vehicleId={})", userId,
                    vehicleId);
            throw e;
        }
        log.info("Veículo atualizado (userId={}, vehicleId={})", userId, vehicleId);
        return VehicleResponse.from(saved);
    }

    /**
     * Troca o status por uma transição permitida; qualquer outra (inclusive SOLD) é 409. O UPDATE
     * é condicional ao status lido: se mudou no meio, 409 (ou 404 se o veículo foi removido).
     */
    @Transactional
    public VehicleResponse changeStatus(UUID userId, UUID vehicleId, VehicleStatus target) {
        var vehicle = vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(vehicleId, userId)
                .orElseThrow(() -> notFound(userId, vehicleId, "Troca de status"));
        var current = vehicle.getStatus();
        if (!TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
            log.warn("Troca de status recusada: transição inválida {} -> {} (userId={}, "
                    + "vehicleId={})", current, target, userId, vehicleId);
            throw new DataConflictException(target == VehicleStatus.SOLD
                    ? "Veículo só pode ser marcado como vendido pelo registro de venda."
                    : "Transição de status inválida: " + current + " -> " + target + ".");
        }
        var updated = vehicleRepository.updateStatus(vehicleId, userId, current, target,
                OffsetDateTime.now(clock));
        if (updated == 0) {
            throw lostRace(userId, vehicleId);
        }
        log.info("Status do veículo alterado (userId={}, vehicleId={}, de={}, para={})", userId,
                vehicleId, current, target);
        return VehicleResponse.from(vehicleRepository
                .findByIdAndUserIdAndDeletedAtIsNull(vehicleId, userId)
                .orElseThrow(() -> notFound(userId, vehicleId, "Troca de status")));
    }

    /**
     * Soft delete ({@code deleted_at = now()}) só de veículo em DRAFT; outro status é 409.
     */
    @Transactional
    public void delete(UUID userId, UUID vehicleId) {
        if (vehicleRepository.softDeleteDraft(vehicleId, userId, OffsetDateTime.now(clock)) == 1) {
            log.info("Veículo removido (userId={}, vehicleId={})", userId, vehicleId);
            return;
        }
        // Não atendeu a condição: inexistente/alheio/removido = 404; ativo fora de DRAFT = 409
        var vehicle = vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(vehicleId, userId)
                .orElseThrow(() -> notFound(userId, vehicleId, "Remoção"));
        log.warn("Remoção de veículo recusada: status {} (userId={}, vehicleId={})",
                vehicle.getStatus(), userId, vehicleId);
        throw new DataConflictException("Só veículos em rascunho (DRAFT) podem ser removidos.");
    }

    private void applyEditableFields(Vehicle vehicle, CreateVehicleRequest request) {
        vehicle.setBrand(request.brand().strip());
        vehicle.setModel(request.model().strip());
        vehicle.setYearFab(request.yearFab());
        vehicle.setYearMod(request.yearMod());
        vehicle.setKm(request.km());
        vehicle.setColor(request.color().strip());
        vehicle.setEngine(request.engine().strip());
        vehicle.setTransmission(request.transmission());
        vehicle.setFuel(request.fuel());
        vehicle.setCondition(request.condition());
        vehicle.setAskingPrice(request.askingPrice());
        vehicle.setDescription(blankToNull(request.description()));
    }

    private static EntityNotFoundException notFound(UUID userId, UUID vehicleId, String action) {
        log.warn("{} de veículo recusada: não encontrado (userId={}, vehicleId={})", action,
                userId, vehicleId);
        return new EntityNotFoundException("Veículo não encontrado.");
    }

    // O UPDATE condicional não pegou: removido no meio = 404; status mudou = 409
    private RuntimeException lostRace(UUID userId, UUID vehicleId) {
        if (vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(vehicleId, userId).isEmpty()) {
            return notFound(userId, vehicleId, "Troca de status");
        }
        log.warn("Troca de status recusada: veículo mudou no meio (userId={}, vehicleId={})",
                userId, vehicleId);
        return new DataConflictException(
                "O status do veículo mudou durante a operação. Tente novamente.");
    }

    // "campo[,asc|desc]" com campo na whitelist; sem direção, asc
    private static Sort parseSort(String sort, List<FieldValidationError> errors) {
        var parts = (sort == null || sort.isBlank() ? DEFAULT_SORT : sort).split(",", -1);
        var field = SORT_FIELDS.get(parts[0].strip());
        var direction = parts.length == 1 ? "asc" : parts[1].strip().toLowerCase(Locale.ROOT);
        if (field == null || parts.length > 2
                || !(direction.equals("asc") || direction.equals("desc"))) {
            errors.add(new FieldValidationError("sort", "Ordenação inválida. Use "
                    + String.join(", ", SORT_FIELDS.keySet().stream().sorted().toList())
                    + " seguido de ,asc ou ,desc."));
            return Sort.unsorted();
        }
        return Sort.by(Sort.Direction.fromString(direction), field);
    }

    // yearFab entre 1900 e o ano atual; yearMod é o ano de fabricação ou o seguinte (regra do
    // ano-modelo brasileiro). O ano vem do Clock injetável.
    private void validateYears(UUID userId, UUID vehicleId, CreateVehicleRequest request) {
        // Ano civil no fuso do negócio: o Clock global é UTC e viraria o ano 3h antes no Brasil
        var currentYear = Year.now(clock.withZone(business.zone())).getValue();
        var errors = new ArrayList<FieldValidationError>();
        var yearFab = request.yearFab();
        if (yearFab < MIN_YEAR_FAB || yearFab > currentYear) {
            errors.add(new FieldValidationError("yearFab", "Ano de fabricação deve estar entre "
                    + MIN_YEAR_FAB + " e " + currentYear + "."));
        }
        // Independente da validade do yearFab, para o cliente corrigir os dois de uma vez
        if (request.yearMod() < yearFab || request.yearMod() > yearFab + 1) {
            errors.add(new FieldValidationError("yearMod",
                    "Ano do modelo deve ser o ano de fabricação ou o seguinte."));
        }
        if (!errors.isEmpty()) {
            var fields = errors.stream().map(FieldValidationError::field).toList();
            if (vehicleId == null) {
                log.warn("Cadastro de veículo recusado: {} (userId={})", fields, userId);
            } else {
                log.warn("Edição de veículo recusada: {} (userId={}, vehicleId={})", fields,
                        userId, vehicleId);
            }
            throw new RequestValidationException(List.copyOf(errors));
        }
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
