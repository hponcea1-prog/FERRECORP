-- =====================================================================
-- FERRECORP · Sprint 5 · RENIEC, SUNAT y nota de crédito
-- Aprobado en docs/sprint-5.md (sección 4) el 2026-11-26.
-- =====================================================================

-- PS5-4: dirección fiscal del cliente (obligatoria para factura)
ALTER TABLE cliente ADD COLUMN direccion VARCHAR(250) NULL AFTER nombre_razon_social;

-- Respuesta legible de SUNAT y enlace al PDF del proveedor (HU5.4, HU5.7)
ALTER TABLE comprobante
    ADD COLUMN sunat_descripcion VARCHAR(500) NULL AFTER estado_sunat,
    ADD COLUMN enlace_pdf        VARCHAR(500) NULL AFTER sunat_descripcion;

-- Datos de la anulación en el comprobante (CU24 5, RNF15)
ALTER TABLE comprobante
    ADD COLUMN motivo_anulacion VARCHAR(200) NULL,
    ADD COLUMN anulado_por      BIGINT       NULL,
    ADD COLUMN fecha_anulacion  DATETIME     NULL,
    ADD CONSTRAINT fk_comprobante_anulador FOREIGN KEY (anulado_por) REFERENCES empleado (id);

-- Nota de crédito electrónica (C17, RF33; en el Sprint 6 también RF34)
CREATE TABLE nota_credito (
    id                 BIGINT        AUTO_INCREMENT PRIMARY KEY,
    comprobante_id     BIGINT        NOT NULL,              -- el comprobante que modifica
    venta_id           BIGINT        NOT NULL,
    tipo               ENUM('NC_BOLETA','NC_FACTURA') NOT NULL,
    serie              CHAR(4)       NOT NULL,              -- BC01 / FC01 … (PS4-1)
    numero             INT           NOT NULL,
    motivo_sunat       ENUM('ANULACION_OPERACION','DEVOLUCION_ITEMS') NOT NULL,  -- Nubefact: 1 y 7
    motivo             VARCHAR(200)  NOT NULL,              -- lo que escribió el Encargado
    subtotal           DECIMAL(10,2) NOT NULL,
    igv                DECIMAL(10,2) NOT NULL,
    total              DECIMAL(10,2) NOT NULL,
    fecha_emision      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    empleado_id        BIGINT        NOT NULL,
    estado_sunat       ENUM('PENDIENTE_ENVIO','ACEPTADO','RECHAZADO') NOT NULL DEFAULT 'PENDIENTE_ENVIO',
    sunat_descripcion  VARCHAR(500)  NULL,
    enlace_pdf         VARCHAR(500)  NULL,
    json_enviado       MEDIUMTEXT    NULL,
    cdr_respuesta      MEDIUMTEXT    NULL,
    intentos_envio     INT           NOT NULL DEFAULT 0,
    fecha_ultimo_envio DATETIME      NULL,
    CONSTRAINT uq_nc_numero UNIQUE (serie, numero),
    CONSTRAINT fk_nc_comprobante FOREIGN KEY (comprobante_id) REFERENCES comprobante (id),
    CONSTRAINT fk_nc_venta       FOREIGN KEY (venta_id)       REFERENCES venta (id),
    CONSTRAINT fk_nc_empleado    FOREIGN KEY (empleado_id)    REFERENCES empleado (id),
    CONSTRAINT chk_nc_montos CHECK (total > 0 AND total = subtotal + igv)
);
CREATE INDEX ix_nc_estado_sunat ON nota_credito (estado_sunat);
CREATE INDEX ix_comprobante_estado_sunat ON comprobante (estado_sunat);

-- PS5-7: parámetros del reintento
INSERT INTO configuracion (clave, valor, descripcion) VALUES
('facturacion_reintento_minutos', '5',  'Cada cuántos minutos se reintentan los comprobantes pendientes (PS5-7)'),
('facturacion_max_intentos',      '10', 'Intentos automáticos por comprobante antes de esperar el reenvío manual (PS5-7)');
