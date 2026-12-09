package com.juanbenevento.wms.warehouse.infrastructure.adapter.in.rest;

import com.juanbenevento.wms.warehouse.application.port.in.command.MoveHandlingUnitCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.HandlingUnitResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageHandlingUnitUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Rutas REST aditivas del agregado HandlingUnit (feature warehouse-hu-location,
 * Fase 2, S3/S10/S15). Todo está acotado al tenant del contexto de seguridad;
 * el tenantId nunca se acepta como parámetro de la petición.
 */
@RestController
@RequestMapping("/api/v1/handling-units")
@RequiredArgsConstructor
@Tag(name = "3. Unidades de manejo (Handling Units)", description = "HU/LPN: detalle, listado y movimiento (warehouse-hu-location).")
public class HandlingUnitController {

    private final ManageHandlingUnitUseCase manageHandlingUnitUseCase;

    @Operation(summary = "Listar unidades de manejo",
            description = "HUs del tenant autenticado, opcionalmente filtradas por warehouse (?warehouse=<uuid>).")
    @GetMapping
    public ResponseEntity<List<HandlingUnitResponse>> getHandlingUnits(
            @RequestParam(name = "warehouse", required = false) UUID warehouseId) {
        return ResponseEntity.ok(manageHandlingUnitUseCase.getHandlingUnits(warehouseId));
    }

    @Operation(summary = "Obtener unidad de manejo por LPN")
    @GetMapping("/{lpn}")
    public ResponseEntity<HandlingUnitResponse> getHandlingUnit(@PathVariable String lpn) {
        return ResponseEntity.ok(manageHandlingUnitUseCase.getHandlingUnit(lpn));
    }

    @Operation(summary = "Mover la HU completa",
            description = "S10: el contenido/stock no cambia; se actualiza la ubicación actual de la HU y la "
                    + "capacidad de origen/destino en la misma transacción, registrando el movimiento.")
    @PostMapping("/{lpn}/move")
    public ResponseEntity<HandlingUnitResponse> move(@PathVariable String lpn,
                                                     @RequestBody @Valid MoveHandlingUnitRequest request) {
        return ResponseEntity.ok(
                manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand(lpn, request.targetLocationCode())));
    }

    // DTO Local
    public record MoveHandlingUnitRequest(
            @Schema(example = "B-02-01-01") @NotBlank String targetLocationCode
    ) {}
}
