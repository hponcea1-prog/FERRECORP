-- =====================================================================
-- FERRECORP · Sprint 2 · Inventario
-- Aprobado en docs/sprint-2.md (sección 4) el 2026-11-25.
-- =====================================================================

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
