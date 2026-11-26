# Sprint 4 — Caja, cobro y comprobante (sin SUNAT real)

> **Estado:** SQL y propuestas PS4-1 a PS4-11 **aprobados** el 2026-11-26 y registrados en la bitácora como **C24**.
> **Programado:** migración V4 aplicada en MySQL, backend y pantallas listos, **63 pruebas automáticas en verde** (15 nuevas).
> **Sprint 4 terminado:** probado en el navegador el 2026-11-26. **Pendiente:** los datos del emisor (PS4-10).

**Prueba en el navegador (2026-11-26).** El usuario hizo el flujo de cobro completo con Caja_Esperanza, y Claude probó el resto y revisó la base de datos.

| Caso | Resultado |
|---|---|
| Cajas (Encargado de sede) | Nombre repetido, otra sede y nombre vacío rechazados ✔ |
| Apertura 12:46 con S/ 100 (primera del día) | ✔ C08 |
| Reapertura 13:18 con S/ 99.99 | Aceptada, porque no era la primera del día ✔ PS4-3 |
| Cobro en efectivo (0001, S/ 1,031.50) | Vuelto S/ 8.50, `B001-00000001` ✔ |
| Cobro con Yape (0002, 0005) y tarjeta (0003) | `B001-00000002`, `B001-00000003`, `F001-00000001` ✔ (la factura lleva su propia serie) |
| 0004: 12 cintas con 10 en stock | «Stock insuficiente… (disponible: 10, pedido: 12)», nada guardado; luego anulado con motivo ✔ |
| Ticket pagado / anulado / inexistente | «El ticket ya fue pagado», «El ticket está anulado: Insuficiente Stock», «Ticket no encontrado» ✔ |
| Pausa | Pide motivo; con la caja en pausa, «La caja está en pausa: reanúdela para cobrar» ✔ |
| Cierre 1 (usuario) | Esperado 1,131.50 = 100 + 1,031.50 en efectivo; Yape 32.00; tarjeta 1.20; **cuadra** ✔ |
| Cierre 2 (pantalla) | Faltante **S/ 0.09** calculado en vivo y guardado (−0.09) ✔. D2: última caja, 0 tickets por anular ✔ |
| Kardex y costo (D4) | 7 movimientos `VENTA` con el stock resultante; cada línea guarda el costo promedio vigente ✔ |
| Plazo de devolución | Venta + 48 h ✔ |

**Hallazgo de negocio (PS4-12, aprobada e implementada como aviso el 2026-11-26; 66 pruebas):** se vendió **por debajo del costo**.
- Cemento: precio mayorista S/ 50.00, con un costo promedio de S/ 51.00.
- Clavos: precio mayorista S/ 0.05, con un costo de S/ 0.10.

El sistema no avisa cuando un precio (sin IGV) queda por debajo del costo promedio.

**No probado en el navegador después de las ventas:** la pantalla «Ventas» del Encargado. Su consulta y sus permisos los cubren las pruebas automáticas.

## 0. Qué se programó

| Capa | Archivos |
|---|---|
| Migración | `db/migration/V4__sprint4_caja_venta.sql` |
| model | `Caja`, `SesionCaja`, `CajaPausa`, `Venta`, `VentaDetalle`, `SerieComprobante`, `Comprobante` |
| repository | `CajaRepository`, `SesionCajaRepository`, `CajaPausaRepository`, `VentaRepository`, `SerieComprobanteRepository` (bloqueo de la serie), `ComprobanteRepository` |
| service | `CajaService`, `SesionCajaService` (abrir, pausar, cerrar, D2), `CobroService` (CU07 en una transacción), `ComprobanteService` (serie y correlativo), `VentaConsultaService` (CU15, CU16) |
| controller | `CajaController`, `MiCajaController`, `CobroController`, `VentaController` |
| Pantallas | `panel.html` (Mi caja, Cobrar, Cajas, Ventas, diálogos), `js/caja.js` |
| Pruebas | `CobroServiceTest` (8), `SesionCajaServiceTest` (6), `RutasPorRolTest` (+1) |

**API:**

| Método | Ruta | Rol |
|---|---|---|
| GET / POST / PATCH | `/api/cajas`, `/api/cajas/{id}/activo?valor=` | Encargado |
| GET | `/api/mi-caja`, `/api/mi-caja/disponibles` | Cajero |
| POST | `/api/mi-caja/abrir`, `/pausar`, `/reanudar`, `/cerrar` | Cajero |
| GET | `/api/cobro/tickets?numero=` | Cajero |
| POST | `/api/cobro/tickets/{id}/cobrar`, `/api/cobro/tickets/{id}/anular` | Cajero |
| GET | `/api/ventas?desde=&hasta=&sedeId=&vendedorId=&cliente=&productoId=`, `/api/ventas/{id}` | Encargado |

