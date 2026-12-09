package com.juanbenevento.wms.warehouse.infrastructure.adapter.in.rest;

import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageWarehouseUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Rutas REST aditivas del agregado Warehouse (feature warehouse-hu-location,
 * Fase 1). Todo está acotado al tenant del contexto de seguridad; el tenantId
 * nunca se acepta como parámetro de la petición.
 */
@RestController
@RequestMapping("/api/v1/warehouses")
@RequiredArgsConstructor
@Tag(name = "2. Depósitos (Warehouses)", description = "Gestión de depósitos por tenant (warehouse-hu-location).")
public class WarehouseController {

    private final ManageWarehouseUseCase manageWarehouseUseCase;

    @Operation(summary = "Listar depósitos", description = "Depósitos del tenant autenticado.")
    @GetMapping
    public ResponseEntity<List<WarehouseResponse>> getAllWarehouses() {
        return ResponseEntity.ok(manageWarehouseUseCase.getAllWarehouses());
    }

    @Operation(summary = "Obtener depósito por id")
    @GetMapping("/{id}")
    public ResponseEntity<WarehouseResponse> getWarehouse(@PathVariable UUID id) {
        return ResponseEntity.ok(manageWarehouseUseCase.getWarehouse(id));
    }

    @Operation(summary = "Crear depósito")
    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<WarehouseResponse> createWarehouse(@RequestBody @Valid CreateWarehouseRequest request) {
        CreateWarehouseCommand command = new CreateWarehouseCommand(request.code(), request.name());
        return new ResponseEntity<>(manageWarehouseUseCase.createWarehouse(command), HttpStatus.CREATED);
    }

    // DTO Local
    public record CreateWarehouseRequest(
            @Schema(example = "DEP-01") @NotBlank String code,
            @Schema(example = "Depósito Principal") @NotBlank String name
    ) {}
}
