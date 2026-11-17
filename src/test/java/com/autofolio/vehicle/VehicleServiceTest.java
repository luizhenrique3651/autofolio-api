package com.autofolio.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.autofolio.cashflow.domain.CashFlowType;
import com.autofolio.cashflow.repository.CashFlowEntryRepository;
import com.autofolio.config.BusinessProperties;
import com.autofolio.shared.exception.DataConflictException;
import com.autofolio.shared.exception.EntityNotFoundException;
import com.autofolio.shared.exception.FieldValidationError;
import com.autofolio.shared.exception.RequestValidationException;
import com.autofolio.shared.persistence.LockTimeout;
import com.autofolio.shared.web.PageResponse;
import com.autofolio.vehicle.domain.FuelType;
import com.autofolio.vehicle.domain.TransmissionType;
import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleCondition;
import com.autofolio.vehicle.domain.VehicleStatus;
import com.autofolio.vehicle.dto.CreateVehicleRequest;
import com.autofolio.vehicle.dto.VehicleListDto;
import com.autofolio.vehicle.dto.VehicleListFilter;
import com.autofolio.vehicle.repository.VehiclePhotoRepository;
import com.autofolio.vehicle.repository.VehicleRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
@DisplayName("Testes Unitários - VehicleService")
class VehicleServiceTest {

