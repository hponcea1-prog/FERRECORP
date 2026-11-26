-- =====================================================================
-- FERRECORP · Sprint 3 · Clientes y ticket de pedido
-- Aprobado en docs/sprint-3.md (sección 4) el 2026-11-26.
-- =====================================================================

-- Clientes: personas (DNI) y empresas (RUC) (RF10, RF11, CU27, CU28)
CREATE TABLE cliente (
    id                  BIGINT       AUTO_INCREMENT PRIMARY KEY,
    tipo_documento      ENUM('DNI','RUC') NOT NULL,
    numero_documento    VARCHAR(11)  NOT NULL,
    nombre_razon_social VARCHAR(200) NOT NULL,
    origen_datos        ENUM('RENIEC','SUNAT','MANUAL') NOT NULL DEFAULT 'MANUAL',  -- PS3-6
    registrado_por      BIGINT       NOT NULL,
    fecha_registro      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_cliente_documento UNIQUE (tipo_documento, numero_documento),     -- CU27 4.1
    CONSTRAINT fk_cliente_empleado FOREIGN KEY (registrado_por) REFERENCES empleado (id),
    CONSTRAINT chk_cliente_documento CHECK (
        (tipo_documento = 'DNI' AND numero_documento REGEXP '^[0-9]{8}$')
        OR (tipo_documento = 'RUC' AND numero_documento REGEXP '^[0-9]{11}$'))  -- CU27 3.1
);
CREATE INDEX ix_cliente_nombre ON cliente (nombre_razon_social);

-- Contador de tickets por sede y día (PS3-1)
CREATE TABLE ticket_correlativo (
    sede_id BIGINT NOT NULL,
    fecha   DATE   NOT NULL,
    ultimo  INT    NOT NULL,
    PRIMARY KEY (sede_id, fecha),
    CONSTRAINT fk_correlativo_sede FOREIGN KEY (sede_id) REFERENCES sede (id)
);

-- Ticket de pedido (RF13, RF16–RF18, RF21, C07)
CREATE TABLE ticket_pedido (
    id               BIGINT        AUTO_INCREMENT PRIMARY KEY,
    sede_id          BIGINT        NOT NULL,
    numero           VARCHAR(15)   NOT NULL,                 -- T-20261126-0001 (P7)
    vendedor_id      BIGINT        NOT NULL,
    tipo_comprobante ENUM('BOLETA','FACTURA') NOT NULL,
    identificacion   ENUM('SIN_DOCUMENTO','DNI','RUC') NOT NULL,
    cliente_id       BIGINT        NULL,
    subtotal         DECIMAL(10,2) NOT NULL,                 -- valor sin IGV (PS3-5)
    igv              DECIMAL(10,2) NOT NULL,
    total            DECIMAL(10,2) NOT NULL,                 -- lo que paga el cliente, IGV incluido
    estado           ENUM('PENDIENTE','PAGADO','ANULADO') NOT NULL DEFAULT 'PENDIENTE',
    fecha_creacion   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    motivo_anulacion VARCHAR(200)  NULL,                     -- se usan en el Sprint 4 (CU23)
    anulado_por      BIGINT        NULL,
    fecha_anulacion  DATETIME      NULL,
    CONSTRAINT uq_ticket_sede_numero UNIQUE (sede_id, numero),
    CONSTRAINT fk_ticket_sede     FOREIGN KEY (sede_id)     REFERENCES sede (id),
    CONSTRAINT fk_ticket_vendedor FOREIGN KEY (vendedor_id) REFERENCES empleado (id),
    CONSTRAINT fk_ticket_cliente  FOREIGN KEY (cliente_id)  REFERENCES cliente (id),
    CONSTRAINT fk_ticket_anulador FOREIGN KEY (anulado_por) REFERENCES empleado (id),
    -- Sin documento ⇔ sin cliente
    CONSTRAINT chk_ticket_cliente CHECK ((identificacion = 'SIN_DOCUMENTO') = (cliente_id IS NULL)),
    -- PS3-9 / RF18: factura solo con RUC; boleta sin documento o con DNI
    CONSTRAINT chk_ticket_comprobante CHECK (
        (tipo_comprobante = 'FACTURA' AND identificacion = 'RUC')
        OR (tipo_comprobante = 'BOLETA' AND identificacion IN ('SIN_DOCUMENTO','DNI'))),
    CONSTRAINT chk_ticket_montos CHECK (total > 0 AND subtotal >= 0 AND igv >= 0 AND total = subtotal + igv)
    -- La regla de S/ 700 (C07) se valida en el servicio porque el monto se lee de `configuracion`.
);
CREATE INDEX ix_ticket_sede_estado_fecha ON ticket_pedido (sede_id, estado, fecha_creacion);

-- Líneas del ticket (C11)
CREATE TABLE ticket_detalle (
    id              BIGINT        AUTO_INCREMENT PRIMARY KEY,
    ticket_id       BIGINT        NOT NULL,
    producto_id     BIGINT        NOT NULL,
    cantidad        INT           NOT NULL,
    precio_unitario DECIMAL(10,2) NOT NULL,                  -- con IGV; normal o mayorista
    es_mayorista    BOOLEAN       NOT NULL DEFAULT FALSE,
    subtotal        DECIMAL(10,2) NOT NULL,                  -- cantidad × precio_unitario (con IGV)
    CONSTRAINT uq_detalle_producto UNIQUE (ticket_id, producto_id),   -- PS3-4
    CONSTRAINT fk_detalle_ticket   FOREIGN KEY (ticket_id)   REFERENCES ticket_pedido (id),
    CONSTRAINT fk_detalle_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT chk_detalle_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_detalle_precio   CHECK (precio_unitario > 0),
    CONSTRAINT chk_detalle_subtotal CHECK (subtotal = cantidad * precio_unitario)
);
