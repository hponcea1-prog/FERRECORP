# Sprint 2 — Inventario

> **Estado:** SQL y propuestas PS2-1 a PS2-8 **aprobados** el 2026-11-25 y registrados en la bitácora como **C22**.
> **Programado:** migración V2 aplicada en MySQL, backend y pantallas listos, **33 pruebas automáticas en verde** (16 nuevas).
> **Sprint 2 terminado:** probado en el navegador el 2026-11-26 con un Encargado de la sede Trujillo_Esperanza.

**Prueba en el navegador (2026-11-26).** Datos marcados con «PRUEBA»: el producto P0006 y un proveedor. Al final quedaron dados de baja. Sus ingresos y movimientos se conservan en el historial.

| Caso | Resultado |
|---|---|
| Registrar producto sin precio (PS2-1) | P0006, precio vacío ✔ |
| Nombre parecido a «Martillo» (P0002) o repetido | Advertencia `NOMBRE_SIMILAR` con el producto parecido ✔ |
| Mayorista S/ 12 > venta S/ 10 | «El precio mayorista debe ser menor que el precio de venta» ✔ |
| Simular 10 u × S/ 5.00 | Costo 5.00 · PVP sugerido **S/ 7.67** (5 × 1.30 × 1.18) ✔ |
| Ingreso 1 con «actualizar precio» | Stock 10 · precio pasa a S/ 7.67 ✔ |
| Ingreso 2: 30 u × S/ 7.00 | Stock 40 · costo promedio **6.50** · PVP sugerido 9.97 · el precio no cambia ✔ |
| Fecha futura / cantidad 0 | Rechazadas ✔ |
| Ajuste −2 por rotura | Stock 38, al costo vigente 6.50 ✔ |
| Ajuste −100 / sin motivo | «El ajuste dejaría el stock en negativo (stock actual: 38)» / «Seleccione el motivo del ajuste» ✔ |
| Kardex | INGRESO +10, INGRESO +30, AJUSTE −2 con stock resultante y costo ✔ |
| Stock 4 con mínimo 5 | Fila en rojo y aparece en «Solo stock bajo» ✔ |
| Pantalla de ingreso | Simulación 4 → 10 · costo 6.50 → 7.40 · PVP S/ 11.35 ✔ |
| Cajero en rutas de inventario | Bloqueado (prueba automática `RutasPorRolTest`) ✔ |

Corrección durante la prueba: en ventanas angostas el panel se desbordaba hacia la derecha. Se ajustó la rejilla en `estilos.css`.

## 0. Qué se programó

| Capa | Archivos |
|---|---|
| Migración | `db/migration/V2__sprint2_inventario.sql` |
| model | `Producto`, `StockSede`, `Proveedor`, `IngresoMercaderia`, `MovimientoStock` (con `Tipo` y `Motivo`) |
| repository | `ProductoRepository`, `StockSedeRepository` (con bloqueo `FOR UPDATE`), `ProveedorRepository`, `IngresoMercaderiaRepository`, `MovimientoStockRepository` |
| service | `ProductoService`, `ProveedorService`, `InventarioService`, `ReglasInventario` (costo promedio, PVP y nombre similar) |
| controller | `ProductoController`, `ProveedorController`, `InventarioController` |
| Pantallas | `panel.html` (Productos, Ingreso de mercadería, Proveedores, diálogos), `js/inventario.js` |
| Pruebas | `ReglasInventarioTest` (5), `ProductoServiceTest` (5), `InventarioServiceTest` (5), `RutasPorRolTest` (+1) |