## 1. Objetivo del sprint

Que el **Cajero** abra su caja, atienda el ticket que trae el cliente y lo cobre con efectivo, Yape o tarjeta. Al cobrar:
- se descuenta el stock;
- se registra la venta con su costo (D4);
- se emite la boleta o factura con número correlativo de la sede y se imprime;
- después se entregan los productos (D1).

El Cajero también puede pausar la caja, anular tickets y cerrarla con arqueo. Al cerrar la última caja de la sede se anulan los tickets pendientes (D2).
El **Encargado** registra las cajas de cada sede y consulta las ventas, con el tiempo que queda del plazo de devolución (C14).

**No entra en este sprint:**
- el envío a SUNAT, el JSON y el CDR: los comprobantes quedan «Pendiente de envío» hasta el Sprint 5;
- la anulación de ventas y las devoluciones, porque necesitan la Nota de Crédito (Sprints 5 y 6);
- la ganancia del periodo en CU15 (Sprint 6, con el módulo de gastos).

## 2. Backlog del sprint

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU4.1 | Como **Encargado**, quiero registrar las cajas de cada sede. | C09 | Nombre único dentro de la sede («Caja 1», «Caja 2»). Activar y desactivar. |
| HU4.2 | Como **Cajero**, quiero abrir una caja de mi sede con su monto inicial. | RF19, CU21, C08 | Solo cajas libres de su sede. **La primera apertura del día de esa caja exige al menos S/ 100.00** (`configuracion`). Las siguientes, al menos S/ 0. Si ya tiene una caja abierta → «La caja ya está abierta». |
| HU4.3 | Como **Cajero**, quiero pausar y reanudar mi caja. | C10 | La pausa pide motivo y no hace arqueo. Mientras está pausada **no se cobra**. |
| HU4.4 | Como **Cajero**, quiero buscar un ticket por número y ver su detalle. | RF20, CU20 | Solo tickets de su sede. «Ticket no encontrado». Si está pagado o anulado, muestra el estado y no deja seguir. |
| HU4.5 | Como **Cajero**, quiero anular un ticket pendiente con motivo. | RF21, CU23 | El motivo es obligatorio. Se guardan el usuario, la fecha y la hora. El stock no cambia. |
| HU4.6 | Como **Cajero**, quiero cobrar en **efectivo** y que el sistema calcule el vuelto. | RF22, RF23, CU07, CU08 | Si lo recibido es menor que el total → «Monto insuficiente». Si es igual, vuelto S/ 0.00. |
| HU4.7 | Como **Cajero**, quiero cobrar con **Yape** o **tarjeta**. | RF22, C16, C19 | Yape: confirmación manual y número de operación. Tarjeta: débito o crédito, número de operación del voucher del POS. |
| HU4.8 | Como **sistema**, quiero descontar el stock y registrar la venta al cobrar. | RF27, CU07 6, RNF06, D4 | Bloquea el stock de la sede. Si ya no alcanza → «Stock insuficiente» y no se cobra (el ticket sigue pendiente). Cada línea guarda el **costo promedio vigente**. Hay kardex `VENTA`. El ticket pasa a **Pagado**. |
| HU4.9 | Como **sistema**, quiero emitir el comprobante con numeración correlativa. | RF25, RF26, CU10, C14 | Serie de la sede, número correlativo sin huecos ni repetidos, cliente copiado («CLIENTES VARIOS» en la boleta simple), subtotal, IGV y total. Estado SUNAT **«Pendiente de envío»**. El impreso muestra el **código de cada producto** y la **fecha límite de devolución** (48 h). El Cajero ve «Venta completada». |
| HU4.10 | Como **Cajero**, quiero cerrar mi caja con arqueo. | RF29, CU22, D2 | Resumen por método (efectivo, Yape, tarjeta). Efectivo esperado = monto inicial + cobros en efectivo. Diferencia: **faltante** o **sobrante**. **Si es la última caja abierta o pausada de la sede**, anula los tickets pendientes. |
| HU4.11 | Como **Encargado**, quiero consultar las ventas y ver su detalle. | CU15, CU16, C14 | Filtros: fechas, sede, producto, cliente y vendedor. Número y total de ventas. En el detalle: comprobante, cliente, vendedor, cajero, productos, método de pago y reimpresión. Columna con el **tiempo restante del plazo de 48 h**: `EN PLAZO` o `PLAZO VENCIDO`. Los estados `DEVUELTA` y `DEVUELTA PARCIAL` llegan en el Sprint 6. |

