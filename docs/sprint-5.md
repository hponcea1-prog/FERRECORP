# Sprint 5 — RENIEC, SUNAT y nota de crédito

> **Estado:** SQL y propuestas PS5-1 a PS5-10 **aprobados** el 2026-11-26 y registrados en la bitácora como **C25**.
> **Programado:** migración V5 aplicada, conectores, servicios y pantallas listos, **83 pruebas automáticas en verde** (17 nuevas).
> **Sprint 5 terminado:** probado en el navegador el 2026-11-26 con un Encargado de Trujillo_Esperanza. **Pendiente de tu lado:** las cuentas de Decolecta y Nubefact. Sin ellas, la consulta pasa al registro manual y los comprobantes quedan pendientes.

**Prueba en el navegador (2026-11-26):**

| Caso | Resultado |
|---|---|
| Ventas (CU15) | Las 4 ventas, con «EN PLAZO · quedan 47 h 24 min» ✔ (la pantalla del Sprint 4 quedó probada) |
| Detalle F001-00000001 (CU16) | Factura con el código del producto, «Puede devolver hasta 28/11», el aviso «Pendiente de envío» y el botón «Anular venta» ✔ |
| Anular sin motivo | «Ingrese el motivo de la anulación» ✔ (CU24 2.1) |
| Anular con motivo | Venta **ANULADA** en el listado; el total del periodo deja de contarla (S/ 1,051.70) ✔ |
| Stock y kardex | Cinta P0005: 8 → **10** al costo S/ 5.00; movimiento `ANULACION_VENTA` +2 con el motivo ✔ |
| Comprobante | F001-00000001 **ANULADO** con motivo ✔ |
| Nota de crédito | **FC01-00000001**, `NC_FACTURA`, `ANULACION_OPERACION`, S/ 13.00; JSON tipo 3 que modifica F001-1; serie FC01 en 1 ✔ |
| Envío sin facturador | «Pendiente de envío» con el mensaje «Facturador electrónico no configurado…», 1 intento ✔ (CU10 5.1) |
| Pantalla Comprobantes | Aviso de facturador no configurado y la nota «FC01-00000001 → F001-00000001» ✔ |
| DNI nuevo sin token | 503 «Servicio de consulta no disponible» ✔ (CU05 2.1) |
| DNI ya registrado | Sale del registro local, sin consultar al proveedor ✔ (PS5-2) |
| RUC de 4 dígitos | «El RUC debe tener 11 dígitos» ✔ |

**Pendientes y observaciones:**
- La empresa de prueba «PRUEBA Empresa Sprint 3 SAC» no tiene dirección porque se registró antes de PS5-4. Cuando Nubefact esté configurado, su factura y su nota pueden ser rechazadas por falta de `cliente_direccion`.
- No se probaron contra los servicios reales la consulta exitosa, el envío aceptado ni el reintento automático, porque faltan las cuentas. Están cubiertos por pruebas automáticas con respuestas simuladas.

**Decisiones tomadas el 2026-11-26:**
- **DNI/RUC:** conector configurable a un proveedor. Tú creas la cuenta y pones el token en una variable de entorno.
- **SUNAT:** el sistema genera el JSON de cada comprobante y tiene un conector a Nubefact, que funciona con una cuenta demo gratuita. Sin cuenta, todo queda «Pendiente de envío».

**Fuentes consultadas** (documentación oficial, leída el 2026-11-26):
- Decolecta (antes apis.net.pe): `decolecta.gitbook.io`.
- Nubefact: «NUBEFACT DOC API JSON», manual v3.1, enlazado desde `nubefact.com/integracion`.

## 1. Objetivo del sprint

1. El Vendedor identifica al cliente por **DNI o RUC** y el nombre o la razón social se completan solos (CU05, CU06).
2. Cada comprobante genera su **JSON** y se **envía** al facturador electrónico. Si SUNAT o el proveedor no responden en 5 segundos, queda «Pendiente de envío» y se reintenta después, **sin frenar la venta** (RF28, CU10, RNF17).
3. El Encargado puede **anular una venta**: se devuelve el stock y se emite una **Nota de Crédito electrónica** (RF33, CU24, C17).

