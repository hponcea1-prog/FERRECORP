-- =====================================================================
-- FERRECORP · Sprint 4 · Caja, cobro y comprobante
-- Aprobado en docs/sprint-4.md (sección 4) el 2026-11-26.
-- =====================================================================

-- Cajas físicas de cada sede (C09)
CREATE TABLE caja (
    id             BIGINT      AUTO_INCREMENT PRIMARY KEY,
    sede_id        BIGINT      NOT NULL,
    nombre         VARCHAR(50) NOT NULL,
    activo         BOOLEAN     NOT NULL DEFAULT TRUE,
    fecha_creacion DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_caja_sede_nombre UNIQUE (sede_id, nombre),
    CONSTRAINT fk_caja_sede FOREIGN KEY (sede_id) REFERENCES sede (id)
);

-- Turno de un cajero en una caja (RF19, RF29, CU21, CU22, C08, C10)
CREATE TABLE sesion_caja (
    id                BIGINT        AUTO_INCREMENT PRIMARY KEY,
    caja_id           BIGINT        NOT NULL,
    cajero_id         BIGINT        NOT NULL,
    monto_inicial     DECIMAL(10,2) NOT NULL,
    fecha_apertura    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_cierre      DATETIME      NULL,
    total_efectivo    DECIMAL(12,2) NULL,                    -- se llenan al cerrar
    total_yape        DECIMAL(12,2) NULL,
    total_tarjeta     DECIMAL(12,2) NULL,
    efectivo_esperado DECIMAL(12,2) NULL,
    efectivo_contado  DECIMAL(12,2) NULL,
    diferencia        DECIMAL(12,2) NULL,                    -- negativa = faltante, positiva = sobrante (PS4-9)
    estado            ENUM('ABIERTA','PAUSADA','CERRADA') NOT NULL DEFAULT 'ABIERTA',
    -- PS4-2: solo valen mientras la sesión no está cerrada; NULL no choca en UNIQUE.
    caja_en_uso   BIGINT AS (IF(estado <> 'CERRADA', caja_id, NULL))   STORED,
    cajero_en_uso BIGINT AS (IF(estado <> 'CERRADA', cajero_id, NULL)) STORED,
    CONSTRAINT uq_sesion_caja_en_uso   UNIQUE (caja_en_uso),
    CONSTRAINT uq_sesion_cajero_en_uso UNIQUE (cajero_en_uso),
    CONSTRAINT fk_sesion_caja   FOREIGN KEY (caja_id)   REFERENCES caja (id),
    CONSTRAINT fk_sesion_cajero FOREIGN KEY (cajero_id) REFERENCES empleado (id),
    CONSTRAINT chk_sesion_monto CHECK (monto_inicial >= 0),
    CONSTRAINT chk_sesion_cierre CHECK (estado <> 'CERRADA' OR (fecha_cierre IS NOT NULL AND efectivo_contado IS NOT NULL))
);
CREATE INDEX ix_sesion_caja_apertura ON sesion_caja (caja_id, fecha_apertura);

-- Pausas sin arqueo (C10)
CREATE TABLE caja_pausa (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    sesion_caja_id BIGINT       NOT NULL,
    inicio         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fin            DATETIME     NULL,
    motivo         VARCHAR(200) NOT NULL,
    CONSTRAINT fk_pausa_sesion FOREIGN KEY (sesion_caja_id) REFERENCES sesion_caja (id)
);