    // Ano atual fixo em 2026
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC);
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID VEHICLE_ID = UUID.randomUUID();

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehiclePhotoRepository photoRepository;
    @Mock
    private CashFlowEntryRepository cashFlowRepository;
    @Mock
    private LockTimeout lockTimeout;
    private VehicleService service;

    @BeforeEach
    void setUp() {
        service = serviceAt(CLOCK);
    }

    private VehicleService serviceAt(Clock clock) {
        return new VehicleService(vehicleRepository, photoRepository, cashFlowRepository, clock,
                new BusinessProperties(ZoneId.of("America/Sao_Paulo")), lockTimeout);
    }

    private static CreateVehicleRequest request(int yearFab, int yearMod) {
        return new CreateVehicleRequest("  Volkswagen ", " Golf GTI", yearFab, yearMod, 45_000,
                " Preto ", "2.0 TSI", TransmissionType.AUTOMATIC, FuelType.GASOLINE,
                VehicleCondition.EXCELLENT, new BigDecimal("89900.00"), "   ");
    }

    private void echoSave() {
        when(vehicleRepository.saveAndFlush(any(Vehicle.class))).thenAnswer(call -> {
            Vehicle vehicle = call.getArgument(0);
            vehicle.setId(UUID.randomUUID());
            vehicle.setCreatedAt(OffsetDateTime.now());
            vehicle.setUpdatedAt(vehicle.getCreatedAt());
            return vehicle;
        });
    }

    @Test
    @DisplayName("Cria DRAFT do usuário, normaliza textos e loga userId e vehicleId")
    void givenValidRequest_whenCreate_thenSavesDraftOfUserAndLogs(CapturedOutput output) {
        echoSave();

        var response = service.create(USER_ID, request(2020, 2021));

        var captor = ArgumentCaptor.forClass(Vehicle.class);
        verify(vehicleRepository).saveAndFlush(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getStatus()).isEqualTo(VehicleStatus.DRAFT);
        assertThat(saved.getBrand()).isEqualTo("Volkswagen");
        assertThat(saved.getModel()).isEqualTo("Golf GTI");
        assertThat(saved.getColor()).isEqualTo("Preto");
        assertThat(saved.getDescription()).isNull();
        assertThat(saved.getAskingPrice()).isEqualByComparingTo("89900");
        assertThat(response.id()).isNotNull();
        assertThat(response.status()).isEqualTo(VehicleStatus.DRAFT);
        assertThat(response.createdAt()).isNotNull();
        assertThat(response.yearMod()).isEqualTo(2021);
        assertThat(output.getOut()).contains("userId=" + USER_ID)
                .contains("vehicleId=" + response.id());
    }

    @Test
    @DisplayName("Mantém a descrição informada, sem espaços nas pontas")
    void givenPaddedDescription_whenCreate_thenKeepsStrippedDescription() {
        echoSave();
        var withDescription = new CreateVehicleRequest("Fiat", "Uno", 2010, 2010, 0, "Branco",
                "1.0", TransmissionType.MANUAL, FuelType.FLEX, VehicleCondition.GOOD,
                BigDecimal.ONE, "  Único dono  ");

        var response = service.create(USER_ID, withDescription);

        assertThat(response.description()).isEqualTo("Único dono");
    }

    @ParameterizedTest
    @ValueSource(ints = {1900, 2026})
    @DisplayName("yearFab nos limites (1900 e ano atual) é aceito")
    void givenYearFabAtBounds_whenCreate_thenAccepts(int yearFab) {
        echoSave();

        assertThatCode(() -> service.create(USER_ID, request(yearFab, yearFab)))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {1899, 2027, 0, -5})
    @DisplayName("yearFab fora de 1900..ano atual: 400 no campo yearFab, sem gravar, com WARN")
    void givenBadYearFab_whenCreate_thenThrowsValidationOnYearFab(int yearFab,
            CapturedOutput output) {
        assertThatThrownBy(() -> service.create(USER_ID, request(yearFab, yearFab)))
                .isInstanceOfSatisfying(RequestValidationException.class, e -> {
                    assertThat(e.getErrors()).hasSize(1);
                    assertThat(e.getErrors().getFirst().field()).isEqualTo("yearFab");
                    assertThat(e.getErrors().getFirst().message())
                            .contains("1900").contains("2026");
                });

        verify(vehicleRepository, never()).saveAndFlush(any());
        assertThat(output.getOut()).contains("WARN").contains("userId=" + USER_ID);
    }

    @Test
    @DisplayName("yearMod = fab+1 é aceito, inclusive no ano atual")
    void givenYearModNextToFab_whenCreate_thenAccepts() {
        echoSave();

        assertThatCode(() -> service.create(USER_ID, request(2026, 2027)))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {2019, 2022})
    @DisplayName("yearMod antes de fab ou depois de fab+1: 400 só no campo yearMod")
    void givenYearModOutOfRange_whenCreate_thenThrowsValidationOnYearMod(int yearMod) {
        assertThatThrownBy(() -> service.create(USER_ID, request(2020, yearMod)))
                .isInstanceOfSatisfying(RequestValidationException.class, e -> {
                    assertThat(e.getErrors()).hasSize(1);
                    assertThat(e.getErrors().getFirst().field()).isEqualTo("yearMod");
                });
    }

    @Test
    @DisplayName("yearFab e yearMod inválidos são reportados juntos")
    void givenBothYearsInvalid_whenCreate_thenReportsBothErrors() {
        assertThatThrownBy(() -> service.create(USER_ID, request(1899, 2020)))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors()).extracting(FieldValidationError::field)
                                .containsExactly("yearFab", "yearMod"));
    }

    @Test
    @DisplayName("Violação de integridade do banco: WARN com userId e a exceção segue para o "
            + "handler global")
    void givenDatabaseViolation_whenCreate_thenLogsAndRethrows(CapturedOutput output) {
        var failure = new DataIntegrityViolationException("x");
        when(vehicleRepository.saveAndFlush(any(Vehicle.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.create(USER_ID, request(2020, 2020)))
                .isSameAs(failure);

        assertThat(output.getOut()).contains("recusado pelo banco")
                .contains("userId=" + USER_ID);
    }

    @Test
    @DisplayName("Virada de ano: 31/12 22h em São Paulo já é 01/01 em UTC, e o teto segue 2026")
    void givenUtcNewYearBeforeLocalMidnight_whenCreate_thenUsesBusinessZoneYear() {
        echoSave();
        // 2027-01-01T01:00Z = 2026-12-31 22:00 em São Paulo
        var newYearService = serviceAt(Clock.fixed(Instant.parse("2027-01-01T01:00:00Z"),
                ZoneOffset.UTC));

        assertThatCode(() -> newYearService.create(USER_ID, request(2026, 2026)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> newYearService.create(USER_ID, request(2027, 2027)))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors().getFirst().message()).contains("2026"));
    }

    @Test
    @DisplayName("Depois da meia-noite em São Paulo o teto passa a ser o ano novo")
    void givenLocalNewYear_whenCreate_thenAcceptsNewYear() {
        echoSave();
        // 2027-01-01T03:00Z = 2027-01-01 00:00 em São Paulo
        var newYearService = serviceAt(Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"),
                ZoneOffset.UTC));

        assertThatCode(() -> newYearService.create(USER_ID, request(2027, 2027)))
                .doesNotThrowAnyException();
    }

    // ---- Listagem

    private PageResponse<VehicleListDto> list(VehicleStatus status, String brand,
            BigDecimal minPrice, BigDecimal maxPrice, int page, int size, String sort) {
        return service.list(USER_ID,
                new VehicleListFilter(status, brand, minPrice, maxPrice, page, size, sort));
    }

    private Pageable captureList(String sort) {
        when(vehicleRepository.findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                any(Pageable.class))).thenReturn(Page.empty());
        list(null, null, null, null, 0, 12, sort);
        var captor = ArgumentCaptor.forClass(Pageable.class);
        verify(vehicleRepository).findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Lista com paginação e ordenação padrão (createdAt desc, id como desempate)")
    void givenDefaultSort_whenList_thenReturnsPageWithIdTieBreak() {
        var vehicle = Vehicle.builder().id(UUID.randomUUID()).userId(USER_ID).brand("Fiat")
                .model("Uno").color("Branco").engine("1.0").transmission(TransmissionType.MANUAL)
                .fuel(FuelType.FLEX).condition(VehicleCondition.GOOD)
                .askingPrice(BigDecimal.TEN).status(VehicleStatus.FOR_SALE).build();
        var pageable = PageRequest.of(2, 12);
        when(vehicleRepository.findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                any(Pageable.class))).thenReturn(new PageImpl<>(List.of(vehicle), pageable, 25));

        var response = list(VehicleStatus.FOR_SALE, " Fiat ",
                BigDecimal.ONE, BigDecimal.TEN, 2, 12, VehicleService.DEFAULT_SORT);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().brand()).isEqualTo("Fiat");
        assertThat(response.page()).isEqualTo(2);
        assertThat(response.size()).isEqualTo(12);
        assertThat(response.totalElements()).isEqualTo(25);
        assertThat(response.totalPages()).isEqualTo(3);
        var captor = ArgumentCaptor.forClass(Pageable.class);
        verify(vehicleRepository).findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                captor.capture());
        assertThat(captor.getValue().getSort().toList()).extracting(Sort.Order::getProperty,
                Sort.Order::getDirection).containsExactly(
                        tuple("createdAt", Sort.Direction.DESC),
                        tuple("id", Sort.Direction.ASC));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    @DisplayName("sort nulo, vazio ou em branco usa o padrão createdAt,desc")
    void givenBlankSort_whenList_thenUsesDefaultSort(String sort) {
        var order = captureList(sort).getSort().getOrderFor("createdAt");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @ParameterizedTest
    @CsvSource({"askingPrice,asc,ASC", "km,desc,DESC", "km,,ASC", "createdAt,DESC,DESC"})
    @DisplayName("Ordenação da whitelist; sem direção, asc; direção sem diferenciar maiúsculas")
    void givenAllowedSort_whenList_thenAppliesSort(String field, String direction,
            Sort.Direction expected) {
        var order = captureList(direction == null ? field : field + "," + direction)
                .getSort().getOrderFor(field);
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"price,asc", "userId,desc", "km,sideways", "km,asc,extra", ",asc",
        "user_id"})
    @DisplayName("sort fora da whitelist ou malformado: 400 e o banco não é consultado")
    void givenInvalidSort_whenList_thenThrowsValidation(String sort) {
        assertThatThrownBy(() -> list(null, null, null, null, 0, 12, sort))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors()).extracting(FieldValidationError::field)
                                .containsExactly("sort"));
        verify(vehicleRepository, never()).findAll(
                ArgumentMatchers.<Specification<Vehicle>>any(), any(Pageable.class));
    }

    @ParameterizedTest
    @CsvSource({"-1,12,page", "0,0,size", "0,51,size", "0,-5,size"})
    @DisplayName("page negativo e size fora de 1..50: 400 com o campo")
    void givenInvalidPaging_whenList_thenThrowsValidation(int page, int size, String field) {
        var defaultSort = VehicleService.DEFAULT_SORT;
        assertThatThrownBy(() -> list(null, null, null, null, page, size,
                defaultSort)).isInstanceOfSatisfying(RequestValidationException.class,
                        e -> assertThat(e.getErrors()).extracting(FieldValidationError::field)
                                .containsExactly(field));
    }

    @ParameterizedTest
    @CsvSource({"50000000,50", "2147483647,2", "43000000,50"})
    @DisplayName("Offset (page * size) acima de Integer.MAX_VALUE: 400 em page, sem banco")
    void givenOffsetOverflow_whenList_thenThrowsValidationOnPage(int page, int size) {
        assertThatThrownBy(() -> list(null, null, null, null, page, size,
                VehicleService.DEFAULT_SORT))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors()).extracting(FieldValidationError::field)
                                .containsExactly("page"));
        verify(vehicleRepository, never()).findAll(
                ArgumentMatchers.<Specification<Vehicle>>any(), any(Pageable.class));
    }

    @Test
    @DisplayName("Último offset válido (page * size = Integer.MAX_VALUE - 1) é aceito")
    void givenLargestValidOffset_whenList_thenAccepts() {
        when(vehicleRepository.findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                any(Pageable.class))).thenReturn(Page.empty());
        assertThatCode(() -> list(null, null, null, null, 2_147_483_646, 1,
                VehicleService.DEFAULT_SORT)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("size = 50 (máximo) é aceito")
    void givenMaxSize_whenList_thenAccepts() {
        when(vehicleRepository.findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                any(Pageable.class))).thenReturn(Page.empty());
        assertThatCode(() -> list(null, null, null, null, 0, 50,
                VehicleService.DEFAULT_SORT)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("minPrice maior que maxPrice: 400 e todos os erros juntos")
    void givenInvertedPriceRange_whenList_thenThrowsAllErrors(CapturedOutput output) {
        assertThatThrownBy(() -> list(null, null, BigDecimal.TEN,
                BigDecimal.ONE, -1, 12, "x"))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors()).extracting(FieldValidationError::field)
                                .containsExactly("page", "minPrice", "sort"));
        assertThat(output.getOut()).contains("userId=" + USER_ID);
    }

    @Test
    @DisplayName("Filtros opcionais em branco (brand vazio) são ignorados sem erro")
    void givenBlankBrand_whenList_thenIgnoresFilter() {
        when(vehicleRepository.findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                any(Pageable.class))).thenReturn(Page.empty());
        assertThatCode(() -> list(null, "  ", null, null, 0, 12,
                VehicleService.DEFAULT_SORT)).doesNotThrowAnyException();
        verify(vehicleRepository).findAll(ArgumentMatchers.<Specification<Vehicle>>any(),
                eq(PageRequest.of(0, 12,
                        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))));
    }

    private static Vehicle stored(VehicleStatus status) {
        var vehicle = new Vehicle();
        vehicle.setId(VEHICLE_ID);
        vehicle.setUserId(USER_ID);
        vehicle.setStatus(status);
        vehicle.setBrand("Fiat");
        vehicle.setModel("Uno");
        vehicle.setAskingPrice(BigDecimal.TEN);
        return vehicle;
    }

    @Test
    @DisplayName("Detalhe: devolve fotos, despesas e custo total somado no banco")
    void givenOwnedVehicle_whenGet_thenReturnsDetailWithTotalCost() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.FOR_SALE)));
        when(photoRepository.findByVehicleIdOrderByPositionAscIdAsc(VEHICLE_ID))
                .thenReturn(List.of());
        when(cashFlowRepository.findByVehicleIdAndUserIdAndTypeOrderByEntryDateDescIdAsc(
                VEHICLE_ID, USER_ID, CashFlowType.EXPENSE)).thenReturn(List.of());
        when(cashFlowRepository.sumAmount(VEHICLE_ID, USER_ID, CashFlowType.EXPENSE))
                .thenReturn(new BigDecimal("1500.50"));

        var detail = service.get(USER_ID, VEHICLE_ID);

        assertThat(detail.id()).isEqualTo(VEHICLE_ID);
        assertThat(detail.status()).isEqualTo(VehicleStatus.FOR_SALE);
        assertThat(detail.totalCost()).isEqualByComparingTo("1500.50");
        assertThat(detail.photos()).isEmpty();
        assertThat(detail.expenses()).isEmpty();
    }

    @Test
    @DisplayName("Detalhe sem despesas: custo total zero")
    void givenNoExpenses_whenGet_thenTotalCostIsZero() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.DRAFT)));

        assertThat(service.get(USER_ID, VEHICLE_ID).totalCost()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Detalhe de veículo inexistente, removido ou alheio: 404 com WARN sem PII")
    void givenMissingVehicle_whenGet_thenThrowsNotFound(CapturedOutput output) {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(USER_ID, VEHICLE_ID))
                .isInstanceOf(EntityNotFoundException.class);
        assertThat(output.getOut()).contains("userId=" + USER_ID)
                .contains("vehicleId=" + VEHICLE_ID);
        verifyNoInteractions(photoRepository, cashFlowRepository);
    }

    @Test
    @DisplayName("PUT: trava a linha, aplica todos os campos normalizados e mantém o status")
    void givenOwnedVehicle_whenUpdate_thenAppliesFieldsAndKeepsStatus(CapturedOutput output) {
        var vehicle = stored(VehicleStatus.RESERVED);
        when(vehicleRepository.findActiveForUpdate(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(vehicle));
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        var response = service.update(USER_ID, VEHICLE_ID, request(2020, 2021));

        var order = inOrder(lockTimeout, vehicleRepository);
        order.verify(lockTimeout).apply();
        order.verify(vehicleRepository).findActiveForUpdate(VEHICLE_ID, USER_ID);
        assertThat(vehicle.getBrand()).isEqualTo("Volkswagen");
        assertThat(vehicle.getModel()).isEqualTo("Golf GTI");
        assertThat(vehicle.getYearMod()).isEqualTo(2021);
        assertThat(vehicle.getDescription()).isNull();
        assertThat(response.status()).isEqualTo(VehicleStatus.RESERVED);
        assertThat(response.askingPrice()).isEqualByComparingTo("89900");
        assertThat(output.getOut()).contains("vehicleId=" + VEHICLE_ID);
    }

    @Test
    @DisplayName("PUT em veículo SOLD: 409, WARN com userId, vehicleId e status, sem salvar")
    void givenSoldVehicle_whenUpdate_thenThrowsConflict(CapturedOutput output) {
        when(vehicleRepository.findActiveForUpdate(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.SOLD)));

        assertThatThrownBy(() -> service.update(USER_ID, VEHICLE_ID, request(2020, 2021)))
                .isInstanceOf(DataConflictException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
        assertThat(output.getOut()).contains("userId=" + USER_ID)
                .contains("vehicleId=" + VEHICLE_ID).contains("status=SOLD");
    }

    @Test
    @DisplayName("PUT com ano inválido: log de Edição com userId e vehicleId")
    void givenInvalidYear_whenUpdate_thenLogsEdition(CapturedOutput output) {
        assertThatThrownBy(() -> service.update(USER_ID, VEHICLE_ID, request(1899, 1899)))
                .isInstanceOf(RequestValidationException.class);
        assertThat(output.getOut()).contains("Edição de veículo recusada")
                .contains("userId=" + USER_ID).contains("vehicleId=" + VEHICLE_ID)
                .doesNotContain("Cadastro de veículo recusado");
    }

    @Test
    @DisplayName("PUT com ano inválido: 400 sem tocar o banco")
    void givenInvalidYear_whenUpdate_thenDoesNotTouchRepository() {
        assertThatThrownBy(() -> service.update(USER_ID, VEHICLE_ID, request(1899, 1899)))
                .isInstanceOf(RequestValidationException.class);
        verifyNoInteractions(vehicleRepository);
    }

    @Test
    @DisplayName("PUT de veículo inexistente, removido ou alheio: 404")
    void givenMissingVehicle_whenUpdate_thenThrowsNotFound() {
        when(vehicleRepository.findActiveForUpdate(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(USER_ID, VEHICLE_ID, request(2020, 2021)))
                .isInstanceOf(EntityNotFoundException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("PUT: violação do banco é logada com userId e relançada")
    void givenDatabaseViolation_whenUpdate_thenLogsAndRethrows(CapturedOutput output) {
        var vehicle = stored(VehicleStatus.DRAFT);
        when(vehicleRepository.findActiveForUpdate(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(vehicle));
        when(vehicleRepository.saveAndFlush(vehicle))
                .thenThrow(new DataIntegrityViolationException("x"));

        assertThatThrownBy(() -> service.update(USER_ID, VEHICLE_ID, request(2020, 2021)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(output.getOut()).contains("userId=" + USER_ID);
    }

    @ParameterizedTest
    @CsvSource({"DRAFT,FOR_SALE", "FOR_SALE,RESERVED", "RESERVED,FOR_SALE"})
    @DisplayName("PATCH status: transições permitidas fazem UPDATE condicional ao status lido")
    void givenAllowedMove_whenChangeStatus_thenUpdatesStatus(VehicleStatus from, VehicleStatus to) {
        var before = stored(from);
        var after = stored(to);
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(before)).thenReturn(Optional.of(after));
        when(vehicleRepository.updateStatus(eq(VEHICLE_ID), eq(USER_ID), eq(from), eq(to),
                any(OffsetDateTime.class))).thenReturn(1);

        var response = service.changeStatus(USER_ID, VEHICLE_ID, to);

        assertThat(response.status()).isEqualTo(to);
    }

    @ParameterizedTest
    @CsvSource({"DRAFT,RESERVED", "DRAFT,SOLD", "DRAFT,DRAFT", "FOR_SALE,DRAFT",
        "FOR_SALE,SOLD", "FOR_SALE,FOR_SALE", "RESERVED,DRAFT", "RESERVED,SOLD",
        "RESERVED,RESERVED", "SOLD,DRAFT", "SOLD,FOR_SALE", "SOLD,RESERVED", "SOLD,SOLD"})
    @DisplayName("PATCH status: transição inválida (inclusive SOLD) é 409 e não escreve")
    void givenBadMove_whenChangeStatus_thenThrowsConflict(VehicleStatus from, VehicleStatus to,
            CapturedOutput output) {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(from)));

        assertThatThrownBy(() -> service.changeStatus(USER_ID, VEHICLE_ID, to))
                .isInstanceOf(DataConflictException.class);
        verify(vehicleRepository, never()).updateStatus(any(), any(), any(), any(), any());
        assertThat(output.getOut()).contains("userId=" + USER_ID);
    }

    @Test
    @DisplayName("PATCH status para SOLD explica que só a venda faz isso")
    void givenTargetSold_whenChangeStatus_thenMessageMentionsSale() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.RESERVED)));

        assertThatThrownBy(() -> service.changeStatus(USER_ID, VEHICLE_ID, VehicleStatus.SOLD))
                .hasMessageContaining("venda");
    }

    @Test
    @DisplayName("PATCH status de veículo inexistente, removido ou alheio: 404")
    void givenMissingVehicle_whenChangeStatus_thenThrowsNotFound() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeStatus(USER_ID, VEHICLE_ID,
                VehicleStatus.FOR_SALE)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("PATCH status em corrida: status mudou no meio = 409; removido no meio = 404")
    void givenLostRace_whenChangeStatus_thenConflictOrNotFound(CapturedOutput output) {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.DRAFT)))
                .thenReturn(Optional.of(stored(VehicleStatus.FOR_SALE)))
                .thenReturn(Optional.of(stored(VehicleStatus.DRAFT)))
                .thenReturn(Optional.empty());
        when(vehicleRepository.updateStatus(any(), any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.changeStatus(USER_ID, VEHICLE_ID,
                VehicleStatus.FOR_SALE)).isInstanceOf(DataConflictException.class);
        assertThat(output.getOut()).contains("mudou no meio");
        assertThatThrownBy(() -> service.changeStatus(USER_ID, VEHICLE_ID,
                VehicleStatus.FOR_SALE)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("DELETE de DRAFT: soft delete condicional, loga userId e vehicleId")
    void givenDraftVehicle_whenDelete_thenSoftDeletes(CapturedOutput output) {
        when(vehicleRepository.softDeleteDraft(eq(VEHICLE_ID), eq(USER_ID),
                any(OffsetDateTime.class))).thenReturn(1);

        service.delete(USER_ID, VEHICLE_ID);

        verify(vehicleRepository, never()).findByIdAndUserIdAndDeletedAtIsNull(any(), any());
        assertThat(output.getOut()).contains("vehicleId=" + VEHICLE_ID);
    }

    @ParameterizedTest
    @EnumSource(value = VehicleStatus.class, names = "DRAFT", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("DELETE fora de DRAFT: 409")
    void givenNonDraft_whenDelete_thenThrowsConflict(VehicleStatus status, CapturedOutput output) {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(status)));

        assertThatThrownBy(() -> service.delete(USER_ID, VEHICLE_ID))
                .isInstanceOf(DataConflictException.class);
        assertThat(output.getOut()).contains("status " + status);
    }

    @Test
    @DisplayName("DELETE de veículo inexistente, removido ou alheio: 404")
    void givenMissingVehicle_whenDelete_thenThrowsNotFound() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(USER_ID, VEHICLE_ID))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // ---- Veículo de outro usuário: 404, igual a inexistente (ADR-003)

    @Test
    @DisplayName("Veículo de outro usuário no GET: busca pelo dono e responde 404")
    void givenVehicleOfAnotherUser_whenGet_thenThrowsNotFound() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, OTHER_USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(OTHER_USER_ID, VEHICLE_ID))
                .isInstanceOf(EntityNotFoundException.class);
        verify(vehicleRepository).findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, OTHER_USER_ID);
    }

    @Test
    @DisplayName("Veículo de outro usuário no PUT: 404 e nada é salvo")
    void givenVehicleOfAnotherUser_whenUpdate_thenThrowsNotFound() {
        when(vehicleRepository.findActiveForUpdate(VEHICLE_ID, OTHER_USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(OTHER_USER_ID, VEHICLE_ID, request(2020, 2021)))
                .isInstanceOf(EntityNotFoundException.class);
        verify(vehicleRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Veículo de outro usuário no PATCH de status: 404 e nada é escrito")
    void givenVehicleOfAnotherUser_whenChangeStatus_thenThrowsNotFound() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, OTHER_USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeStatus(OTHER_USER_ID, VEHICLE_ID,
                VehicleStatus.FOR_SALE)).isInstanceOf(EntityNotFoundException.class);
        verify(vehicleRepository, never()).updateStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Veículo de outro usuário no DELETE: 404, não 409")
    void givenVehicleOfAnotherUser_whenDelete_thenThrowsNotFound() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, OTHER_USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OTHER_USER_ID, VEHICLE_ID))
                .isInstanceOf(EntityNotFoundException.class);
        verify(vehicleRepository).softDeleteDraft(eq(VEHICLE_ID), eq(OTHER_USER_ID),
                any(OffsetDateTime.class));
    }

    @Test
    @DisplayName("DELETE de veículo SOLD: 409 e a mensagem manda usar rascunho")
    void givenSoldVehicle_whenDelete_thenThrowsConflict() {
        when(vehicleRepository.findByIdAndUserIdAndDeletedAtIsNull(VEHICLE_ID, USER_ID))
                .thenReturn(Optional.of(stored(VehicleStatus.SOLD)));

        assertThatThrownBy(() -> service.delete(USER_ID, VEHICLE_ID))
                .isInstanceOf(DataConflictException.class).hasMessageContaining("DRAFT");
    }
}