**API (solo Encargado):**

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/productos?texto=&sedeId=&soloStockBajo=` | CU12 |
| POST / PUT | `/api/productos[/{id}]?confirmarSimilar=` | CU11 / CU13; responde 409 con `codigo: NOMBRE_SIMILAR` |
| PATCH | `/api/productos/{id}/baja` | CU14 |
| GET / POST / PATCH | `/api/proveedores`, `/api/proveedores/{id}/baja` | Proveedores |
| GET / POST | `/api/inventario/ingresos?sedeId=` | CU26 |
| POST | `/api/inventario/ingresos/simular` | HU2.8 (no guarda) |
| POST | `/api/inventario/ajustes` | C18 |
| GET | `/api/inventario/kardex?productoId=&sedeId=` | HU2.10 |

## 1. Objetivo del sprint

Que el Encargado pueda registrar productos y proveedores, ingresar mercadería en cada sede, ver el stock con alertas de stock bajo y corregir el inventario con ajustes. Cada movimiento queda en el kardex.

## 2. Backlog del sprint (historias de usuario)

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU2.1 | Como **Encargado**, quiero registrar un producto. | RF04, CU11, D5, C11, C12 | El código se asigna solo (`P0001`, `P0002`…) y no se edita. Campos: nombre, descripción (opcional), % de utilidad, precio de venta, precio mayorista y cantidad mínima mayorista (opcionales), stock mínimo. **No se pide stock:** empieza en 0 en todas las sedes. |
| HU2.2 | Como **Encargado**, quiero que me avisen si el nombre ya existe o se parece a otro. | RF07, CU11 4.1 | El sistema muestra «Ya existe un producto con nombre idéntico o similar: …» y permite **confirmar** o **cancelar**. |
| HU2.3 | Como **Encargado**, quiero listar y buscar productos con alerta de stock bajo. | RF08, CU12 | Se busca por nombre o código y se ve el stock de la sede elegida. Si el stock es menor o igual al stock mínimo, la fila se resalta. Hay un filtro «Solo stock bajo». Sin productos → «No hay productos registrados». Sin resultados → «No se encontraron productos». |
| HU2.4 | Como **Encargado**, quiero editar un producto. | RF05, CU13, C18 | Se editan nombre, descripción, % utilidad, precios y stock mínimo. **El stock y el código no se editan** (C18, D5). |
| HU2.5 | Como **Encargado**, quiero dar de baja un producto. | RF06, CU14 | Pide confirmación. El producto deja de aparecer en el listado y en las búsquedas, y su historial se conserva. |
| HU2.6 | Como **Encargado**, quiero registrar y listar proveedores. | RF09, P2 | Nombre obligatorio. RUC (11 dígitos, único) y teléfono opcionales. Baja lógica. |
| HU2.7 | Como **Encargado**, quiero registrar un ingreso de mercadería. | RF09, CU26, D4, C13 | Campos: producto, sede, proveedor, cantidad (> 0), costo unitario (> 0), fecha de ingreso y fecha de vencimiento (opcional). Suma al stock de la sede, recalcula el **costo promedio ponderado** de esa sede y muestra «Ingreso registrado. Nuevo stock: N». |
| HU2.8 | Como **Encargado**, quiero ver el **PVP sugerido** al ingresar mercadería y confirmarlo. | C11, RN02 | Con el nuevo costo promedio, el sistema calcula `PVP = costo × (1 + % utilidad) × 1.18` y lo muestra. El Encargado decide si actualiza el precio de venta. |
| HU2.9 | Como **Encargado**, quiero ajustar el stock con un motivo. | C18, P4 | Motivos: conteo físico, merma, rotura, robo u otro. Cantidad positiva o negativa. El stock nunca queda bajo 0 (RNF06). |
| HU2.10 | Como **Encargado**, quiero ver el kardex de un producto en una sede. | C18 | Muestra fecha, tipo, cantidad, stock resultante, costo, motivo y usuario. |

**Definición de terminado:** igual que el Sprint 1: capas, pruebas de las reglas (costo promedio, stock ≥ 0, código correlativo, nombre similar), prueba en el navegador y bitácora actualizada.

## 3. Propuestas (necesitan tu visto bueno)

El informe y las decisiones no cubren estos puntos. **Son propuestas mías.**

| # | Propuesta | Por qué |
|---|---|---|
| PS2-1 | **El precio de venta es opcional al registrar el producto.** Al recién crearlo no hay costo (stock 0, C12), así que no se puede sugerir el PVP. El precio se fija en el primer ingreso de mercadería (HU2.8) o editando el producto. **Un producto sin precio no se podrá agregar a un ticket** (Sprint 3). | Respeta C11 (precio sugerido según el costo) y C12 (stock inicial 0). |
| PS2-2 | El **PVP sugerido** usa el costo promedio **de la sede donde entra la mercadería**. El precio es uno solo para todas las sedes (C09). | Es el costo más reciente que se conoce. |
| PS2-3 | **Nombre «similar» (RF07):** después de pasar a minúsculas y quitar tildes y espacios dobles, un nombre es similar si es igual a otro, si uno contiene al otro o si se diferencian en 2 letras o menos. Ejemplo: «Martillo 16oz» ≈ «martillo 16 oz». | RF07 no define qué es «similar». |
| PS2-4 | **Precio mayorista:** el precio mayorista y la cantidad mínima van juntos (los dos o ninguno). El precio mayorista debe ser **menor** que el precio de venta, y la cantidad mínima, **2 o más**. | Evita precios mayoristas sin sentido. |
| PS2-5 | **Alcance por sede:** el Encargado de una sede ve el stock e ingresa mercadería solo en su sede. El Encargado general elige la sede. El catálogo de productos y los proveedores son comunes. | Sigue la regla de C21. |
| PS2-6 | **Stock bajo:** se marca cuando el stock de la sede es **menor o igual** al stock mínimo del producto. | «Por debajo del umbral» (RF08) es ambiguo en el límite. |
| PS2-7 | La **fecha de ingreso** no puede ser futura. | Es un ingreso que ya ocurrió. |
| PS2-8 | El **stock por sede** se crea solo con el primer ingreso. Mientras tanto se muestra 0. | No hace falta crear filas vacías por cada sede nueva. |

## 4. SQL propuesto (migración `V2__sprint2_inventario.sql`)

```sql
-- Catálogo de productos, común a todas las sedes (RF04–RF08, D5, C11)
CREATE TABLE producto (
    id                     BIGINT        AUTO_INCREMENT PRIMARY KEY,
    codigo                 VARCHAR(10)   NOT NULL,          -- P0001… automático, no editable (D5)
    nombre                 VARCHAR(150)  NOT NULL,
    descripcion            VARCHAR(500)  NULL,              -- opcional (C11)
    margen_utilidad        DECIMAL(5,2)  NOT NULL,          -- % de utilidad, ej. 30.00 (C11)
    precio_venta           DECIMAL(10,2) NULL,              -- PVP con IGV; NULL hasta fijarlo (PS2-1)
    precio_mayorista       DECIMAL(10,2) NULL,              -- con IGV (C11)
    cantidad_min_mayorista INT           NULL,              -- desde cuántas unidades (C11)
    stock_minimo           INT           NOT NULL DEFAULT 0, -- umbral de alerta (RF08, P1)
    activo                 BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por             BIGINT        NOT NULL,
    fecha_creacion         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    baja_por               BIGINT        NULL,
    fecha_baja             DATETIME      NULL,
    CONSTRAINT uq_producto_codigo UNIQUE (codigo),
    CONSTRAINT fk_producto_creador FOREIGN KEY (creado_por) REFERENCES empleado (id),
    CONSTRAINT fk_producto_baja    FOREIGN KEY (baja_por)   REFERENCES empleado (id),
    CONSTRAINT chk_producto_margen CHECK (margen_utilidad >= 0),
    CONSTRAINT chk_producto_precio CHECK (precio_venta IS NULL OR precio_venta > 0),
    CONSTRAINT chk_producto_stock_min CHECK (stock_minimo >= 0),
    CONSTRAINT chk_producto_mayorista CHECK (
        (precio_mayorista IS NULL AND cantidad_min_mayorista IS NULL)
        OR (precio_mayorista > 0 AND cantidad_min_mayorista >= 2))          -- PS2-4
);

