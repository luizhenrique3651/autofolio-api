package com.autofolio.vehicle;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.autofolio.config.SecurityConfig;
import com.autofolio.shared.exception.DataConflictException;
import com.autofolio.shared.exception.EntityNotFoundException;
import com.autofolio.shared.exception.FieldValidationError;
import com.autofolio.shared.exception.GlobalExceptionHandler;
import com.autofolio.shared.exception.RequestValidationException;
import com.autofolio.shared.web.PageResponse;
import com.autofolio.vehicle.domain.FuelType;
import com.autofolio.vehicle.domain.TransmissionType;
import com.autofolio.vehicle.domain.VehicleCondition;
import com.autofolio.vehicle.domain.VehicleStatus;
import com.autofolio.vehicle.dto.CreateVehicleRequest;
import com.autofolio.vehicle.dto.VehicleDetailDto;
import com.autofolio.vehicle.dto.VehicleListDto;
import com.autofolio.vehicle.dto.VehicleListFilter;
import com.autofolio.vehicle.dto.VehicleResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(VehicleController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@DisplayName("Testes de Controller - /vehicles")
class VehicleControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private VehicleService vehicleService;
    @MockBean
    private JwtDecoder jwtDecoder;

    private static RequestPostProcessor auth() {
        return jwt().jwt(token -> token.subject(USER_ID.toString()));
    }

    private static Map<String, Object> validBody() {
        var body = new HashMap<String, Object>();
        body.put("brand", "Volkswagen");
        body.put("model", "Golf GTI");
        body.put("yearFab", 2020);
        body.put("yearMod", 2021);
        body.put("km", 45_000);
        body.put("color", "Preto");
        body.put("engine", "2.0 TSI");
        body.put("transmission", "AUTOMATIC");
        body.put("fuel", "GASOLINE");
        body.put("condition", "EXCELLENT");
        body.put("askingPrice", 89900.50);
        return body;
    }

    private ResultActions send(Map<String, Object> body)
            throws Exception {
        return mockMvc.perform(post("/api/v1/vehicles").with(auth())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @Test
    @DisplayName("201 com o veículo completo e o userId do JWT")
    void shouldCreate() throws Exception {
        var id = UUID.randomUUID();
        var now = OffsetDateTime.now();
        when(vehicleService.create(eq(USER_ID), any(CreateVehicleRequest.class)))
                .thenReturn(new VehicleResponse(id, VehicleStatus.DRAFT, "Volkswagen", "Golf GTI",
                        2020, 2021, 45_000, "Preto", "2.0 TSI", TransmissionType.AUTOMATIC,
                        FuelType.GASOLINE, VehicleCondition.EXCELLENT,
                        new BigDecimal("89900.50"), null, now, now));

        send(validBody())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        Matchers.endsWith("/api/v1/vehicles/" + id)))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.askingPrice").value(89900.50))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.userId").doesNotExist());
        verify(vehicleService).create(eq(USER_ID), any(CreateVehicleRequest.class));
    }

    @Test
    @DisplayName("Sem token: 401 ProblemDetail e o service não é chamado")
    void shouldRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(PROBLEM_JSON));
        verifyNoInteractions(vehicleService);
    }

    @Test
    @DisplayName("Campos obrigatórios ausentes: 400 com errors {field, message} para cada um")
    void shouldRejectMissingFields() throws Exception {
        send(Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(11))
                .andExpect(jsonPath("$.errors[?(@.field=='brand')].message").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='askingPrice')].message").isNotEmpty())
                .andExpect(jsonPath("$.errors[?(@.field=='transmission')].message").isNotEmpty());
        verifyNoInteractions(vehicleService);
    }

    private static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("askingPrice", 0), Arguments.of("askingPrice", -1),
                Arguments.of("askingPrice", 10.123),
                Arguments.of("km", -1), Arguments.of("brand", "   "),
                Arguments.of("color", "x".repeat(51)),
                Arguments.of("description", "x".repeat(5001)));
    }

    @ParameterizedTest(name = "{0}={1}")
    @MethodSource("invalidFields")
    @DisplayName("Valor fora das regras do DTO: 400 com errors no campo")
    void shouldRejectInvalidFields(String field, Object value) throws Exception {
        var body = validBody();
        body.put(field, value);

        send(body).andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verifyNoInteractions(vehicleService);
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({"fuel,WATER", "condition,PERFECT", "transmission,1", "fuel,0"})
    @DisplayName("Enum inválido ou número no lugar do enum: 400 com o campo e valores aceitos")
    void shouldRejectInvalidEnum(String field, String value) throws Exception {
        var body = validBody();
        // Número no JSON (não string) para provar que ordinal não é aceito
        body.put(field, value.matches("\\d+") ? Integer.valueOf(value) : value);

        send(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message")
                        .value(Matchers.startsWith("Valor inválido. Valores aceitos:")));
        verifyNoInteractions(vehicleService);
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({"km,1.5", "yearFab,2020.9", "askingPrice,abc"})
    @DisplayName("Decimal onde se espera inteiro não é truncado: 400")
    void shouldRejectFloatForInteger(String field, String value) throws Exception {
        var body = validBody();
        body.put(field, value.equals("abc") ? value : Double.valueOf(value));

        send(body).andExpect(status().isBadRequest());
        verifyNoInteractions(vehicleService);
    }

    @Test
    @DisplayName("Regra de ano do service vira 400 com errors do campo")
    void shouldMapServiceValidation() throws Exception {
        when(vehicleService.create(eq(USER_ID), any(CreateVehicleRequest.class)))
                .thenThrow(new RequestValidationException(
                        List.of(new FieldValidationError("yearFab", "fora da faixa"))));

        send(validBody())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("yearFab"));
    }

    @Test
    @DisplayName("GET: repassa filtros, paginação e sort ao service e devolve PageResponse")
    void shouldList() throws Exception {
        var id = UUID.randomUUID();
        var item = new VehicleListDto(id, VehicleStatus.FOR_SALE, "Fiat", "Uno", 2010, 2010, 100,
                "Branco", TransmissionType.MANUAL, FuelType.FLEX, VehicleCondition.GOOD,
                new BigDecimal("15000.00"), OffsetDateTime.now());
        when(vehicleService.list(USER_ID, new VehicleListFilter(VehicleStatus.FOR_SALE, "Fiat",
                new BigDecimal("1000"), new BigDecimal("20000"), 1, 5, "km,asc")))
                .thenReturn(new PageResponse<>(List.of(item), 1, 5, 6, 2));

        mockMvc.perform(get("/api/v1/vehicles").with(auth()).param("status", "FOR_SALE")
                        .param("brand", "Fiat").param("minPrice", "1000")
                        .param("maxPrice", "20000").param("page", "1").param("size", "5")
                        .param("sort", "km,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].userId").doesNotExist())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @DisplayName("GET sem parâmetros: padrões page 0, size 12, sort createdAt,desc")
    void shouldListWithDefaults() throws Exception {
        when(vehicleService.list(USER_ID,
                new VehicleListFilter(null, null, null, null, 0, 12, "createdAt,desc")))
                .thenReturn(new PageResponse<>(List.of(), 0, 12, 0, 0));

        mockMvc.perform(get("/api/v1/vehicles").with(auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"status,XYZ", "minPrice,abc", "page,x", "size,1.5"})
    @DisplayName("GET com parâmetro de tipo errado: 400 com errors, sem chamar o service")
    void shouldRejectTypeMismatch(String name, String value) throws Exception {
        mockMvc.perform(get("/api/v1/vehicles").with(auth()).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value(name))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
        verifyNoInteractions(vehicleService);
    }

    @Test
    @DisplayName("GET: 400 do service (sort inválido) vira ProblemDetail com errors")
    void shouldMapListServiceValidation() throws Exception {
        when(vehicleService.list(USER_ID,
                new VehicleListFilter(null, null, null, null, 0, 12, "price,asc")))
                .thenThrow(new RequestValidationException(
                        List.of(new FieldValidationError("sort", "Ordenação inválida."))));

        mockMvc.perform(get("/api/v1/vehicles").with(auth()).param("sort", "price,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sort"));
    }

    @Test
    @DisplayName("GET sem token: 401")
    void shouldRequireAuthenticationToList() throws Exception {
        mockMvc.perform(get("/api/v1/vehicles")).andExpect(status().isUnauthorized());
        verifyNoInteractions(vehicleService);
    }

    private static final UUID VEHICLE_ID = UUID.randomUUID();
    private static final String ITEM = "/api/v1/vehicles/" + VEHICLE_ID;

    private static VehicleResponse response(VehicleStatus status) {
        var now = OffsetDateTime.now();
        return new VehicleResponse(VEHICLE_ID, status, "Volkswagen", "Golf GTI", 2020, 2021,
                45_000, "Preto", "2.0 TSI", TransmissionType.AUTOMATIC, FuelType.GASOLINE,
                VehicleCondition.EXCELLENT, new BigDecimal("89900.50"), null, now, now);
    }

    @Test
    @DisplayName("GET /{id}: 200 com fotos, despesas e custo total; sem userId")
    void shouldGetDetail() throws Exception {
        var now = OffsetDateTime.now();
        when(vehicleService.get(USER_ID, VEHICLE_ID)).thenReturn(new VehicleDetailDto(
                VEHICLE_ID, VehicleStatus.FOR_SALE, "VW", "Golf", 2020, 2021, 1, "Preto", "2.0",
                TransmissionType.CVT, FuelType.FLEX, VehicleCondition.GOOD, BigDecimal.TEN, null,
                List.of(new VehicleDetailDto.Photo(UUID.randomUUID(), "http://x/1.jpg", 0)),
                List.of(), new BigDecimal("12.50"), now, now));

        mockMvc.perform(get(ITEM).with(auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(VEHICLE_ID.toString()))
                .andExpect(jsonPath("$.photos[0].position").value(0))
                .andExpect(jsonPath("$.expenses").isArray())
                .andExpect(jsonPath("$.totalCost").value(12.50))
                .andExpect(jsonPath("$.userId").doesNotExist());
    }

    @Test
    @DisplayName("GET /{id} inexistente/alheio: 404 ProblemDetail; id malformado: 400")
    void shouldMapNotFoundAndBadId() throws Exception {
        when(vehicleService.get(USER_ID, VEHICLE_ID))
                .thenThrow(new EntityNotFoundException("Veículo não encontrado."));

        mockMvc.perform(get(ITEM).with(auth()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(get("/api/v1/vehicles/abc").with(auth()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    @DisplayName("PUT /{id}: 200 com o veículo atualizado; validação 400 não chama o service")
    void shouldUpdate() throws Exception {
        when(vehicleService.update(eq(USER_ID), eq(VEHICLE_ID), any(CreateVehicleRequest.class)))
                .thenReturn(response(VehicleStatus.DRAFT));

        mockMvc.perform(put(ITEM).with(auth()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validBody())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(VEHICLE_ID.toString()));
        mockMvc.perform(put(ITEM).with(auth()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(11));
        verify(vehicleService).update(eq(USER_ID), eq(VEHICLE_ID),
                any(CreateVehicleRequest.class));
    }

    @Test
    @DisplayName("PATCH /{id}/status: 200; 409 em transição inválida; 400 sem status ou inválido")
    void shouldChangeStatus() throws Exception {
        when(vehicleService.changeStatus(USER_ID, VEHICLE_ID, VehicleStatus.FOR_SALE))
                .thenReturn(response(VehicleStatus.FOR_SALE));
        when(vehicleService.changeStatus(USER_ID, VEHICLE_ID, VehicleStatus.SOLD))
                .thenThrow(new DataConflictException("Transição de status inválida."));

        mockMvc.perform(patch(ITEM + "/status").with(auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FOR_SALE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FOR_SALE"));
        mockMvc.perform(patch(ITEM + "/status").with(auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SOLD\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(patch(ITEM + "/status").with(auth())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"));
        mockMvc.perform(patch(ITEM + "/status").with(auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"XYZ\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    @Test
    @DisplayName("DELETE /{id}: 204 sem corpo; 409 fora de DRAFT; sem token 401")
    void shouldDelete() throws Exception {
        mockMvc.perform(delete(ITEM).with(auth()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(vehicleService).delete(USER_ID, VEHICLE_ID);

        doThrow(new DataConflictException("Só rascunho.")).when(vehicleService)
                .delete(USER_ID, VEHICLE_ID);
        mockMvc.perform(delete(ITEM).with(auth()))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(delete(ITEM)).andExpect(status().isUnauthorized());
    }
}
