-- =====================================================================
-- FERRECORP · Sprint 6 · Devoluciones y Finanzas
-- Aprobado en docs/sprint-6.md (sección 4) el 2026-11-26.
-- =====================================================================

-- Devoluciones (RF34, RF38, CU25, D3)
CREATE TABLE devolucion (
    id              BIGINT        AUTO_INCREMENT PRIMARY KEY,
    venta_id        BIGINT        NOT NULL,
    motivo          VARCHAR(200)  NOT NULL,
    monto_devuelto  DECIMAL(10,2) NOT NULL,                 -- con IGV (PS6-1)
    subtotal        DECIMAL(10,2) NOT NULL,                 -- sin IGV, para la ganancia (PS6-8)
    igv             DECIMAL(10,2) NOT NULL,
    empleado_id     BIGINT        NOT NULL,
    fecha           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    nota_credito_id BIGINT        NULL,
    CONSTRAINT fk_dev_venta    FOREIGN KEY (venta_id)        REFERENCES venta (id),
    CONSTRAINT fk_dev_empleado FOREIGN KEY (empleado_id)     REFERENCES empleado (id),
    CONSTRAINT fk_dev_nc       FOREIGN KEY (nota_credito_id) REFERENCES nota_credito (id),
    CONSTRAINT chk_dev_montos CHECK (monto_devuelto > 0 AND monto_devuelto = subtotal + igv)
);
CREATE INDEX ix_dev_fecha ON devolucion (fecha);

CREATE TABLE devolucion_detalle (
    id               BIGINT        AUTO_INCREMENT PRIMARY KEY,
    devolucion_id    BIGINT        NOT NULL,
    venta_detalle_id BIGINT        NOT NULL,
    cantidad         INT           NOT NULL,
    monto            DECIMAL(10,2) NOT NULL,                -- cantidad × precio cobrado (con IGV)
    CONSTRAINT fk_devdet_dev   FOREIGN KEY (devolucion_id)    REFERENCES devolucion (id),
    CONSTRAINT fk_devdet_vdet  FOREIGN KEY (venta_detalle_id) REFERENCES venta_detalle (id),
    CONSTRAINT chk_devdet_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_devdet_monto    CHECK (monto > 0)
);
-- «cantidad devuelta ≤ vendida» ya lo exige venta_detalle.chk_vdet_devuelta (Sprint 4).

-- Gastos operativos del módulo de Finanzas (D4, C15)
CREATE TABLE gasto (
    id                 BIGINT        AUTO_INCREMENT PRIMARY KEY,
    sede_id            BIGINT        NOT NULL,
    fecha              DATE          NOT NULL,
    categoria          ENUM('SUELDOS','SERVICIOS_BASICOS','ALQUILER','OTROS') NOT NULL,
    monto              DECIMAL(10,2) NOT NULL,              -- tal como se pagó (PS6-7)
    descripcion        VARCHAR(200)  NOT NULL,
    empleado_id        BIGINT        NOT NULL,              -- quien lo registra
    empleado_pagado_id BIGINT        NULL,                  -- solo en sueldos
    fecha_registro     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    anulado            BOOLEAN       NOT NULL DEFAULT FALSE, -- PS6-7: no se borra
    motivo_anulacion   VARCHAR(200)  NULL,
    anulado_por        BIGINT        NULL,
    fecha_anulacion    DATETIME      NULL,
    CONSTRAINT fk_gasto_sede     FOREIGN KEY (sede_id)            REFERENCES sede (id),
    CONSTRAINT fk_gasto_empleado FOREIGN KEY (empleado_id)        REFERENCES empleado (id),
    CONSTRAINT fk_gasto_pagado   FOREIGN KEY (empleado_pagado_id) REFERENCES empleado (id),
    CONSTRAINT fk_gasto_anulador FOREIGN KEY (anulado_por)        REFERENCES empleado (id),
    CONSTRAINT chk_gasto_monto  CHECK (monto > 0),
    CONSTRAINT chk_gasto_sueldo CHECK (categoria <> 'SUELDOS' OR empleado_pagado_id IS NOT NULL),
    CONSTRAINT chk_gasto_anulado CHECK (anulado = FALSE OR motivo_anulacion IS NOT NULL)
);
CREATE INDEX ix_gasto_sede_fecha ON gasto (sede_id, fecha);
