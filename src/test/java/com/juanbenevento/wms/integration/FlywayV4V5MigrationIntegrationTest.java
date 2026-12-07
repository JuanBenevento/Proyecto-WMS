package com.juanbenevento.wms.integration;

import com.juanbenevento.wms.integration.config.RequiresDocker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Feature warehouse-hu-location (T3, Fase 1) — S1, S2, S8.
 *
 * Verifica que las migraciones V4 (warehouses + handling_units + extensión de
 * locations/inventory_items) y V5 (backfill por tenant) se aplican limpiamente
 * en PostgreSQL real (Testcontainers), que quedan registradas en
 * flyway_schema_history y que el backfill de V5 es determinista e idempotente.
 *
 * El contexto levanta con Flyway ON y ddl-auto=validate: si Hibernate no
 * valida el esquema contra las migraciones, el propio arranque falla.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@RequiresDocker("Requires Docker + PostgreSQL to run the real Flyway migrations")
@DisplayName("Flyway V4/V5 migration (warehouse-hu-location)")
class FlywayV4V5MigrationIntegrationTest {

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
        // S8: Flyway ON y ddl-auto=validate — el esquema JPA debe validar contra V1..V5
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private javax.sql.DataSource dataSource;

    // ------------------------------------------------------------------
    // S8: V4 y V5 se aplican y quedan registradas en flyway_schema_history
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S8: flyway_schema_history contiene V4 y V5 con success = true")
    void flywayHistoryContainsV4AndV5() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT version, success FROM flyway_schema_history WHERE version IN ('4','5') ORDER BY version");

