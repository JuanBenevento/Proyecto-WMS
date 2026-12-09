package com.juanbenevento.wms.integration;

import com.juanbenevento.wms.shared.domain.exception.DomainException;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateLocationCommand;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.LocationResponse;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageLocationUseCase;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageWarehouseUseCase;
import com.juanbenevento.wms.warehouse.domain.exception.WarehouseAlreadyExistsException;
import com.juanbenevento.wms.warehouse.domain.exception.WarehouseNotFoundException;
import com.juanbenevento.wms.warehouse.domain.model.ZoneType;
import com.juanbenevento.wms.integration.config.RequiresDocker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Feature warehouse-hu-location (T3, Fase 1) — S1, S2, S15.
 *
 * Prueba el agregado Warehouse (creación/lectura aisladas por tenant,
 * fail-closed sin contexto), las rutas REST aditivas /api/v1/warehouses,
 * la derivación de LocationType desde la zona (S2) y la dirección física
 * determinista única por warehouse.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@RequiresDocker("Requires Docker + PostgreSQL for warehouse aggregate integration tests")
@Transactional
@DisplayName("Warehouse aggregate + LocationType + dirección física (warehouse-hu-location)")
class WarehouseLocationAggregateIntegrationTest {

    private static final String TENANT_A = "tenant_a";
    private static final String TENANT_B = "tenant_b";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("wms_test")
            .withUsername("test")
            .withPassword("test")
            .withReuse(false);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private ManageWarehouseUseCase manageWarehouseUseCase;

    @Autowired
    private ManageLocationUseCase manageLocationUseCase;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId(TENANT_A);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    // ------------------------------------------------------------------
    // S1: Warehouse aggregate — create/get, único por tenant
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S1: un warehouse creado para el tenant queda persistido con su tenant y activo")
    void warehouseIsCreatedAndRetrievedForCurrentTenant() {
        WarehouseResponse created = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("DEP-01", "Depósito Principal"));

        assertThat(created.code()).isEqualTo("DEP-01");
        assertThat(created.name()).isEqualTo("Depósito Principal");
        assertThat(created.tenantId()).isEqualTo(TENANT_A);
        assertThat(created.active()).isTrue();
        assertThat(created.warehouseId()).isNotNull();

