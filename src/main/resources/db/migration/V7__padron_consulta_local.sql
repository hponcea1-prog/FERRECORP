-- =====================================================================
-- FERRECORP · Padrón local de DNI y RUC (módulo de consulta intercambiable)
-- Aprobado el 2026-11-26: reemplaza a Decolecta mientras no haya API real.
-- =====================================================================

-- DNI → nombres. RENIEC no publica estos datos: aquí solo van datos de prueba (SIMULADO).
CREATE TABLE padron_dni (
    dni         CHAR(8)      PRIMARY KEY,
    nombres     VARCHAR(200) NOT NULL,
    origen      ENUM('SIMULADO') NOT NULL DEFAULT 'SIMULADO',
    fecha_carga DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_padron_dni CHECK (dni REGEXP '^[0-9]{8}$')
);

-- RUC → razón social, estado, condición y dirección.
-- SUNAT = cargado desde el «Padrón reducido del RUC» oficial; SIMULADO = datos de prueba.
CREATE TABLE padron_ruc (
    ruc          CHAR(11)     PRIMARY KEY,
    razon_social VARCHAR(250) NOT NULL,
    estado       VARCHAR(30)  NULL,
    condicion    VARCHAR(30)  NULL,
    direccion    VARCHAR(250) NULL,
    origen       ENUM('SIMULADO','SUNAT') NOT NULL DEFAULT 'SIMULADO',
    fecha_carga  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_padron_ruc CHECK (ruc REGEXP '^[0-9]{11}$')
);

-- Los clientes que salen del padrón de prueba quedan marcados como SIMULADO.
ALTER TABLE cliente MODIFY origen_datos ENUM('RENIEC','SUNAT','MANUAL','SIMULADO') NOT NULL DEFAULT 'MANUAL';