-- Stock y costo promedio de cada producto en cada sede (C09, D4, RNF06)
CREATE TABLE stock_sede (
    id              BIGINT        AUTO_INCREMENT PRIMARY KEY,
    producto_id     BIGINT        NOT NULL,
    sede_id         BIGINT        NOT NULL,
    stock           INT           NOT NULL DEFAULT 0,
    costo_promedio  DECIMAL(12,4) NOT NULL DEFAULT 0,       -- 4 decimales para no perder precisión al promediar
    CONSTRAINT uq_stock_producto_sede UNIQUE (producto_id, sede_id),
    CONSTRAINT fk_stock_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT fk_stock_sede     FOREIGN KEY (sede_id)     REFERENCES sede (id),
    CONSTRAINT chk_stock_no_negativo CHECK (stock >= 0),    -- RNF06
    CONSTRAINT chk_stock_costo CHECK (costo_promedio >= 0)
);

-- Proveedores (RF09, P2)
CREATE TABLE proveedor (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    nombre         VARCHAR(150) NOT NULL,
    ruc            CHAR(11)     NULL,
    telefono       VARCHAR(20)  NULL,
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    fecha_creacion DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_proveedor_ruc UNIQUE (ruc)                -- varios NULL están permitidos
);

-- Historial de ingresos de mercadería (RF09, CU26, D4, C13)
CREATE TABLE ingreso_mercaderia (
    id                BIGINT        AUTO_INCREMENT PRIMARY KEY,
    producto_id       BIGINT        NOT NULL,
    sede_id           BIGINT        NOT NULL,
    proveedor_id      BIGINT        NOT NULL,
    cantidad          INT           NOT NULL,
    costo_unitario    DECIMAL(12,4) NOT NULL,               -- lo pagado al proveedor por unidad (D4)
    fecha_ingreso     DATE          NOT NULL,
    fecha_vencimiento DATE          NULL,                   -- opcional, por lote (C13)
    empleado_id       BIGINT        NOT NULL,
    fecha_registro    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ingreso_producto  FOREIGN KEY (producto_id)  REFERENCES producto (id),
    CONSTRAINT fk_ingreso_sede      FOREIGN KEY (sede_id)      REFERENCES sede (id),
    CONSTRAINT fk_ingreso_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor (id),
    CONSTRAINT fk_ingreso_empleado  FOREIGN KEY (empleado_id)  REFERENCES empleado (id),
    CONSTRAINT chk_ingreso_cantidad CHECK (cantidad > 0),   -- CU26 4.1
    CONSTRAINT chk_ingreso_costo    CHECK (costo_unitario > 0)
);

