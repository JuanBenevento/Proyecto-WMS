# Arquitectura — WMS

> **Revisado el 2026-12-09 contra el código** (rama `feat/warehouse-hu-location` @ `2a1f700`). Cada afirmación es verificable o está marcada como "no verificado". El estado global del sistema está en [`docs/CURRENT_STATE.md`](CURRENT_STATE.md); la fuente de verdad de las features en curso está en `odd/tasks/`.

---

## 1. Visión del producto

WMS es un **monolito modular** (no microservicios) para gestión de almacenes: catálogo de productos, ubicaciones, inventario, órdenes con flujo de estados, picking, dashboard de KPIs, cadena de frío y multi-tenant SaaS por schema. Backend Spring Boot + frontend Angular, arquitectura hexagonal (Ports & Adapters) organizada por **contextos acotados**.

### 1.1 Glosario (lenguaje ubicuo)

- **SKU:** identificador único de un producto.
- **LPN (License Plate Number):** identificador único de un contenedor (pallet/caja) que agrupa inventario; VO con validación de formato (`Lpn.java`). Desde la feature `warehouse-hu-location`, el LPN identifica a la **HandlingUnit**, no la PK de stock.
- **Bin / Ubicación:** ubicación física dentro del almacén (`Location`).
- **Picking:** recolección de mercancía para una orden (sesiones gestionadas por `inventory/application/service/PickingService.java`).
- **Put-away:** ubicación estratégica de mercancía recibida (`inventory/domain/strategy/PutAwayStrategy.java` + `SmartPutAwayStrategy`).
- **Tenant:** empresa cliente; sus datos viven en un schema PostgreSQL propio (`tenant_{id}`).
- **Warehouse (depósito):** agregado por tenant. Un tenant puede tener uno o más depósitos; cada `Location` pertenece a exactamente uno.
- **HandlingUnit (HU):** agregado que representa una unidad física de movimiento (pallet/caja). Lleva su contenido (material + lote/s), su ubicación actual y su estado de ciclo de vida.

---

## 2. Topología real de ejecución

Un solo proceso backend atiende todos los contextos. **No hay** API Gateway, message broker ni servicios separados.

```
┌──────────────────────────┐
│  Angular (:4200, nginx)  │  wms-frontend/ (en contenedor)
└────────────┬─────────────┘
             │ REST/JSON + JWT
             ▼
┌──────────────────────────────────────────────┐
│  Spring Boot (:8080) — UN proceso, 8 paquetes │
│  audit · catalog · identity · inventory ·     │
│  monitoring · orders · warehouse · shared     │
│  (picking ∈ inventory · SaaS ∈ identity ·     │
│   dashboard ∈ shared/api)                     │
└────────────┬─────────────────────────────────┘
             │ JDBC (HikariCP + TenantAwareDataSource)
             ▼
┌──────────────────────────────────────────────┐
│  PostgreSQL 16 (wms_db)                       │
│  schema public + schemas tenant_* por empresa │
│  Flyway: V1..V6                               │
└──────────────────────────────────────────────┘
```

```mermaid
flowchart LR
    subgraph cliente [Clientes]
        ops[Operario]
        adm[Administrador]
    end
    angular[Angular SPA :4200]
    app[Spring Boot monolito :8080]
    db[(PostgreSQL 16 :5432)]
    ops --> angular
    adm --> angular
    angular -->|"REST + JWT"| app
    app -->|"JDBC / search_path por tenant"| db
```

---

## 3. Arquitectura interna

### 3.1 Hexagonal por contexto

Cada contexto (`catalog`, `orders`, `inventory`, …) sigue:

- `domain/` — entidades, value objects, puertos (interfaces) y estrategias. Java puro.
- `application/` — casos de uso y servicios (`<x>/application/service/`).
- `infrastructure/in/rest/` — controllers REST (adaptadores de entrada).
- `infrastructure/out/persistence/` — repositorios JPA/Spring Data (adaptadores de salida).