        assertThat(rows).as("las migraciones V4 y V5 deben estar registradas").hasSize(2);
        assertThat(rows.get(0)).containsEntry("version", "4").containsEntry("success", true);
        assertThat(rows.get(1)).containsEntry("version", "5").containsEntry("success", true);
    }

    @Test
    @DisplayName("S8/S1: V4 crea las tablas warehouses y handling_units")
    void v4CreatesWarehousesAndHandlingUnitsTables() {
        assertThat(countTables("warehouses")).isEqualTo(1L);
        assertThat(countTables("handling_units")).isEqualTo(1L);
    }

    @Test
    @DisplayName("S1/S2: locations gana location_type, warehouse_id y physical_address")
    void locationsGainsNewColumns() {
        Map<String, String> columns = columnTypes("locations");
        assertThat(columns).containsKeys("location_type", "warehouse_id", "physical_address");
    }

    @Test
    @DisplayName("S2: location_type es NOT NULL con CHECK sobre los tres tipos físicos")
    void locationTypeIsNotNullAndConstrained() {
        String nullable = jdbcTemplate.queryForObject(
                "SELECT is_nullable FROM information_schema.columns "
                        + "WHERE table_name = 'locations' AND column_name = 'location_type'",
                String.class);
        assertThat(nullable).as("location_type debe ser NOT NULL tras el backfill de V4").isEqualTo("NO");

        Integer checkCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.check_constraints "
                        + "WHERE constraint_name LIKE '%location_type%'",
                Integer.class);
        assertThat(checkCount).as("debe existir un CHECK para location_type").isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("S1: inventory_items gana id, hu_id y lot_id (nullable durante backfill)")
    void inventoryItemsGainsIdentityAndForeignKeyColumns() {
        Map<String, String> columns = columnTypes("inventory_items");
        assertThat(columns).containsKeys("id", "hu_id", "lot_id");
    }

    @Test
    @DisplayName("S15: warehouses y handling_units tienen índice por tenant_id")
    void newTablesHaveTenantIndexes() {
        assertThat(countIndexesOn("warehouses", "tenant_id")).isGreaterThanOrEqualTo(1);
        assertThat(countIndexesOn("handling_units", "tenant_id")).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("S8: handling_units es única por (lpn, tenant_id) y warehouses por (code, tenant_id)")
    void uniquenessConstraintsExist() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE tablename = 'handling_units' "
                        + "AND indexdef LIKE '%(lpn, tenant_id)%'", Integer.class))
                .isGreaterThanOrEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE tablename = 'warehouses' "
                        + "AND indexdef LIKE '%(code, tenant_id)%'", Integer.class))
                .isGreaterThanOrEqualTo(1);
    }

    // ------------------------------------------------------------------
    // S8: backfill de V5 — deterministic y verificable con datos legacy
    // ------------------------------------------------------------------

    @Test
    @Transactional
    @DisplayName("S8/S15: V5 crea un warehouse default por tenant, asigna locations, crea HUs desde LPN, liga lotes y recalcula capacidad")
    void v5BackfillIsDeterministicPerTenant() throws Exception {
        String tenant = "tenant_t3_backfill";
        LocalDateTime now = LocalDateTime.now();

        // --- datos legacy (mismo modelo que V2) ---
        jdbcTemplate.update("INSERT INTO tenants (id, name, status, created_at) VALUES (?, ?, 'ACTIVE', ?)",
                tenant, "Tenant T3", Timestamp.valueOf(now));

        jdbcTemplate.update("""
                INSERT INTO products (id, sku, name, active, version, tenant_id, weight, width, height, depth, created_date)
                VALUES (?, ?, 'Harina', true, 0, ?, 10.00, 100, 100, 100, ?)
                """, UUID.randomUUID(), "SKU-T3", tenant, Timestamp.valueOf(now));

        // rack con coordenadas y área operativa
        jdbcTemplate.update("""
                INSERT INTO locations (location_code, aisle, column_name, level_name, zone_type,
                                       max_weight, max_volume, current_weight, current_volume, version)
                VALUES ('A-01-01', 'A', '01', '01', 'DRY_STORAGE', 1000, 1000, 0, 0, 0)
                """);
        jdbcTemplate.update("""
                INSERT INTO locations (location_code, aisle, column_name, level_name, zone_type,
                                       max_weight, max_volume, current_weight, current_volume, version)
                VALUES ('RECEIVING-1', NULL, NULL, 'FLOOR', 'RECEIVING_AREA', 500, 500, 0, 0, 0)
                """);

        // lot legado conciliable por (product_sku, batch_number)
        jdbcTemplate.update("""
                INSERT INTO inventory_lots (lot_number, product_sku, batch_number, status, created_at, updated_at)
                VALUES ('LOT-T3-1', 'SKU-T3', 'B-T3', 'ACTIVE', ?, ?)
                """, Timestamp.valueOf(now), Timestamp.valueOf(now));

        // item legacy con LPN en el rack, sin lote ligado ni hu
        // (id NOT NULL desde V6: la app puebla id en cada insert — Fase 2)
        jdbcTemplate.update("""
                INSERT INTO inventory_items (lpn, product_sku, quantity, batch_number, status,
                                             location_code, tenant_id, version, id)
                VALUES ('LPN-T3-1', 'SKU-T3', 5, 'B-T3', 'AVAILABLE', 'A-01-01', ?, 0, ?)
                """, tenant, UUID.randomUUID());

        // item legacy huérfano: ubicación inexistente → excepción, no HU
        jdbcTemplate.update("""
                INSERT INTO inventory_items (lpn, product_sku, quantity, batch_number, status,
                                             location_code, tenant_id, version, id)
                VALUES ('LPN-T3-ORPHAN', 'SKU-T3', 1, NULL, 'AVAILABLE', 'NO-EXISTE', ?, 0, ?)
                """, tenant, UUID.randomUUID());

        // --- se re-ejecuta el script V5 (es idempotente: NOT EXISTS / WHERE guardas) ---
        runMigrationScript("db/migration/V5__backfill_warehouse_hu.sql");

        // warehouse default único por tenant
        List<Map<String, Object>> warehouses = jdbcTemplate.queryForList(
                "SELECT warehouse_id, code, tenant_id FROM warehouses WHERE tenant_id = ?", tenant);
        assertThat(warehouses).as("V5 debe crear exactamente un warehouse default por tenant").hasSize(1);
        UUID warehouseId = (UUID) warehouses.get(0).get("warehouse_id");
        assertThat(warehouses.get(0).get("code")).isEqualTo("DEFAULT");

        // locations asignadas al warehouse del tenant
        Map<String, Object> rack = jdbcTemplate.queryForMap(
                "SELECT warehouse_id, physical_address, location_type FROM locations WHERE location_code = 'A-01-01'");
        assertThat(rack.get("warehouse_id")).isEqualTo(warehouseId);
        // dirección física determinista: {warehouse}-{aisle}-{column}-{level}
        assertThat((String) rack.get("physical_address")).isEqualTo("DEFAULT-A-01-01");

        // HU desde LPN legado
        Map<String, Object> hu = jdbcTemplate.queryForMap(
                "SELECT current_location_code, status, tenant_id, warehouse_id FROM handling_units WHERE lpn = 'LPN-T3-1' AND tenant_id = ?", tenant);
        assertThat(hu.get("current_location_code")).isEqualTo("A-01-01");
        assertThat(hu.get("status")).isEqualTo("STORED");
        assertThat(hu.get("warehouse_id")).isEqualTo(warehouseId);

        // no hay HU para el huérfano, y queda reportado
        Long orphans = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM handling_units WHERE lpn = 'LPN-T3-ORPHAN'", Long.class);
        assertThat(orphans).as("el ítem sin ubicación conciliable no debe convertirse en HU").isZero();

        Long orphanReports = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM warehouse_hu_backfill_exceptions WHERE row_key = 'LPN-T3-ORPHAN'", Long.class);
        assertThat(orphanReports).as("el huérfano debe quedar en el reporte de excepciones").isEqualTo(1L);

        // lote legado ligado por (product_sku, batch_number)
        String lotId = jdbcTemplate.queryForObject(
                "SELECT lot_id FROM inventory_items WHERE lpn = 'LPN-T3-1'", String.class);
        assertThat(lotId).as("el lote conciliable debe quedar ligado por FK").isEqualTo("LOT-T3-1");

        // capacidad recalculada desde el stock real: 5 unidades x 10 kg = 50
        Map<String, Object> capacity = jdbcTemplate.queryForMap(
                "SELECT current_weight, current_volume FROM locations WHERE location_code = 'A-01-01'");
        assertThat(((BigDecimal) capacity.get("current_weight")).compareTo(new BigDecimal("50"))).isZero();
        assertThat(((BigDecimal) capacity.get("current_volume")).compareTo(new BigDecimal("5000000"))).isZero();

        // idempotencia: re-ejecutar V5 no duplica warehouses ni HUs
        runMigrationScript("db/migration/V5__backfill_warehouse_hu.sql");
        Long warehouseCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM warehouses WHERE tenant_id = ?", Long.class, tenant);
        Long huCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM handling_units WHERE tenant_id = ?", Long.class, tenant);
        assertThat(warehouseCount).isEqualTo(1L);
        assertThat(huCount).isEqualTo(1L);
    }

    // ------------------------------------------------------------------

    /**
     * Ejecuta el script de migración sobre la MISMA conexión (transaccional) que
     * usa el JdbcTemplate del test, para que vea los datos legacy no committeados.
     * No cierra la conexión: es la compartida por la transacción del test.
     */
    private void runMigrationScript(String classpathLocation) throws Exception {
        var connection = DataSourceUtils.getConnection(dataSource);
        String sql = new String(new ClassPathResource(classpathLocation).getInputStream().readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
                new org.springframework.core.io.ByteArrayResource(sql.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private Long countTables(String tableName) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = ?",
                Long.class, tableName);
        return count == null ? 0L : count;
    }

    private Map<String, String> columnTypes(String tableName) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT column_name, data_type FROM information_schema.columns WHERE table_name = ?",
                tableName);
        Map<String, String> result = new java.util.HashMap<>();
        for (Map<String, Object> row : rows) {
            result.put((String) row.get("column_name"), (String) row.get("data_type"));
        }
        return result;
    }

    private int countIndexesOn(String tableName, String column) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE tablename = ? AND indexdef LIKE ?",
                Integer.class, tableName, "%" + column + "%");
        return count == null ? 0 : count;
    }
}