-- Venta: el cobro de un ticket (RF22–RF27, D4, C14, C16, C19)
CREATE TABLE venta (
    id                      BIGINT        AUTO_INCREMENT PRIMARY KEY,
    ticket_id               BIGINT        NOT NULL,
    sesion_caja_id          BIGINT        NOT NULL,
    cajero_id               BIGINT        NOT NULL,
    cliente_id              BIGINT        NULL,
    metodo_pago             ENUM('EFECTIVO','YAPE','TARJETA') NOT NULL,
    monto_recibido          DECIMAL(10,2) NULL,              -- solo efectivo (CU08)
    vuelto                  DECIMAL(10,2) NULL,
    tipo_tarjeta            ENUM('DEBITO','CREDITO') NULL,   -- solo tarjeta (C19)
    numero_operacion        VARCHAR(30)   NULL,              -- Yape o voucher del POS (PS4-6)
    subtotal                DECIMAL(10,2) NOT NULL,
    igv                     DECIMAL(10,2) NOT NULL,
    total                   DECIMAL(10,2) NOT NULL,
    estado                  ENUM('COMPLETADA','ANULADA') NOT NULL DEFAULT 'COMPLETADA',
    fecha_venta             DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_limite_devolucion DATETIME      NOT NULL,          -- PS4-8
    motivo_anulacion        VARCHAR(200)  NULL,              -- Sprint 5 (RF33, solo el Encargado)
    anulado_por             BIGINT        NULL,
    fecha_anulacion         DATETIME      NULL,
    CONSTRAINT uq_venta_ticket UNIQUE (ticket_id),            -- un ticket se cobra una sola vez
    CONSTRAINT fk_venta_ticket   FOREIGN KEY (ticket_id)      REFERENCES ticket_pedido (id),
    CONSTRAINT fk_venta_sesion   FOREIGN KEY (sesion_caja_id) REFERENCES sesion_caja (id),
    CONSTRAINT fk_venta_cajero   FOREIGN KEY (cajero_id)      REFERENCES empleado (id),
    CONSTRAINT fk_venta_cliente  FOREIGN KEY (cliente_id)     REFERENCES cliente (id),
    CONSTRAINT fk_venta_anulador FOREIGN KEY (anulado_por)    REFERENCES empleado (id),
    CONSTRAINT chk_venta_montos CHECK (total > 0 AND total = subtotal + igv),
    CONSTRAINT chk_venta_efectivo CHECK (metodo_pago <> 'EFECTIVO'
        OR (monto_recibido >= total AND vuelto = monto_recibido - total)),
    CONSTRAINT chk_venta_no_efectivo CHECK (metodo_pago = 'EFECTIVO'
        OR (monto_recibido IS NULL AND vuelto IS NULL AND numero_operacion IS NOT NULL)),
    CONSTRAINT chk_venta_tarjeta CHECK ((metodo_pago = 'TARJETA') = (tipo_tarjeta IS NOT NULL))
);
CREATE INDEX ix_venta_fecha ON venta (fecha_venta);

-- Líneas de la venta con el costo vigente al cobrar (D4)
CREATE TABLE venta_detalle (
    id                BIGINT        AUTO_INCREMENT PRIMARY KEY,
    venta_id          BIGINT        NOT NULL,
    producto_id       BIGINT        NOT NULL,
    cantidad          INT           NOT NULL,
    precio_unitario   DECIMAL(10,2) NOT NULL,                -- con IGV, el del ticket (PS4-5)
    costo_unitario    DECIMAL(12,4) NOT NULL,                -- costo promedio de la sede al cobrar
    subtotal          DECIMAL(10,2) NOT NULL,
    cantidad_devuelta INT           NOT NULL DEFAULT 0,      -- Sprint 6
    CONSTRAINT fk_vdet_venta    FOREIGN KEY (venta_id)    REFERENCES venta (id),
    CONSTRAINT fk_vdet_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT chk_vdet_cantidad  CHECK (cantidad > 0),
    CONSTRAINT chk_vdet_devuelta  CHECK (cantidad_devuelta BETWEEN 0 AND cantidad),
    CONSTRAINT chk_vdet_subtotal  CHECK (subtotal = cantidad * precio_unitario)
);

