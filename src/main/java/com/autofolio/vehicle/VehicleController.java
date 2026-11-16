package com.autofolio.vehicle;

import com.autofolio.config.OpenApiConfig;
import com.autofolio.shared.security.CurrentUser;
import com.autofolio.shared.web.PageResponse;
import com.autofolio.vehicle.domain.VehicleStatus;
import com.autofolio.vehicle.dto.CreateVehicleRequest;
import com.autofolio.vehicle.dto.UpdateVehicleStatusRequest;
import com.autofolio.vehicle.dto.VehicleDetailDto;
import com.autofolio.vehicle.dto.VehicleListDto;
import com.autofolio.vehicle.dto.VehicleListFilter;
import com.autofolio.vehicle.dto.VehicleResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints de veículos do usuário autenticado. O dono vem do {@code sub} do JWT.
 */
@RestController
@RequestMapping("/api/v1/vehicles")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class VehicleController {

    private final VehicleService vehicleService;

    /**
     * Cadastra um veículo.
     */
    @Operation(summary = "Cadastrar veículo",
            description = "Cria o veículo do usuário autenticado com status DRAFT (o vendedor "
                    + "publica depois). Qualquer status enviado no corpo é ignorado. yearFab entre "
                    + "1900 e o ano atual; yearMod igual a yearFab ou o seguinte; askingPrice > 0.")
    @ApiResponse(responseCode = "201",
            description = "Veículo criado, com id, status e timestamps; Location aponta para o "
                    + "recurso")
    @ApiResponse(responseCode = "400", description = "Campo obrigatório ausente ou inválido")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @PostMapping
    public ResponseEntity<VehicleResponse> create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateVehicleRequest request) {
        var created = vehicleService.create(CurrentUser.id(jwt), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    /**
     * Lista os veículos do usuário, paginados.
     */
    @Operation(summary = "Listar veículos",
            description = "Veículos ativos do usuário autenticado, sem dados de custo. Filtros "
                    + "opcionais: status, brand (igual, sem diferenciar maiúsculas), minPrice e "
                    + "maxPrice. size de 1 a 50 (padrão 12). sort: createdAt, askingPrice ou km, "
                    + "seguido de ,asc ou ,desc (padrão createdAt,desc).")
    @ApiResponse(responseCode = "200", description = "Página de veículos")
    @ApiResponse(responseCode = "400", description = "Filtro, paginação ou ordenação inválidos")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @GetMapping
    public PageResponse<VehicleListDto> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = VehicleService.DEFAULT_SORT) String sort) {
        return vehicleService.list(CurrentUser.id(jwt),
                new VehicleListFilter(status, brand, minPrice, maxPrice, page, size, sort));
    }

    /**
     * Detalhe de um veículo do usuário.
     */
    @Operation(summary = "Detalhar veículo",
            description = "Especificações, fotos ordenadas por posição, despesas vinculadas "
                    + "(lançamentos EXPENSE do caixa) e custo total (soma das despesas).")
    @ApiResponse(responseCode = "200", description = "Detalhe do veículo")
    @ApiResponse(responseCode = "400", description = "Id malformado")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @ApiResponse(responseCode = "404",
            description = "Veículo inexistente, removido ou de outro usuário")
    @GetMapping("/{id}")
    public VehicleDetailDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return vehicleService.get(CurrentUser.id(jwt), id);
    }

    /**
     * Atualiza os campos editáveis de um veículo.
     */
    @Operation(summary = "Atualizar veículo",
            description = "Substitui todos os campos editáveis (mesmas regras do cadastro). O "
                    + "status não muda aqui: use PATCH /{id}/status. "
                    + "Veículo SOLD não é editável (409).")
    @ApiResponse(responseCode = "200", description = "Veículo atualizado")
    @ApiResponse(responseCode = "400", description = "Campo obrigatório ausente ou inválido")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @ApiResponse(responseCode = "404",
            description = "Veículo inexistente, removido ou de outro usuário")
    @ApiResponse(responseCode = "409",
            description = "Veículo vendido (SOLD) não pode ser editado")
    @PutMapping("/{id}")
    public VehicleResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody CreateVehicleRequest request) {
        return vehicleService.update(CurrentUser.id(jwt), id, request);
    }

    /**
     * Troca o status de um veículo.
     */
    @Operation(summary = "Alterar status do veículo",
            description = "Transições aceitas: DRAFT→FOR_SALE, FOR_SALE→RESERVED e "
                    + "RESERVED→FOR_SALE. SOLD só pelo endpoint de venda.")
    @ApiResponse(responseCode = "200", description = "Veículo com o novo status")
    @ApiResponse(responseCode = "400", description = "Status ausente ou inválido")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @ApiResponse(responseCode = "404",
            description = "Veículo inexistente, removido ou de outro usuário")
    @ApiResponse(responseCode = "409",
            description = "Transição não permitida ou status alterado por outra requisição")
    @PatchMapping("/{id}/status")
    public VehicleResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody UpdateVehicleStatusRequest request) {
        return vehicleService.changeStatus(CurrentUser.id(jwt), id, request.status());
    }

    /**
     * Remove (soft delete) um veículo em DRAFT.
     */
    @Operation(summary = "Remover veículo",
            description = "Soft delete (deleted_at). Só veículos em DRAFT; outro status dá 409.")
    @ApiResponse(responseCode = "204", description = "Veículo removido")
    @ApiResponse(responseCode = "401",
            description = "Token ausente, inválido, ou conta desativada")
    @ApiResponse(responseCode = "404",
            description = "Veículo inexistente, já removido ou de outro usuário")
    @ApiResponse(responseCode = "409", description = "Veículo fora de DRAFT")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        vehicleService.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
