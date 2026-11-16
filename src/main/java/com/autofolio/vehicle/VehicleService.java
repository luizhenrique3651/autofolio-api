package com.autofolio.vehicle;

import com.autofolio.config.BusinessProperties;
import com.autofolio.shared.exception.FieldValidationError;
import com.autofolio.shared.exception.RequestValidationException;
import com.autofolio.shared.web.PageResponse;
import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleStatus;
import com.autofolio.vehicle.dto.CreateVehicleRequest;
import com.autofolio.vehicle.dto.VehicleListDto;
import com.autofolio.vehicle.dto.VehicleListFilter;
import com.autofolio.vehicle.dto.VehicleResponse;
import com.autofolio.vehicle.repository.VehicleRepository;
import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro e listagem de veículos do usuário autenticado.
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

    private final VehicleRepository vehicleRepository;
    private final Clock clock;
    private final BusinessProperties business;

    /**
     * Cadastra o veículo do usuário, sempre como DRAFT (o vendedor publica depois), depois de
     * validar os anos contra a data atual.
     */
    @Transactional
    public VehicleResponse create(UUID userId, CreateVehicleRequest request) {
        validateYears(userId, request);
        var vehicle = Vehicle.builder()
                .userId(userId)
                .brand(request.brand().strip())
                .model(request.model().strip())
                .yearFab(request.yearFab())
                .yearMod(request.yearMod())
                .km(request.km())
                .color(request.color().strip())
                .engine(request.engine().strip())
                .transmission(request.transmission())
                .fuel(request.fuel())
                .condition(request.condition())
                .askingPrice(request.askingPrice())
                .description(blankToNull(request.description()))
                .status(VehicleStatus.DRAFT)
                .build();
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
    private void validateYears(UUID userId, CreateVehicleRequest request) {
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
            log.warn("Cadastro de veículo recusado: {} (userId={})",
                    errors.stream().map(FieldValidationError::field).toList(), userId);
            throw new RequestValidationException(List.copyOf(errors));
        }
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
