package com.juanbenevento.wms.integration;

import com.juanbenevento.wms.inventory.application.port.out.MovementRepository;
import com.juanbenevento.wms.inventory.application.service.InboundService;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveInventoryCommand;
import com.juanbenevento.wms.inventory.domain.model.InventoryMovement;
import com.juanbenevento.wms.inventory.domain.model.MovementType;
import com.juanbenevento.wms.inventory.application.port.out.InventoryRepositoryPort;
import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.shared.domain.valueobject.Dimensions;
import com.juanbenevento.wms.shared.domain.exception.DomainException;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateLocationCommand;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.LocationResponse;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageLocationUseCase;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageWarehouseUseCase;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageHandlingUnitUseCase;
import com.juanbenevento.wms.warehouse.application.port.in.command.MoveHandlingUnitCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.HandlingUnitResponse;
import com.juanbenevento.wms.warehouse.domain.exception.HandlingUnitNotFoundException;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Feature warehouse-hu-location (T4, Fase 2) — S3, S10, S13, S15.
 *
 * Integra el agregado HandlingUnit: rutas REST aditivas tenant-scoped,
 * movimiento de la HU completa con capacidad de origen/destino en la misma
 * transacción, registro del movimiento de reubicación, aislamiento por
 * tenant y recepciones concurrentes sobre la misma ubicación.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@RequiresDocker("Requires Docker + PostgreSQL for HU integration tests")
@DisplayName("HandlingUnit: homogeneidad, movimiento, capacidad y aislamiento (warehouse-hu-location)")
class HandlingUnitIntegrationTest {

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
    private ManageHandlingUnitUseCase manageHandlingUnitUseCase;

    @Autowired
    private InventoryRepositoryPort inventoryRepository;

    @Autowired
    private MovementRepository movementRepository;

    @Autowired
    private InboundService inboundService;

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

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private WarehouseResponse createWarehouse(String code) {
        return manageWarehouseUseCase.createWarehouse(new CreateWarehouseCommand(code, "Depósito " + code));
    }

    private LocationResponse createLocation(String code, UUID warehouseId, double max) {
        return manageLocationUseCase.createLocation(new CreateLocationCommand(
                code, com.juanbenevento.wms.warehouse.domain.model.ZoneType.DRY_STORAGE,
                BigDecimal.valueOf((long) max), BigDecimal.valueOf((long) max), warehouseId));
    }

    /** Producto con peso/volumen unitario configurable, insertado por SQL para el fixture. */
    private UUID insertProduct(String sku, double unitWeight, double unitVolume) {
        UUID productId = UUID.randomUUID();
        double side = Math.cbrt(unitVolume);
        jdbcTemplate.update(
                "INSERT INTO products (id, sku, name, description, width, height, depth, weight, active, tenant_id, version) "
                        + "VALUES (?, ?, ?, 'fixture', ?, ?, ?, ?, true, ?, 0)",
                productId, sku, "Producto " + sku,
                BigDecimal.valueOf(side), BigDecimal.valueOf(side), BigDecimal.valueOf(side),
                BigDecimal.valueOf(unitWeight), TENANT_A);
        return productId;
    }

    private void insertLot(String lotNumber, String sku) {
        jdbcTemplate.update(
                "INSERT INTO inventory_lots (lot_number, product_sku, batch_number, status, created_at, updated_at) "
                        + "VALUES (?, ?, 'BATCH-1', 'ACTIVE', now(), now())",
                lotNumber, sku);
    }

