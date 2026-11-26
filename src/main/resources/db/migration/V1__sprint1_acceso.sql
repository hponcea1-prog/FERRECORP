-- =====================================================================
-- FERRECORP · Sprint 1 · Sedes, empleados, roles y configuración
-- Aprobado en docs/sprint-1.md (sección 4).
-- La base de datos se crea una sola vez a mano:
--   CREATE DATABASE ferrecorp CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;
-- =====================================================================

-- Sedes del negocio (C09)
CREATE TABLE sede (
    id                     BIGINT       AUTO_INCREMENT PRIMARY KEY,
    nombre                 VARCHAR(100) NOT NULL,
    direccion              VARCHAR(200) NOT NULL,
    codigo_establecimiento CHAR(4)      NOT NULL,          -- código anexo SUNAT, ej. '0000'
    activo                 BOOLEAN      NOT NULL DEFAULT TRUE,
    fecha_creacion         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_sede_nombre UNIQUE (nombre),
    CONSTRAINT uq_sede_codigo UNIQUE (codigo_establecimiento)
);

-- Empleados y roles (RF01, RF02, RF35–RF37, RNF03)
CREATE TABLE empleado (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    nombres        VARCHAR(120) NOT NULL,
    usuario        VARCHAR(50)  NOT NULL,
    password_hash  CHAR(60)     NOT NULL,                  -- bcrypt
    rol            ENUM('ENCARGADO','VENDEDOR','CAJERO') NOT NULL,
    sede_id        BIGINT       NULL,                      -- NULL solo para un Encargado de todas las sedes (T3)
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por     BIGINT       NULL,                      -- NULL solo para el primer Encargado (T2)
    fecha_creacion DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    baja_por       BIGINT       NULL,
    fecha_baja     DATETIME     NULL,
    CONSTRAINT uq_empleado_usuario UNIQUE (usuario),
    CONSTRAINT fk_empleado_sede    FOREIGN KEY (sede_id)    REFERENCES sede (id),
    CONSTRAINT fk_empleado_creador FOREIGN KEY (creado_por) REFERENCES empleado (id),
    CONSTRAINT fk_empleado_baja    FOREIGN KEY (baja_por)   REFERENCES empleado (id),
    CONSTRAINT chk_empleado_sede   CHECK (rol = 'ENCARGADO' OR sede_id IS NOT NULL)
);

-- Parámetros del negocio (RF25, RF17/C07, C08, D3, RNF04)
CREATE TABLE configuracion (
    clave               VARCHAR(50)  PRIMARY KEY,
    valor               VARCHAR(255) NOT NULL,
    descripcion         VARCHAR(200) NOT NULL,
    actualizado_por     BIGINT       NULL,
    fecha_actualizacion DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_config_empleado FOREIGN KEY (actualizado_por) REFERENCES empleado (id)
);

INSERT INTO configuracion (clave, valor, descripcion) VALUES
('igv_tasa',                   '0.18',   'Tasa del IGV (RF25)'),
('monto_max_boleta_sin_dni',   '700.00', 'Hasta este total se permite boleta simple (C07)'),
('monto_min_apertura_caja',    '100.00', 'Mínimo en la primera apertura del día (C08)'),
('devolucion_horas_max',       '48',     'Plazo máximo para devoluciones (D3)'),
('sesion_inactividad_minutos', '5',      'Minutos sin actividad antes de cerrar la sesión (RNF04)');