-- Kardex: todo cambio de stock (C18, P4)
CREATE TABLE movimiento_stock (
    id               BIGINT        AUTO_INCREMENT PRIMARY KEY,
    producto_id      BIGINT        NOT NULL,
    sede_id          BIGINT        NOT NULL,
    tipo             ENUM('INGRESO','VENTA','ANULACION_VENTA','DEVOLUCION','AJUSTE') NOT NULL,
    cantidad         INT           NOT NULL,                -- + entra, − sale
    stock_resultante INT           NOT NULL,
    costo_unitario   DECIMAL(12,4) NOT NULL,                -- costo del movimiento (promedio vigente en salidas y ajustes)
    motivo           ENUM('CONTEO_FISICO','MERMA','ROTURA','ROBO','OTRO') NULL, -- solo en AJUSTE (C18)
    observacion      VARCHAR(200)  NULL,
    referencia_id    BIGINT        NULL,                    -- id del ingreso, venta o devolución que lo originó
    empleado_id      BIGINT        NOT NULL,
    fecha            DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mov_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT fk_mov_sede     FOREIGN KEY (sede_id)     REFERENCES sede (id),
    CONSTRAINT fk_mov_empleado FOREIGN KEY (empleado_id) REFERENCES empleado (id),
    CONSTRAINT chk_mov_cantidad CHECK (cantidad <> 0),
    CONSTRAINT chk_mov_resultante CHECK (stock_resultante >= 0),
    CONSTRAINT chk_mov_motivo CHECK (tipo <> 'AJUSTE' OR motivo IS NOT NULL)  -- C18: el ajuste exige motivo
);
CREATE INDEX ix_mov_producto_sede_fecha ON movimiento_stock (producto_id, sede_id, fecha);
```

**Notas del SQL**
- **Concurrencia (RNF06):** cada cambio de stock bloquea la fila de `stock_sede` (`SELECT … FOR UPDATE`) dentro de la transacción. Así dos operaciones simultáneas no dejan el stock mal calculado ni negativo. El `CHECK (stock >= 0)` es la última barrera.
- **Código correlativo (D5):** se calcula como el siguiente número tras el mayor código existente. El `UNIQUE` evita duplicados si dos Encargados registran a la vez.
- **Costo promedio (D4):** `nuevo = (stock × promedio + cantidad × costo) / (stock + cantidad)`, guardado con 4 decimales. Los precios se muestran con 2.
- No se crean tablas fuera del modelo v0.3; solo se agregan `observacion` al kardex y `creado_por`/`baja_por` al producto, para la trazabilidad (RNF16).

## 5. Pantallas

- **Inventario → Productos:** selector de sede (solo el Encargado general), búsqueda por nombre o código, filtro «Solo stock bajo», filas resaltadas y botones para registrar, editar, ver kardex, ajustar y dar de baja.
- **Inventario → Ingreso de mercadería:** formulario con el PVP sugerido y la casilla «Actualizar el precio de venta a S/ X», más el historial de ingresos.
- **Inventario → Proveedores:** lista y registro.
