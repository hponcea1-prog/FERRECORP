# Sprint 6 — Devoluciones, Finanzas y reporte mensual

> **Estado:** SQL y propuestas PS6-1 a PS6-10 **aprobados** el 2026-11-26 y registrados en la bitácora como **C26**. Migración V6 aplicada; backend y pantallas listos; **92 pruebas automáticas en verde** (9 nuevas). **Sprint 6 terminado:** probado en el navegador el 2026-11-26 con un Encargado de Trujillo_Esperanza.

**Prueba en el navegador (2026-11-26).** Datos de prueba autorizados: una devolución de 4 clavos de B001-00000003 y un gasto «PRUEBA Sprint 6», que quedó anulado.

| Caso | Resultado |
|---|---|
| Diálogo de devolución | Producto con lo vendido (10) y lo ya devuelto (0); monto en vivo **S/ 0.48** por 4 u ✔ |
| Sin cantidad / 11 de 10 / sin motivo | «Indique la cantidad…», «La cantidad a devolver supera lo vendido», «Ingrese el motivo…» ✔ (CU25 3.1, 3.2) |
| Devolución registrada | Venta **DEVUELTA PARCIAL · quedan 46 h**; «Anular venta» oculto (PS6-4) y «Registrar devolución» disponible ✔ |
| Base de datos | Devolución S/ 0.48 = 0.41 + 0.07 IGV; `cantidad_devuelta` 4; kardex `DEVOLUCION` +4 → 244 a S/ 0.10 ✔ |
| Nota de crédito | **BC01-00000001**, `DEVOLUCION_ITEMS`; JSON tipo **7** con solo 4 u y total 0.48 ✔ |
| Margen bruto (Ventas) | S/ −214.73 → −214.74 (−0.41 de ingreso, −0.40 de costo) ✔ |
| Gasto | Sueldos sin empleado y fecha futura rechazados; «Otros» S/ 25.50 registrado ✔ |
| Ganancia | −214.74 → **−240.24** con el gasto → −214.74 al anularlo ✔ |
| Anular gasto | Diálogo propio con motivo obligatorio; queda «Anulado» y deja de sumar ✔ |
| Resumen | 3 ventas (la anulada no cuenta), costo S/ 1,105.60, aviso «3 ventas siguen dentro del plazo» ✔ |
| Reporte mensual | 4 comprobantes + 2 notas en negativo; total **S/ 1,051.22** = 1,051.70 − 0.48 ✔ |
| CSV | BOM UTF-8 (`ef bb bf`), «;», coma decimal, `ferrecorp-reporte-2026-11.csv` ✔ |

**Corrección durante la prueba:** anular un gasto usaba el cuadro nativo del navegador (`window.prompt`). Se reemplazó por un diálogo propio, como el resto del sistema.

**Observación de negocio:** el margen bruto de noviembre es **negativo (S/ −214.74)** porque el cemento (mayorista S/ 50 con costo S/ 51) y los clavos (S/ 0.05 con costo S/ 0.10) se vendieron por debajo del costo. El aviso PS4-12 ya alerta de esto al editar precios.

## 1. Objetivo del sprint

1. **Devoluciones (CU25, RF34, RF38, D3):** el Encargado registra la devolución de uno o varios productos de una venta dentro de las 48 h. El sistema devuelve el stock y emite la **nota de crédito por devolución**.
2. **Finanzas (RF32, D4, C15):** el Encargado registra los gastos (sueldos, servicios básicos, alquiler y otros) y ve la **ganancia del periodo**: `ingresos − costo de lo vendido − gastos`, todo sin IGV.
3. **Reporte mensual (C17):** ventas y notas de crédito del mes, descargable para el contador.

Con este sprint se completa el plan de 6 sprints. Solo queda el QR de Yape (C16), que dejamos para después.

## 2. Backlog

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU6.1 | Como **Encargado**, quiero registrar una devolución desde el detalle de la venta. | RF34, CU25 | Muestra los productos con lo vendido y lo ya devuelto. Se eligen cantidades y se escribe el motivo. Cantidad mayor que la disponible → alerta (CU25 3.1). Sin motivo → no continúa (3.2). |
| HU6.2 | Como **sistema**, quiero bloquear devoluciones fuera de plazo. | RF38, D3, CU25 2.1 | Pasadas las 48 h → «Plazo de devolución expirado (máx. 48 horas)». Una venta anulada no admite devoluciones (CU25, pre condición). |
| HU6.3 | Como **sistema**, quiero devolver el stock y emitir la nota de crédito. | RF34, C17 | Stock al costo de venta (kardex `DEVOLUCION`). `cantidad_devuelta` acumulada. Nota de crédito tipo 7 («devolución por ítem») por los ítems y el monto devuelto, enviada igual que en el Sprint 5. |
| HU6.4 | Como **Encargado**, quiero ver el estado del plazo con las devoluciones. | C14 | Estados: `EN PLAZO`, `DEVUELTA PARCIAL`, `DEVUELTA`, `PLAZO VENCIDO`. |
| HU6.5 | Como **Encargado**, quiero registrar gastos de la sede. | C15, D4 | Fecha, sede, categoría (Sueldos, Servicios básicos, Alquiler, Otros), monto, descripción y, en sueldos, a qué empleado. Listado con filtros. Un gasto mal registrado se **anula** con motivo; no se borra. |
| HU6.6 | Como **Encargado**, quiero ver la ganancia de un periodo. | RF32, CU15 4, D4, modelo §4 | Ingresos sin IGV − devoluciones sin IGV − costo de lo vendido (sin lo devuelto) − gastos = ganancia. Por fechas y sede. Avisa cuántas ventas siguen dentro del plazo de devolución. |
| HU6.7 | Como **Encargado**, quiero el reporte mensual para el contador. | C17 | Mes y sede → boletas, facturas y notas de crédito con fecha, tipo, número, cliente, operación gravada, IGV, total, estado y estado SUNAT, más los totales. Botón **Descargar CSV**, que se abre en Excel. |