**No entra en este sprint** (queda para el Sprint 6):
- las devoluciones parciales con su nota de crédito (RF34, RF38);
- el reporte mensual para el contador (C17);
- el módulo de Finanzas.

## 2. Backlog

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU5.1 | Como **Vendedor**, quiero escribir un DNI y que aparezca el nombre completo. | RF14, CU05 | Primero busca en el registro local. Si no está, consulta RENIEC (vía el proveedor). Si responde: guarda el cliente con `origen_datos = RENIEC`. **5 s sin respuesta** o sin token → «Servicio de consulta no disponible» y registro manual (CU05 2.1). Si no existe → «DNI no encontrado» y registro manual (3.1). |
| HU5.2 | Como **Vendedor**, quiero escribir un RUC y que aparezcan la razón social y la dirección. | RF15, CU06 | Igual que HU5.1, con «RUC no encontrado». Guarda la **dirección fiscal**, necesaria para la factura. Muestra el **estado** y la **condición** (por ejemplo, ACTIVO / HABIDO). |
| HU5.3 | Como **sistema**, quiero generar el JSON de cada comprobante. | RF28, CU10 4 | Formato Nubefact: tipo, serie, número, cliente, fecha, totales e ítems con valor sin IGV y precio con IGV. Se guarda en `json_enviado`. Si falla → «No se pudo generar el archivo del comprobante» y la venta sigue registrada (CU10 4.1). |
| HU5.4 | Como **sistema**, quiero enviar el comprobante y guardar la respuesta. | RF28, CU10 5, RNF17 | Aceptado → `ACEPTADO`, con la respuesta y el enlace al PDF. Rechazado → `RECHAZADO`, con el mensaje de SUNAT. Sin respuesta en 5 s o sin cuenta configurada → `PENDIENTE_ENVIO` y aviso al Cajero, que **igual imprime** (CU10 5.1). |
| HU5.5 | Como **sistema**, quiero reintentar los pendientes. | RNF17 | Reintento automático periódico. El Encargado también puede **reenviar a mano**. |
| HU5.6 | Como **Encargado**, quiero anular una venta con motivo. | RF33, CU24, RNF15, RNF16, C17 | Solo el Encargado. Motivo obligatorio. Devuelve el stock (kardex `ANULACION_VENTA`). La venta y el comprobante quedan «Anulado» con usuario, fecha, hora y motivo. Se emite y envía una **Nota de Crédito** (tipo 1, «Anulación de la operación») con la serie de la sede (`BC01` / `FC01`). Si la venta ya está anulada, no deja anularla otra vez (CU16 2.1). |
| HU5.7 | Como **Encargado**, quiero ver el estado ante SUNAT de los comprobantes y notas. | RNF17 | Lista con el estado (pendiente, aceptado, rechazado), el mensaje de SUNAT, los intentos, el botón «Reenviar» y el enlace al PDF. |