**Estado (2026-10-23, feature B1):** `LotJpaAdapter` y `MovementJpaAdapter` **sí son JPA ahora**: persisten contra `inventory_lots`/`inventory_movements` (migración `V3`) vía Spring Data. Antes de B1 eran `HashMap` en memoria a pesar del nombre "Jpa" — lección de que el nombre de una clase no garantiza su comportamiento (ver `docs/CURRENT_STATE.md`).

**Estado (2026-12-09, feature `warehouse-hu-location`):** agregado `Warehouse` con REST aditivo (`GET/POST /api/v1/warehouses`, `GET /{id}`); agregado `HandlingUnit` (huId, lpn único por tenant, warehouseId, ubicación actual, versión optimista, contenido homogéneo) con `HandlingUnitRepositoryPort` + JPA/mapper/adapter + `HandlingUnitService` y REST aditivo (`GET /api/v1/handling-units?warehouse=`, `GET /{lpn}`, `POST /{lpn}/move`); recepción unificada en `ReceiveMaterialUseCase` (valida perfil/lote/ubicación/capacidad → lote + HU con LPN + stock + movimiento en una transacción) detrás de las fachadas existentes `/inventory/receive` y `/inventory/receipts`.

### 3.2 Multi-tenant por schema (estado post feature A)

