package com.juanbenevento.wms.integration;

import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveMaterialUseCase;
import com.juanbenevento.wms.inventory.application.port.out.InventoryRepositoryPort;
import com.juanbenevento.wms.inventory.application.port.out.MovementRepository;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateLocationCommand;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageLocationUseCase;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageWarehouseUseCase;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato de recepcion canonical (warehouse-hu-location, Fase 3, item 3.4).
 *
 * <p>S12: ambos flujos legales (`/inventory/receive` y `/inventory/receipts`)
 * producen el mismo modelo canonical, sin estados parciales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@RequiresDocker("Requiere Docker + PostgreSQL para pruebas de integracion de recepcion canonical")
@WithMockUser(username = "op-a", authorities = {"OPERATOR", "ADMIN"})
class ReceptionCanonicalIntegrationTest {

    private static final String TENANT_A = "tenant_a";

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
    private ReceiveMaterialUseCase receiveMaterialUseCase;

    @Autowired
    private InventoryRepositoryPort inventoryRepository;

    @Autowired
    private MovementRepository movementRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    @Test
    @DisplayName("S12: /receive y /receipts producen el mismo modelo canonical y reutilizan el lote")
    void sameCanonicalModelAndLotReuse() throws Exception {
        String locationCode = "LOC-CANON";
        createLocation(locationCode, 1000);
        insertProduct("SKU-CANON", 1.0, 0.01);

        // 1) Flujo /receive genera el lote
        TenantContext.setTenantId(TENANT_A);
        mockMvc.perform(post("/api/v1/inventory/receive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "idem-same-canonical-1")
                        .content("""
                                {"productSku":"SKU-CANON","quantity":10,"locationCode":"LOC-CANON",
                                 "batchNumber":"BATCH-CANON","expiryDate":"2030-12-31"}
                                """))
                .andExpect(status().isCreated());

        String lotId = jdbcTemplate.queryForObject(
                "SELECT i.lot_id FROM inventory_items i WHERE i.product_sku = ? AND i.location_code = ? LIMIT 1",
                String.class, "SKU-CANON", locationCode);
        assertThat(lotId).isNotNull();

        // 2) Flujo /receipts con el mismo lote -> lo reutiliza (modelo canonical unico)
        mockMvc.perform(post("/api/v1/inventory/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"lotNumber":"%s","productSku":"SKU-CANON","quantity":10,"locationCode":"LOC-CANON",
                                 "batchNumber":"BATCH-CANON","expiryDate":"2030-12-31","performedBy":"op-a"}
                                """.formatted(lotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lotNumber").value(lotId))
                .andExpect(jsonPath("$.quantity").value(10));

        // 3) Mismo modelo canonical: 2 items, 2 movimientos, un solo lote
        assertThat(countItems("SKU-CANON", locationCode)).isEqualTo(2);
        assertThat(countMovementsForLot(lotId)).isEqualTo(2L);

        // Cantidad persistida en unidad base (perfil por defecto: 1 unidad = 1 base)
        BigDecimal qty = jdbcTemplate.queryForObject(
                "SELECT quantity FROM inventory_items WHERE product_sku = ? AND location_code = ? LIMIT 1",
                BigDecimal.class, "SKU-CANON", locationCode);
        assertThat(qty).isEqualByComparingTo(BigDecimal.TEN);
    }

    @Test
    @DisplayName("S9/S13: recepcion sobre capacidad falla sin estados parciales (transaccion revertida)")
    void receptionAboveCapacityLeavesNoPartialState() throws Exception {
        String locationCode = "LOC-FULL";
        createLocation(locationCode, 0.001); // capacidad insignificante
        insertProduct("SKU-FULL", 1.0, 0.01);

        mockMvc.perform(post("/api/v1/inventory/receive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "idem-above-capacity-1")
                        .content("""
                                {"productSku":"SKU-FULL","quantity":5,"locationCode":"LOC-FULL",
                                 "batchNumber":"BATCH-FULL","expiryDate":"2030-12-31"}
                                """))
                .andExpect(status().is4xxClientError());

        // nada persistio: ni item, ni movimiento
        assertThat(countItems("SKU-FULL", locationCode)).isZero();
        assertThat(countMovementsForSku("SKU-FULL")).isZero();
    }

    @Test
    @DisplayName("S6: conversion de unidades a la unidad base del perfil de material")
    void convertsUnitsToBaseUnit() {
        insertMaterialProfile("SKU-CONV", "CAJAS",
                """
        {"KG":10.0,"UNIDADES":0.1,"CAJAS":1.0,"PALLETS":0.1}
        """, false);
        insertProduct("SKU-CONV", 1.0, 0.01);
        createLocation("LOC-CONV", 10000);

        ReceiveMaterialCommand command = new ReceiveMaterialCommand(
                "SKU-CONV", BigDecimal.valueOf(2), MaterialProfile.UnitOfMeasure.KG,
                "LOC-CONV", "BATCH-CONV", LocalDate.parse("2030-12-31"), null, null,
                null, null, null, null, null, null, "op-a");

        ReceiveMaterialResponse response = receiveMaterialUseCase.receiveMaterial(command);

        assertThat(response.baseQuantity()).isEqualByComparingTo(BigDecimal.valueOf(20)); // 2 KG x 10 cajas/kg
        assertThat(response.baseUnit()).isEqualTo(MaterialProfile.UnitOfMeasure.CAJAS);

        var item = inventoryRepository.findByLpn(response.lpn()).orElseThrow();
        assertThat(item.getQuantity()).isEqualByComparingTo(BigDecimal.valueOf(20));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void createLocation(String locationCode, double capacity) {
        WarehouseResponse warehouse = manageWarehouseUseCase.createWarehouse(
                new CreateWarehouseCommand("WH-" + locationCode, "Deposito " + locationCode));
        manageLocationUseCase.createLocation(
                new CreateLocationCommand(locationCode, ZoneType.DRY_STORAGE,
                        BigDecimal.valueOf(capacity), BigDecimal.valueOf(capacity),
                        warehouse.warehouseId()));
    }

    private int countItems(String sku, String locationCode) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM inventory_items WHERE product_sku = ? AND location_code = ?",
                Integer.class, sku, locationCode);
    }

    private long countMovementsForLot(String lotNumber) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM inventory_movements WHERE lot_number = ?", Long.class, lotNumber);
    }

    private long countMovementsForSku(String sku) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM inventory_movements im " +
                        "JOIN inventory_lots il ON im.lot_number = il.lot_number " +
                        "WHERE il.product_sku = ?", Long.class, sku);
    }

    private void insertProduct(String sku, double unitWeight, double unitVolume) {
        UUID productId = UUID.randomUUID();
        double side = Math.cbrt(unitVolume);
        jdbcTemplate.update(
                "INSERT INTO products (id, sku, name, description, width, height, depth, weight, active, tenant_id, version) " +
                        "VALUES (?, ?, ?, 'fixture', ?, ?, ?, ?, true, ?, 0)",
                productId, sku, "Producto " + sku,
                BigDecimal.valueOf(side), BigDecimal.valueOf(side), BigDecimal.valueOf(side),
                BigDecimal.valueOf(unitWeight), TENANT_A);
    }

    private void insertMaterialProfile(String sku, String baseUnit, String factorsJson, boolean lotMixingAllowed) {
        jdbcTemplate.update("""
                INSERT INTO material_profiles (product_sku, base_unit, conversion_factors, lot_mixing_allowed)
                VALUES (?, ?, ?::jsonb, ?)""",
                sku, baseUnit, factorsJson, lotMixingAllowed);
    }
}