    private UUID insertHandlingUnit(String lpn, UUID warehouseId, String locationCode) {
        UUID huId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO handling_units (hu_id, lpn, warehouse_id, current_location_code, status, tenant_id, version) "
                        + "VALUES (?, ?, ?, ?, 'STORED', ?, 0)",
                huId, lpn, warehouseId, locationCode, TENANT_A);
        return huId;
    }

    private void insertInventoryItem(String lpn, String sku, String quantity, UUID huId, String lotId, String locationCode) {
        jdbcTemplate.update(
                "INSERT INTO inventory_items (lpn, product_sku, quantity, batch_number, status, location_code, tenant_id, version, id, hu_id, lot_id) "
                        + "VALUES (?, ?, ?, 'BATCH-1', 'AVAILABLE', ?, ?, 0, ?, ?, ?)",
                lpn, sku, new BigDecimal(quantity), locationCode, TENANT_A, UUID.randomUUID(), huId, lotId);
    }

    private BigDecimal locationWeight(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT current_weight FROM locations WHERE location_code = ?", BigDecimal.class, code);
    }

    /** Recalcula la capacidad como lo haría V5 (stock real join products) tras insertar items por SQL. */
    private void recomputeLocationCapacity(String code) {
        jdbcTemplate.update(
                "UPDATE locations l SET "
                        + "current_weight = COALESCE((SELECT SUM(i.quantity * COALESCE(p.weight, 0)) "
                        + "    FROM inventory_items i JOIN products p ON p.sku = i.product_sku "
                        + "    WHERE i.location_code = l.location_code), 0), "
                        + "current_volume = COALESCE((SELECT SUM(i.quantity * COALESCE(p.width, 0) * COALESCE(p.height, 0) * COALESCE(p.depth, 0)) "
                        + "    FROM inventory_items i JOIN products p ON p.sku = i.product_sku "
                        + "    WHERE i.location_code = l.location_code), 0) "
                        + "WHERE l.location_code = ?", code);
    }

    private BigDecimal locationVolume(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT current_volume FROM locations WHERE location_code = ?", BigDecimal.class, code);
    }

    // ------------------------------------------------------------------
    // S10/S13: movimiento de la HU completa con capacidad consistente
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S10/S13: mover la HU actualiza su ubicación, restaura el origen y carga el destino en la misma transacción")
    void moveUpdatesHuAndBothLocationCapacities() {
        WarehouseResponse warehouse = createWarehouse("DEP-MOVE");
        createLocation("M-01-01", warehouse.warehouseId(), 1000);
        createLocation("M-01-02", warehouse.warehouseId(), 1000);

        insertProduct("SKU-MOVE-1", 10.0, 1.0);
        insertLot("LOT-MOVE-1", "SKU-MOVE-1");
        UUID huId = insertHandlingUnit("LPN-MOVE0001", warehouse.warehouseId(), "M-01-01");
        insertInventoryItem("LPN-MOVE0001", "SKU-MOVE-1", "2", huId, "LOT-MOVE-1", "M-01-01");
        recomputeLocationCapacity("M-01-01");
        recomputeLocationCapacity("M-01-02");

        BigDecimal originWeightBefore = locationWeight("M-01-01");
        BigDecimal destWeightBefore = locationWeight("M-01-02");
        BigDecimal originVolumeBefore = locationVolume("M-01-01");
        BigDecimal destVolumeBefore = locationVolume("M-01-02");

        assertThat(originWeightBefore).as("fixture: V5 recalculó la capacidad desde el stock")
                .isEqualByComparingTo("20");

        HandlingUnitResponse moved = manageHandlingUnitUseCase.move(
                new MoveHandlingUnitCommand("LPN-MOVE0001", "M-01-02"));

        assertThat(moved.currentLocationCode()).isEqualTo("M-01-02");
        assertThat(moved.status()).isEqualTo("STORED");

        // S13: origen restaurado a su baseline (sin la HU) y destino incrementado
        assertThat(locationWeight("M-01-01")).isEqualByComparingTo(originWeightBefore.subtract(new BigDecimal("20")));
        assertThat(locationVolume("M-01-01")).isEqualByComparingTo(originVolumeBefore.subtract(new BigDecimal("2")));
        assertThat(locationWeight("M-01-02")).isEqualByComparingTo(destWeightBefore.add(new BigDecimal("20")));
        assertThat(locationVolume("M-01-02")).isEqualByComparingTo(destVolumeBefore.add(new BigDecimal("2")));
    }

    @Test
    @DisplayName("S10: el movimiento deja el stock intacto y registra un movimiento de reubicación")
    void moveKeepsStockIntactAndRecordsMovement() {
        WarehouseResponse warehouse = createWarehouse("DEP-STOCK");
        createLocation("S-01-01", warehouse.warehouseId(), 1000);
        createLocation("S-01-02", warehouse.warehouseId(), 1000);

        insertProduct("SKU-STOCK-1", 5.0, 2.0);
        insertLot("LOT-STOCK-1", "SKU-STOCK-1");
        UUID huId = insertHandlingUnit("LPN-STCK0001", warehouse.warehouseId(), "S-01-01");
        insertInventoryItem("LPN-STCK0001", "SKU-STOCK-1", "4", huId, "LOT-STOCK-1", "S-01-01");
        recomputeLocationCapacity("S-01-01");
        recomputeLocationCapacity("S-01-02");

        int movementsBefore = countMovements("LOT-STOCK-1");

        manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand("LPN-STCK0001", "S-01-02"));

        // el stock no cambió dueño ni lote (fila intacta)
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT lpn, product_sku, quantity, lot_id, hu_id, location_code FROM inventory_items WHERE lpn = 'LPN-STCK0001'");
        assertThat(row.get("product_sku")).isEqualTo("SKU-STOCK-1");
        assertThat(((BigDecimal) row.get("quantity"))).isEqualByComparingTo("4");
        assertThat(row.get("lot_id")).isEqualTo("LOT-STOCK-1");
        assertThat(row.get("hu_id")).isEqualTo(huId);

        // y quedó registrado el movimiento de reubicación
        List<InventoryMovement> movements = movementRepository.findByLotNumber("LOT-STOCK-1");
        assertThat(movements).as("debe existir un movimiento por la reubicación").hasSize(movementsBefore + 1);
        InventoryMovement transfer = movements.get(movements.size() - 1);
        assertThat(transfer.getType()).isEqualTo(MovementType.TRANSFER);
        assertThat(transfer.getFromLocation()).isEqualTo("S-01-01");
        assertThat(transfer.getToLocation()).isEqualTo("S-01-02");
    }

    @Test
    @DisplayName("S10: mover una HU inexistente, hacia una ubicación inexistente o a su misma ubicación falla sin cambios")
    void moveRejectsInvalidTargets() {
        WarehouseResponse warehouse = createWarehouse("DEP-INVAL");
        createLocation("I-01-01", warehouse.warehouseId(), 1000);

        insertProduct("SKU-INVAL-1", 5.0, 1.0);
        insertHandlingUnit("LPN-INVAL001", warehouse.warehouseId(), "I-01-01");
        // contenido lo dejamos vacío: el rechazo no depende del contenido

        assertThatThrownBy(() -> manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand("LPN-NOEXIST", "I-01-01")))
                .isInstanceOf(HandlingUnitNotFoundException.class);

        assertThatThrownBy(() -> manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand("LPN-INVAL001", "NO-EXISTS")))
                .isInstanceOf(DomainException.class);

        assertThatThrownBy(() -> manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand("LPN-INVAL001", "I-01-01")))
                .isInstanceOf(DomainException.class);

        assertThat(locationWeight("I-01-01")).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------
    // S13: recepciones concurrentes sobre la misma ubicación
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S13: dos recepciones concurrentes por encima de capacidad — exactamente una tiene éxito")
    void concurrentReceptionsAboveCapacityAllowExactlyOne() throws Exception {
        createLocation("C-01-01", createWarehouse("DEP-CONC").warehouseId(), 100);
        insertProduct("SKU-CONC-1", 80.0, 1.0);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger successes = new AtomicInteger();
        List<String> errors = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

        Runnable reception = () -> {
            TenantContext.setTenantId(TENANT_A);
            try {
                start.await();
                inboundService.receiveInventory(new ReceiveInventoryCommand(
                        "SKU-CONC-1", new BigDecimal("1"), "C-01-01", "BATCH-C", null));
                successes.incrementAndGet();
            } catch (Exception e) {
                errors.add(e.getClass().getSimpleName() + ": " + e.getMessage());
            } finally {
                TenantContext.clear();
                done.countDown();
            }
        };

        pool.submit(reception);
        pool.submit(reception);
        start.countDown();
        assertThat(done.await(60, TimeUnit.SECONDS)).as("las recepciones deben terminar").isTrue();
        pool.shutdown();

        assertThat(successes.get()).as("exactamente una recepción debe tener éxito; errores: %s", errors).isEqualTo(1);
        assertThat(errors).hasSize(1);
        assertThat(locationWeight("C-01-01"))
                .as("la ocupación final debe corresponder a una sola recepción")
                .isEqualByComparingTo("80");
        assertThat(locationVolume("C-01-01")).isEqualByComparingTo("1");
        Integer items = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM inventory_items WHERE location_code = 'C-01-01' AND product_sku = 'SKU-CONC-1'",
                Integer.class);
        assertThat(items).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // S15: aislamiento por tenant en las rutas nuevas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S15: el tenant B no ve ni puede mover las HUs del tenant A (dominio y REST)")
    void tenantIsolationForHandlingUnits() throws Exception {
        WarehouseResponse warehouse = createWarehouse("DEP-ISO");
        createLocation("T-01-01", warehouse.warehouseId(), 1000);
        createLocation("T-01-02", warehouse.warehouseId(), 1000);

        insertProduct("SKU-ISO-1", 1.0, 1.0);
        insertHandlingUnit("LPN-ISO00001", warehouse.warehouseId(), "T-01-01");

        // Dominio
        TenantContext.setTenantId(TENANT_B);
        assertThat(manageHandlingUnitUseCase.getHandlingUnits(null)).isEmpty();
        assertThat(manageHandlingUnitUseCase.getHandlingUnits(warehouse.warehouseId())).isEmpty();
        assertThatThrownBy(() -> manageHandlingUnitUseCase.getHandlingUnit("LPN-ISO00001"))
                .isInstanceOf(HandlingUnitNotFoundException.class);
        assertThatThrownBy(() -> manageHandlingUnitUseCase.move(new MoveHandlingUnitCommand("LPN-ISO00001", "T-01-02")))
                .isInstanceOf(HandlingUnitNotFoundException.class);

        // REST: el listado del tenant B no incluye la HU del tenant A
        // (JwtAuthenticationFilter limpia el ThreadLocal tras cada request;
        // se restablece el contexto antes de cada llamada REST)
        TenantContext.setTenantId(TENANT_B);
        mockMvc.perform(get("/api/v1/handling-units")
                        .with(SecurityMockMvcRequestPostProcessors.user("op-b")
                                .authorities(() -> "OPERATOR", () -> "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        TenantContext.setTenantId(TENANT_A);
        mockMvc.perform(get("/api/v1/handling-units")
                        .with(SecurityMockMvcRequestPostProcessors.user("op-a")
                                .authorities(() -> "OPERATOR", () -> "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.lpn == 'LPN-ISO00001')].lpn").value("LPN-ISO00001"))
                .andExpect(jsonPath("$[?(@.lpn == 'LPN-ISO00001')].currentLocationCode").value("T-01-01"))
                .andExpect(jsonPath("$[?(@.lpn == 'LPN-ISO00001')].status").value("STORED"));
    }

    @Test
    @DisplayName("S15: sin contexto de tenant las operaciones de HU fallan cerradas")
    void handlingUnitOperationsFailClosedWithoutTenant() {
        TenantContext.clear();

        assertThatThrownBy(() -> manageHandlingUnitUseCase.getHandlingUnits(null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> manageHandlingUnitUseCase.getHandlingUnit("LPN-A1B2C3D4"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("REST: GET detalle y POST move sobre /api/v1/handling-units quedan acotados al tenant")
    void restDetailAndMoveRoutes() throws Exception {
        WarehouseResponse warehouse = createWarehouse("DEP-REST");
        createLocation("R-01-01", warehouse.warehouseId(), 1000);
        createLocation("R-01-02", warehouse.warehouseId(), 1000);

        insertProduct("SKU-REST-1", 2.0, 1.0);
        insertHandlingUnit("LPN-REST0001", warehouse.warehouseId(), "R-01-01");

        TenantContext.setTenantId(TENANT_A);
        mockMvc.perform(get("/api/v1/handling-units/LPN-REST0001")
                        .with(user("op-a").authorities(() -> "OPERATOR", () -> "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lpn").value("LPN-REST0001"))
                .andExpect(jsonPath("$.status").value("STORED"));

        TenantContext.setTenantId(TENANT_A);
        mockMvc.perform(post("/api/v1/handling-units/LPN-REST0001/move")
                        .with(user("op-a").authorities(() -> "OPERATOR", () -> "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetLocationCode": "R-01-02"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lpn").value("LPN-REST0001"))
                .andExpect(jsonPath("$.currentLocationCode").value("R-01-02"));

        // el movimiento también actualizó la capacidad en la misma transacción
        assertThat(locationWeight("R-01-02")).isEqualByComparingTo("0"); // contenido vacío → delta 0
        assertThat(locationWeight("R-01-01")).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------
    // S3 (2.2): InventoryItem con FK a HU y lote
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S3: un InventoryItem persistido conserva su FK a HU y a lote en el roundtrip")
    void inventoryItemRoundTripsHuAndLotForeignKeys() {
        WarehouseResponse warehouse = createWarehouse("DEP-FK");
        createLocation("F-01-01", warehouse.warehouseId(), 1000);

        // la FK hu_id exige que la HU exista (cadena canónica)
        UUID huId = insertHandlingUnit("LPN-FK0000001", warehouse.warehouseId(), "F-01-01");
        insertLot("LOT-FK-1", "SKU-FK-1");

        Product product = new Product(UUID.randomUUID(), "SKU-FK-1", "Producto FK", "Desc",
                new Dimensions(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.TEN), 1L);

        com.juanbenevento.wms.inventory.domain.model.InventoryItem item =
                com.juanbenevento.wms.inventory.domain.model.InventoryItem.createReceived(
                        Lpn.generate(), "SKU-FK-1", product, new BigDecimal("3"),
                        BatchNumber.of("BATCH-FK"), null, "F-01-01",
                        huId, "LOT-FK-1");

        inventoryRepository.save(item);

        com.juanbenevento.wms.inventory.domain.model.InventoryItem reloaded =
                inventoryRepository.findByLpn(item.getLpn().getValue()).orElseThrow();

        assertThat(reloaded.getHuId()).isEqualTo(huId);
        assertThat(reloaded.getLotId()).isEqualTo("LOT-FK-1");

        UUID persistedId = jdbcTemplate.queryForObject(
                "SELECT id FROM inventory_items WHERE lpn = ?", UUID.class, item.getLpn().getValue());
        assertThat(persistedId).as("la fila debe tener id UUID persistido (V6 NOT NULL)").isNotNull();
    }

    // ------------------------------------------------------------------
    // S8 (2.5): V6 endurece lo que el backfill limpio permite
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S8: V6 queda registrada en flyway_schema_history y endurece inventory_items.id a NOT NULL")
    void v6MigrationIsAppliedAndHardensInventoryItemsId() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT version, success FROM flyway_schema_history WHERE version = '6'");
        assertThat(rows).as("V6 debe estar registrada").hasSize(1);
        assertThat(rows.get(0)).containsEntry("version", "6").containsEntry("success", true);

        String nullable = jdbcTemplate.queryForObject(
                "SELECT is_nullable FROM information_schema.columns "
                        + "WHERE table_name = 'inventory_items' AND column_name = 'id'",
                String.class);
        assertThat(nullable).as("inventory_items.id debe ser NOT NULL tras V6").isEqualTo("NO");
    }

    private int countMovements(String lotNumber) {
        return movementRepository.findByLotNumber(lotNumber).size();
    }
}