## 3. Propuestas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| PS4-1 | **Series por sede:** boleta `B` y factura `F` más el id de la sede con 3 dígitos (sede 1 → `B001`/`F001`, sede 2 → `B002`/`F002`). Se crean solas para cada sede. Numeración de 8 dígitos: `B001-00000001`. | Es lo que dice C09. Cada sede numera aparte y dos cajas nunca sacan el mismo número, porque la fila de la serie se bloquea al emitir. |
| PS4-2 | **Una caja, un cajero; un cajero, una caja:** lo exige la base de datos con dos columnas calculadas `UNIQUE` (solo cuentan las sesiones abiertas o pausadas). | C09. No depende solo del código. |
| PS4-3 | **«Primera apertura del día»** = no hay ninguna sesión de **esa caja** abierta hoy (hora de Lima). Las reaperturas del mismo día aceptan desde S/ 0. | C08 habla de la primera apertura del día de cada caja. |
| PS4-4 | **D2 por sede:** una caja **pausada cuenta como abierta**. Al cerrar la última, se anulan **todos los tickets pendientes de la sede** con fecha de hoy o anterior, con el motivo «Anulado automáticamente al cerrar la última caja del día», a nombre del cajero que cerró. | Si no, una pausa provocaría la anulación. Y un ticket olvidado de ayer no debe quedar pendiente para siempre. |
| PS4-5 | **Se cobra el precio del ticket**, aunque el Encargado haya cambiado el precio después. Solo se vuelve a revisar el stock. | El cliente recibió un ticket con un total; el cajero no debe cobrarle otro. |
| PS4-6 | **Número de operación obligatorio** en Yape y en tarjeta. | Es la única prueba del pago para el arqueo y para los reclamos (C16, C19). |
| PS4-7 | **El JSON y el envío a SUNAT pasan al Sprint 5.** En este sprint, `json_enviado` y `cdr_respuesta` quedan vacíos y todo comprobante nace como `PENDIENTE_ENVIO`. | El formato del JSON depende del proveedor de facturación electrónica que se elija en el Sprint 5. |
| PS4-8 | **Plazo de devolución:** `fecha_limite_devolucion = fecha de la venta + devolucion_horas_max` (48 h, de `configuracion`). | D3 y C14. |
| PS4-9 | El **efectivo esperado** es el monto inicial más el total de las ventas en efectivo. El vuelto ya sale de lo recibido, así que no se resta otra vez. Diferencia = contado − esperado: **negativa = faltante**, **positiva = sobrante**. | CU22 4.1. |
| PS4-10 | **Datos del emisor en `configuracion`:** RUC, razón social, nombre comercial y dirección fiscal de FERRECORP, para el encabezado del comprobante. **Necesito que me des los valores.** Si quedan vacíos, el impreso dice «(por configurar)». | Todo comprobante electrónico lleva el RUC y la razón social del emisor. No los invento. |
| PS4-11 | **Ventas del Encargado (CU15):** el Encargado general ve todas las sedes y el de sede, solo la suya (C21). | Igual que en el resto del sistema. |

## 4. SQL propuesto (migración `V4__sprint4_caja_venta.sql`)

```sql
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
```

**Notas**
- **Cobro en una sola transacción** (CU07 pasos 5–7, CU10 pasos 1–3). Se bloquean el ticket, el stock de cada producto y la serie. Si algo falla, como el stock insuficiente, no se guarda nada y el ticket sigue pendiente (CU20 4.1).
- Los totales del cierre (`total_efectivo`, `total_yape`, `total_tarjeta`) se calculan sumando las ventas de la sesión y se guardan al cerrar.
- Las series de nota de crédito (`BC01`, `FC01`, …) ya quedan creadas, pero se usan recién en el Sprint 5.

## 5. Pantallas

- **Cajero → Mi caja:**
  - sin caja abierta: elegir una caja libre de su sede y el monto inicial;
  - con la caja abierta: el estado, Pausar o Reanudar y Cerrar caja con arqueo.
- **Cajero → Cobrar:** número del ticket → detalle → método de pago:
  - efectivo, con el vuelto calculado en vivo;
  - Yape, con el número de operación;
  - tarjeta, con débito o crédito y el número de operación.
  - Al confirmar: «**Venta completada**» y el comprobante para imprimir. Desde el detalle también se puede **anular el ticket** con motivo.
- **Encargado → Cajas:** registrar, listar y activar o desactivar las cajas de cada sede, con quién la tiene abierta.
- **Encargado → Ventas:** filtros, totales, la columna de plazo con el tiempo restante y el detalle con reimpresión.