## 3. Propuestas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| PS5-1 | **Proveedor de DNI/RUC: Decolecta.** El token va en la variable de entorno `DECOLECTA_TOKEN`. **Aviso:** su página dice que la validación de identidad (DNI) puede requerir un convenio privado, y el plan gratuito es de 100 o 1,000 consultas al mes (sus propias páginas no coinciden). El conector queda aislado: cambiar de proveedor es cambiar una sola clase. | Fue tu decisión. El token nunca va en el código. |
| PS5-2 | **Primero el registro local, después el proveedor.** Un cliente que ya existe no gasta consultas. | Cuida la cuota gratuita y es más rápido. |
| PS5-3 | Si el RUC no está **ACTIVO / HABIDO**, se **avisa** al Vendedor, pero no se bloquea. | Facturar a un contribuyente no habido es un riesgo tributario para el cliente; la decisión es del negocio. |
| PS5-4 | **Columna nueva `cliente.direccion`.** Se llena con la consulta de RUC o a mano. **Es obligatoria para facturar** (Nubefact la exige en facturas). | El manual de Nubefact solo la deja como opcional en boletas. |
| PS5-5 | **Facturador: Nubefact.** La ruta y el token van en las variables de entorno `NUBEFACT_RUTA` y `NUBEFACT_TOKEN`. Las series actuales (`B001`, `F001`, `BC01`, `FC01`) ya cumplen su regla: B para boletas y sus notas, F para facturas y sus notas. | Fue tu decisión. La cuenta demo se crea gratis en `nubefact.com/register`. |
| PS5-6 | **El envío ocurre después de guardar el cobro**, fuera de la transacción, con un **límite de 5 s**. El Cajero ve «Venta completada» y el estado del envío. | RNF17: SUNAT caída no debe frenar la venta ni deshacer el cobro. |
| PS5-7 | **Reintento automático cada 5 minutos**, hasta 10 intentos por comprobante. Después queda pendiente para el reenvío manual. Si el proveedor responde «el documento ya existe» (código 23), se **consulta** su estado en vez de duplicarlo. | Recupera las caídas solo, sin reintentar para siempre. |
| PS5-8 | **Anular venta:** el stock vuelve **al costo con que se vendió**, recalculando el costo promedio (D4). **Sin límite de tiempo**, porque las 48 h de D3 son para devoluciones. La devolución del dinero al cliente no pasa por la caja del día; aparecerá en Finanzas (Sprint 6). | CU24 no fija un plazo ni dice de qué caja sale el dinero. **Confirma si estás de acuerdo con «sin límite».** |
| PS5-9 | **Pantalla nueva del Encargado: «Comprobantes»**, con los comprobantes y las notas de crédito, su estado SUNAT, «Reenviar» y el PDF. | Para vigilar los pendientes y rechazados (RNF17). |
| PS5-10 | **Privacidad (RNF18):** la consulta de DNI/RUC solo la usan el Vendedor y el Encargado, y **no se escriben nombres ni documentos en los registros** del servidor. | Ley 29733. |

**Riesgo conocido:** los 4 comprobantes que ya existen (del 26/11) se reenviarán cuando configures Nubefact. El manual dice que la fecha de emisión debe ser la del día, así que **pueden ser rechazados** si se envían otro día. Si pasa, quedan «Rechazado» con el mensaje de SUNAT, a la vista.

## 4. SQL propuesto (migración `V5__sprint5_sunat_nota_credito.sql`)

```sql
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
```

**Notas**
- **Secretos fuera del código y de la base de datos:** los tokens van en las variables de entorno `DECOLECTA_TOKEN`, `NUBEFACT_RUTA` y `NUBEFACT_TOKEN`, que defines tú, como `DB_PASSWORD`.
- **Anulación en una sola transacción:**
  - se bloquean la venta y el stock;
  - se devuelve el stock;
  - venta y comprobante pasan a ANULADO;
  - la nota de crédito toma su número de la serie bloqueada.

  El **envío** de la nota va después, igual que el del comprobante (PS5-6).
- **Mapeo a Nubefact:**
  - tipo de documento del cliente: DNI → `1`, RUC → `6`, boleta simple → `-` («VARIOS»);
  - unidad: `NIU`; IGV: `tipo_de_igv` 1 (gravado);
  - `valor_unitario` = precio ÷ 1.18;
  - fecha en formato `DD-MM-AAAA`.

## 5. Pantallas

- **Nuevo ticket (Vendedor):** al escribir un DNI de 8 dígitos o un RUC de 11 y pulsar «Buscar», se consulta el registro y después el proveedor. El formulario de registro manual solo aparece si la consulta falla.
- **Cobrar (Cajero):** «Venta completada», más el estado del envío: «Aceptado por SUNAT» o «Pendiente de envío: se reintentará».
- **Ventas → detalle (Encargado):** botón **Anular venta** con motivo. Si la venta ya está anulada, se muestra «Anulada».
- **Comprobantes (Encargado):** comprobantes y notas con su estado SUNAT, «Reenviar» y «PDF».