Decisión de diseño: **un schema PostgreSQL por tenant** (`tenant_{tenantId}`), implementado el 2026-10-21 (PR #44, `odd/tasks/tenant-isolation-and-schema.md`):

- `shared/infrastructure/tenant/TenantAwareDataSource.java` — wrapper del DataSource de HikariCP que fija `search_path` en **cada checkout de conexión** según el `TenantContext` (claim `tenantId` del JWT). **Fail-closed**: si el schema no existe → error, nunca datos de `public`.
- `shared/infrastructure/tenant/TenantSchemaManager.java` — provisioning de schemas.
- `shared/infrastructure/tenant/TenantIsolationHealthIndicator.java` — `/actuator/health` reporta `tenantIsolation: UP (schema-based fail-closed)` o `DOWN`; nunca inventa estado.
- Config: `wms.tenant.isolation.enabled` (default `true`; el perfil `dev` lo fuerza a `false` local; se puede forzar con `WMS_TENANT_ISOLATION_ENABLED`).

Las tablas nuevas del modelo físico (`warehouses`, `handling_units`, `locations` extendida, `inventory_items` extendida) llevan `tenant_id`, y `handling_units.lpn` es único por tenant. El aislamiento por schema falla cerrado sobre ellas igual que sobre el resto: sin `TenantContext` válido, la operación falla.

**No implementado (decisión documentada S7):** PostgreSQL RLS. Los archivos SQL `V__enable_rls_*.sql` y la clase `SearchPathConnectionInterceptor` fueron **eliminados** por la feature A. `SchemaIsolationValidator` **SÍ existe** y se usa (`shared/infrastructure/tenant/SchemaIsolationValidator.java`, lo usan `TenantIsolationIntegrationTest` y `SchemaIsolationValidatorTest`) — una versión anterior de este documento afirmaba lo contrario por error; corregido 2026-10-23 (feature B1).

### 3.3 Eventos de dominio

Eventos en memoria y en el mismo proceso (`@Async` + `ContextAwareTaskDecorator`, puente `InventoryEventBridge`). **No hay RabbitMQ/Kafka**: la entrega es eventualmente consistente y se pierde si el proceso cae. La persistencia de eventos está parcialmente deshabilitada (`EventPersistenceIntegrationTest` tiene 1 test `@Disabled`).

---

## 4. Stack verificado (2026-10-21; subsets del módulo warehouse re-verificados 2026-12-09)

| Capa | Tecnología | Evidencia |
|------|-----------|-----------|
| Lenguaje | Java 21 (Temurin) | `pom.xml` |
| Framework | Spring Boot **3.4.1** | banner de arranque, 2026-10-21 |
| Build | Maven Wrapper | `mvnw.cmd` |
| BD | PostgreSQL 16 + Flyway 10 | `docker-compose.yml`, log de Flyway |
| API docs | springdoc (Swagger UI) | `pom.xml`; UI en `/swagger-ui.html` |
| Auth | JWT propio (`JwtService`) — **no** es un servidor OAuth2 | `shared/infrastructure/security/JwtService.java` |
| Aislamiento | Schema-based, fail-closed | §3.2 |
| Tests | JUnit 5 + Testcontainers (PostgreSQL real) | `src/test/` — 43 archivos de prueba; 317 tests verdes en el último run completo verificable (2026-10-21); subsets de unidad del módulo warehouse verdes 2026-12-09 |
| Frontend | Angular ^20 | `wms-frontend/package.json` |
| E2E | Playwright (API + UI) | `e2e/` (requiere `npm install`) |

**NO está en el stack** (aunque docs viejos lo afirman): microservicios, API Gateway, RabbitMQ/Kafka, OAuth2 server, virtual threads (sin `spring.threads.virtual.enabled` en ningún `application*.properties`), GraalVM native, RLS, JaCoCo, Helm charts.

### 4.1 Requerimientos no funcionales

No hay presupuestos de performance **medidos** (sin benchmarks, sin JaCoCo). Las metas de latencia que aparezcan en documentos históricos no están verificadas.

---

## 5. Dominio (core)

Entidades y VOs **verificados en código** (rutas bajo `src/main/java/com/juanbenevento/wms/`):

```mermaid
classDiagram
    class Product
    class Location
    class InventoryItem
    class Lot
    class InventoryMovement
    class Order
    class Lpn
    class BatchNumber
    class Dimensions
    class Warehouse {
        +UUID warehouseId
        +String code
        +String name
        +String tenantId
        +boolean active
    }
    class HandlingUnit {
        +UUID huId
        +String lpn
        +String warehouseId
        +String currentLocationCode
        +HUStatus status
    }
    class PutAwayStrategy {
        <<interface>>
    }
    class SmartPutAwayStrategy
    Product "1" -- "0..*" InventoryItem
    Location "1" -- "0..*" InventoryItem
    Warehouse "1" -- "0..*" Location
    HandlingUnit "1" -- "0..1" Location
    InventoryItem "0..1" -- "0..1" HandlingUnit
    Lot "1" -- "0..*" InventoryMovement
    PutAwayStrategy <|.. SmartPutAwayStrategy
```

Notas:

- `Order` tiene flujo de estados probado (crear → confirmar → pick → pack → ship → deliver).
- `Lot` e `InventoryMovement` persisten vía JPA desde la feature B1 (2026-10-23, migración `V3`, ver §3.1).
- No existe `PickingTask` ni `FEFOStrategy`: el picking vive en `PickingService` y el put-away usa `SmartPutAwayStrategy` (única implementación), inyectado en `warehouse/application/service/LocationSuggestionService.java`.
- Desde `warehouse-hu-location`: `InventoryItem` referencia `HandlingUnit` (`hu_id`) y `Lot` (`lot_id`); la `HandlingUnit` es dueña de su `Location` actual (`currentLocationCode`); `Lot` almacena `receivedAt` confiable; `LocationType` (`SELECTIVE`, `PENETRABLE`, `FLOOR`) es independiente de `ZoneType`; la ocupación de ubicación se actualiza con deltas transaccionales (`currentWeight`/`currentVolume`) y `version` optimista serializa recepciones concurrentes.

---

## 6. Decisiones de arquitectura (ADR)

### ADR-001: Product master separado de InventoryItem

- **Contexto:** gestionar instancias físicas (LPN, estados) sin duplicar metadata del producto.
- **Decisión:** `Product` (metadata) vs `InventoryItem` (instancia física).
- **Consecuencia:** joins más complejos; flexibilidad total de almacén.
- **Estado:** vigente; ambas clases existen en `catalog/domain` e `inventory/domain`.

### ADR-002: Value Objects para Lpn y BatchNumber

- **Decisión:** VOs inmutables con validación en dominio (`Lpn.java`, `BatchNumber.java`) en vez de strings crudos; convertidores JPA para persistencia.
- **Estado:** vigente; reglas exactas de formato en el código.

### ADR-003: Verbos HTTP estándar en la API

- **Decisión:** endpoints predecibles (`POST /receive`, `/put-away`, `/move`, …) en lugar de verbos arbitrarios (`create`, `save`, `add`).
- **Estado:** vigente; las bases de ruta de cada controller están en el `README.md` §API.

### ADR-004: Aislamiento multi-tenant por schema (RLS diferido)

- **Contexto:** el soft multi-tenancy (columna `tenant_id` + Hibernate filter) no aísla a nivel de base de datos: un DBA o backup comprometido ve datos de todas las empresas.
- **Decisión original (2026-04):** schema por tenant + RLS como capa extra.
- **Implementación real (2026-10-21, feature A):** schema-based con wrapper de DataSource fail-closed (§3.2). **RLS NO está implementado** — se diferenció (decisión S7); los artefactos `V__enable_rls_*.sql` y `SearchPathConnectionInterceptor` fueron eliminados para que el estado sea honesto. (`SchemaIsolationValidator` NO fue eliminado: sigue existiendo y usándose — corrección de errata propia, 2026-10-23.)
- **Estado:** ✅ aislamiento por schema implementado y verificado en vivo (suite 317/0/0/2, health indicator UP); ⏳ RLS y migración de datos a producción, pendientes.
- **Consecuencias:** backups/restores deben contemplar múltiples schemas; los usuarios de BD solo deben tener `USAGE` sobre su schema en producción; habilitar/deshabilitar el aislamiento es explícito (`WMS_TENANT_ISOLATION_ENABLED`).

---

## 7. Deuda estructural conocida

Ver `docs/CURRENT_STATE.md` §5 para la lista completa con evidencia. Las tres más estructurales:

1. Persistencia de **sesiones** en memoria: picking (`PickingService`) y cold-chain (`ColdChainMonitorService`) en `ConcurrentHashMap` — feature B2 (lotes/movimientos ya persisten desde B1, 2026-10-23).
2. Despliegues (prod-compose, k8s) no utilizables; CI cubre PRs a `main`/`dev` pero no despliega.
3. Sin medición de cobertura ni de performance.

---

## 8. Deprecaciones y compatibilidad — feature `warehouse-hu-location`

La feature `warehouse-hu-location` agregó capacidades sin romper contratos existentes:

- **Recepción unificada.** `POST /api/v1/inventory/receive` (`InboundService`) y `POST /api/v1/inventory/receipts` (`RegisterReceiptService`) delegan ahora al único caso de uso transaccional `ReceiveMaterialUseCase`, que valida perfil/lote/ubicación/capacidad y persiste lote + HU con LPN + stock + movimiento en una sola operación atómica. Ambos contratos de request/response legacy siguen funcionando; los campos nuevos son opcionales/additivos. **Ningún endpoint existente se elimina.**
- **Ubicaciones.** `LocationResponse` gana campos opcionales `locationType` (`SELECTIVE` | `PENETRABLE` | `FLOOR`) y `physicalAddress`; `CreateLocationRequest` gana `warehouseId` opcional. Constructores previos intactos.
- **LPN → HU.** `inventory_items` conserva la columna `lpn` durante la ventana de compatibilidad y gana `hu_id`/`lot_id`. El LPN identifica ahora a la `HandlingUnit`, no la PK de stock.
- **Endpoints nuevos (aditivos):** `GET/POST /api/v1/warehouses`, `GET /api/v1/handling-units?warehouse=`, `GET /api/v1/handling-units/{lpn}`, `POST /api/v1/handling-units/{lpn}/move`.
- **Fuera de alcance (no deprecados, simplemente no incluidos en el MVP):** pallets mixtos, HU anidadas, slotting avanzado, reubicación automática y optimización de extracción en ubicaciones penetrables (propuesta S16).