## 3. Propuestas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| PS6-1 | **Monto devuelto** = cantidad × **precio que se cobró** en esa venta (con IGV). La nota de crédito, tipo 7, lleva solo los ítems devueltos. | Se devuelve lo que el cliente pagó, aunque el precio haya cambiado después. |
| PS6-2 | **Plazo:** hasta `fecha_limite_devolucion` (venta + 48 h, PS4-8), medido con la hora del servidor al confirmar. | D3. Si se abre el formulario a tiempo pero se confirma tarde, se bloquea. |
| PS6-3 | El **stock vuelve al costo con que se vendió** y recalcula el promedio. | Igual que en la anulación (PS5-8, D4). |
| PS6-4 | **Una venta con devoluciones ya no se puede anular**; lo que queda se devuelve con otra devolución. Y una venta anulada no admite devoluciones. | Evita dos notas de crédito por los mismos productos. |
| PS6-5 | Varias devoluciones parciales sobre la misma venta, mientras dure el plazo. Cuando todo está devuelto, la venta se marca **DEVUELTA** (C14). La venta sigue «Completada» en su estado; no se anula. | CU25 dice «uno o varios productos», sin límite de veces. |
| PS6-6 | **El dinero de la devolución no sale de la caja del día**, igual que en la anulación. Se resta en Finanzas como «Devoluciones». | El arqueo del cajero no se descuadra por una decisión del Encargado. |
| PS6-7 | **Gastos:** el monto se registra **tal como se pagó**, sin separar IGV. La fecha no puede ser futura. La descripción es obligatoria. En **sueldos** es obligatorio el empleado pagado. El Encargado de sede registra solo en su sede. Los gastos **no se borran**: se anulan con motivo. | El contador separa el crédito fiscal si corresponde. Anular en vez de borrar sigue el criterio de RNF16. |
| PS6-8 | **Ganancia (modelo §4):** `ingresos = Σ subtotal de las ventas completadas − Σ subtotal de las devoluciones`; `costo = Σ cantidad neta × costo de la línea`; `gastos = Σ gastos no anulados`. Las ventas anuladas no cuentan ni en ingresos ni en costo. | D4: la ganancia va sin IGV, con el costo guardado al cobrar. |
| PS6-9 | **Reporte mensual en CSV:** separado por `;`, en UTF-8 con BOM, para que Excel en español lo abra con tildes y columnas bien. Una fila por comprobante o nota; las notas restan. | Es el formato más simple para el contador. |
| PS6-10 | **Ventas (CU15 4):** el listado muestra el **margen bruto** de las ventas filtradas (ingresos − costo, sin IGV). La **ganancia neta**, con gastos, se ve en Finanzas. | Con filtros por producto o cliente no tiene sentido restar el alquiler. |

## 4. SQL propuesto (migración `V6__sprint6_devolucion_finanzas.sql`)

```sql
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
```

**Notas**
- **Devolución en una sola transacción:**
  - se bloquea la venta y se verifica el plazo y las cantidades;
  - se devuelve el stock y se actualiza `cantidad_devuelta`;
  - se registran la devolución y la nota de crédito (serie `BC01` / `FC01`).

  El envío a SUNAT va después (PS5-6).
- El **estado del plazo** (C14) se calcula sin columnas nuevas: si `Σ cantidad_devuelta = Σ cantidad`, es DEVUELTA; si es mayor que 0, DEVUELTA PARCIAL; si no, EN PLAZO o PLAZO VENCIDO.
- No se agregan columnas a las tablas existentes.

## 5. Pantallas

- **Ventas → detalle (Encargado):** botón **Registrar devolución**, con una tabla de productos (vendido, ya devuelto, a devolver), el monto que se calcula al escribir y el motivo. El plazo se muestra con los 4 estados de C14.
- **Finanzas (Encargado), nuevo en el menú:**
  - **Resumen:** desde, hasta y sede → ingresos, devoluciones, costo de lo vendido, gastos por categoría y **ganancia**, más el aviso «N ventas siguen en plazo de devolución».
  - **Gastos:** registrar, listar y anular.
  - **Reporte mensual:** mes, sede, tabla y **Descargar CSV**.