-- Series y correlativos por sede (RF26, C09, PS4-1). Las de nota de crédito se usan en el Sprint 5.
CREATE TABLE serie_comprobante (
    id            BIGINT  AUTO_INCREMENT PRIMARY KEY,
    sede_id       BIGINT  NOT NULL,
    tipo          ENUM('BOLETA','FACTURA','NC_BOLETA','NC_FACTURA') NOT NULL,
    serie         CHAR(4) NOT NULL,
    ultimo_numero INT     NOT NULL DEFAULT 0,
    CONSTRAINT uq_serie_sede_tipo UNIQUE (sede_id, tipo),
    CONSTRAINT uq_serie_codigo    UNIQUE (serie),
    CONSTRAINT fk_serie_sede FOREIGN KEY (sede_id) REFERENCES sede (id),
    CONSTRAINT chk_serie_numero CHECK (ultimo_numero >= 0)
);

-- Comprobante electrónico (RF25, RF26, RF28, CU10, C14)
CREATE TABLE comprobante (
    id                 BIGINT        AUTO_INCREMENT PRIMARY KEY,
    venta_id           BIGINT        NOT NULL,
    tipo               ENUM('BOLETA','FACTURA') NOT NULL,
    serie              CHAR(4)       NOT NULL,
    numero             INT           NOT NULL,
    fecha_emision      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cliente_tipo_doc   ENUM('DNI','RUC') NULL,               -- NULL en boleta simple
    cliente_num_doc    VARCHAR(11)   NULL,
    cliente_nombre     VARCHAR(200)  NOT NULL,                -- «CLIENTES VARIOS» en boleta simple
    subtotal           DECIMAL(10,2) NOT NULL,
    igv                DECIMAL(10,2) NOT NULL,
    total              DECIMAL(10,2) NOT NULL,
    estado             ENUM('EMITIDO','ANULADO') NOT NULL DEFAULT 'EMITIDO',
    estado_sunat       ENUM('PENDIENTE_ENVIO','ACEPTADO','RECHAZADO') NOT NULL DEFAULT 'PENDIENTE_ENVIO',
    json_enviado       MEDIUMTEXT    NULL,                    -- Sprint 5 (PS4-7)
    cdr_respuesta      MEDIUMTEXT    NULL,
    intentos_envio     INT           NOT NULL DEFAULT 0,
    fecha_ultimo_envio DATETIME      NULL,
    CONSTRAINT uq_comprobante_venta  UNIQUE (venta_id),
    CONSTRAINT uq_comprobante_numero UNIQUE (serie, numero),
    CONSTRAINT fk_comprobante_venta FOREIGN KEY (venta_id) REFERENCES venta (id),
    CONSTRAINT chk_comprobante_cliente CHECK ((cliente_tipo_doc IS NULL) = (cliente_num_doc IS NULL)),
    CONSTRAINT chk_comprobante_factura CHECK (tipo <> 'FACTURA' OR cliente_tipo_doc = 'RUC'),
    CONSTRAINT chk_comprobante_montos CHECK (total > 0 AND total = subtotal + igv)
);

-- Series de las sedes que ya existen (PS4-1). Las sedes nuevas reciben sus series al registrarse.
INSERT INTO serie_comprobante (sede_id, tipo, serie)
SELECT id, 'BOLETA',     CONCAT('B',  LPAD(id, 3, '0')) FROM sede UNION ALL
SELECT id, 'FACTURA',    CONCAT('F',  LPAD(id, 3, '0')) FROM sede UNION ALL
SELECT id, 'NC_BOLETA',  CONCAT('BC', LPAD(id, 2, '0')) FROM sede UNION ALL
SELECT id, 'NC_FACTURA', CONCAT('FC', LPAD(id, 2, '0')) FROM sede;

-- Datos del emisor (PS4-10). Los valores los das tú; vacío = «(por configurar)».
INSERT INTO configuracion (clave, valor, descripcion) VALUES
('empresa_ruc',              '', 'RUC del emisor de comprobantes (PS4-10)'),
('empresa_razon_social',     '', 'Razón social del emisor (PS4-10)'),
('empresa_nombre_comercial', 'FERRECORP', 'Nombre comercial que se imprime (D6)'),
('empresa_direccion_fiscal', '', 'Dirección fiscal del emisor (PS4-10)');