        WarehouseResponse fetched = manageWarehouseUseCase.getWarehouse(created.warehouseId());
        assertThat(fetched.warehouseId()).isEqualTo(created.warehouseId());
        assertThat(fetched.code()).isEqualTo("DEP-01");
    }

    @Test
    @DisplayName("S1: el mismo código no puede duplicarse dentro del mismo tenant")
    void duplicateCodeInSameTenantIsRejected() {
        manageWarehouseUseCase.createWarehouse(new CreateWarehouseCommand("DUP-01", "Primero"));

        assertThatThrownBy(() ->
                manageWarehouseUseCase.createWarehouse(new CreateWarehouseCommand("DUP-01", "Duplicado")))
                .isInstanceOf(WarehouseAlreadyExistsException.class);
    }

    // ------------------------------------------------------------------
    // S15: aislamiento por tenant, fail-closed
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S15: el tenant B no ve el warehouse del tenant A y puede usar el mismo código")
    void tenantsAreIsolated() {
        WarehouseResponse warehouseA = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("SHARED-CODE", "Warehouse de A"));

        TenantContext.setTenantId(TENANT_B);

        assertThat(manageWarehouseUseCase.getAllWarehouses())
                .as("el tenant B no debe ver warehouses del tenant A")
                .isEmpty();

        assertThatThrownBy(() -> manageWarehouseUseCase.getWarehouse(warehouseA.warehouseId()))
                .isInstanceOf(WarehouseNotFoundException.class);

        WarehouseResponse warehouseB = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("SHARED-CODE", "Warehouse de B"));
        assertThat(warehouseB.tenantId()).isEqualTo(TENANT_B);
        assertThat(warehouseB.warehouseId()).isNotEqualTo(warehouseA.warehouseId());
    }

    @Test
    @DisplayName("S15: sin contexto de tenant las operaciones fallan cerradas")
    void operationsFailClosedWithoutTenantContext() {
        TenantContext.clear();

        assertThatThrownBy(() -> manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("X-01", "Sin tenant")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> manageWarehouseUseCase.getAllWarehouses())
                .isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------
    // Rutas REST aditivas GET/POST /api/v1/warehouses
    // ------------------------------------------------------------------

    @Test
    @DisplayName("REST: POST /api/v1/warehouses crea y GET lista aislado por tenant")
    void restRoutesAreTenantScoped() throws Exception {
        mockMvc.perform(post("/api/v1/warehouses")
                        .with(user("admin-a").authorities(() -> "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "DEP-REST", "name": "Depósito REST"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("DEP-REST"))
                .andExpect(jsonPath("$.tenantId").value(TENANT_A));

        TenantContext.setTenantId(TENANT_B);
        mockMvc.perform(get("/api/v1/warehouses")
                        .with(SecurityMockMvcRequestPostProcessors.user("op-b")
                                .authorities(() -> "OPERATOR", () -> "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        TenantContext.setTenantId(TENANT_A);
        mockMvc.perform(get("/api/v1/warehouses")
                        .with(SecurityMockMvcRequestPostProcessors.user("op-a")
                                .authorities(() -> "OPERATOR", () -> "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("DEP-REST"));
    }

    // ------------------------------------------------------------------
    // S2: LocationType derivado de la zona, independiente de ZoneType
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S2: posición de rack → SELECTIVE; área operativa → FLOOR; zoneType no cambia")
    void locationTypeIsDerivedFromZone() {
        LocationResponse rack = manageLocationUseCase.createLocation(new CreateLocationCommand(
                "A-01-01", ZoneType.DRY_STORAGE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(1000), null));

        assertThat(rack.locationType()).isEqualTo("SELECTIVE");
        assertThat(rack.zoneType()).isEqualTo("DRY_STORAGE");
        assertThat(rack.physicalAddress()).as("sin warehouse no hay dirección completa").isNull();

        LocationResponse operational = manageLocationUseCase.createLocation(new CreateLocationCommand(
                "RECEIVING-1", ZoneType.RECEIVING_AREA,
                BigDecimal.valueOf(500), BigDecimal.valueOf(500), null));

        assertThat(operational.locationType()).isEqualTo("FLOOR");
        assertThat(operational.zoneType()).isEqualTo("RECEIVING_AREA");
    }

    // ------------------------------------------------------------------
    // S2: dirección física determinista y única por warehouse
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S2: la dirección es {warehouse}-{aisle}-{column}-{level} y única por warehouse")
    void physicalAddressIsDeterministicAndUniquePerWarehouse() {
        WarehouseResponse warehouse = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("DEP-01", "Depósito Uno"));

        LocationResponse first = manageLocationUseCase.createLocation(new CreateLocationCommand(
                "A-01-01", ZoneType.DRY_STORAGE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(1000), warehouse.warehouseId()));

        assertThat(first.physicalAddress()).isEqualTo("DEP-01-A-01-01");

        // mismas coordenadas, otro código → misma dirección → rechazada
        assertThatThrownBy(() -> manageLocationUseCase.createLocation(new CreateLocationCommand(
                "A-01-01-B", ZoneType.DRY_STORAGE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(1000), warehouse.warehouseId())))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("DEP-01-A-01-01");

        // el mismo warehouse-code en otro tenant genera direcciones independientes
        // (location_code es PK global heredada, así que se usa otro código)
        TenantContext.setTenantId(TENANT_B);
        WarehouseResponse warehouseB = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("DEP-01", "Depósito de B"));
        LocationResponse inB = manageLocationUseCase.createLocation(new CreateLocationCommand(
                "B-01-01", ZoneType.DRY_STORAGE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(1000), warehouseB.warehouseId()));
        assertThat(inB.physicalAddress()).isEqualTo("DEP-01-B-01-01");
        assertThat(inB.locationType()).isEqualTo("SELECTIVE");
    }

    @Test
    @DisplayName("S1/S15: la ubicación referencia un warehouse del propio tenant (fail-closed)")
    void locationCannotReferenceWarehouseOfAnotherTenant() {
        UUID warehouseIdOfA = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("DEP-A", "Depósito A")).warehouseId();

        TenantContext.setTenantId(TENANT_B);

        assertThatThrownBy(() -> manageLocationUseCase.createLocation(new CreateLocationCommand(
                "B-01-01", ZoneType.DRY_STORAGE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(1000), warehouseIdOfA)))
                .isInstanceOf(WarehouseNotFoundException.class);
    }
}
