# Sprint 3 — Clientes y ticket de pedido

> **Estado:** SQL y propuestas PS3-1 a PS3-9 **aprobados** el 2026-11-26 y registrados en la bitácora como **C23**.
> **Programado:** migración V3 aplicada en MySQL, backend y pantallas listos, **47 pruebas automáticas en verde** (14 nuevas).
> **Sprint 3 terminado:** probado en el navegador el 2026-11-26 con un Vendedor de Trujillo_Esperanza.

**Prueba en el navegador (2026-11-26).** Datos de prueba: el cliente `DNI 00000001 PRUEBA Cliente Sprint 3`, la empresa `RUC 20000000001 PRUEBA Empresa Sprint 3 SAC` y los tickets T-20261126-0003, 0004 y 0005, que quedaron **pendientes**. Se podrán anular en el Sprint 4 (CU23) o se anularán solos al cerrar la última caja (D2).

| Caso | Resultado |
|---|---|
| Buscar productos (Vendedor) | Precio y stock de la sede, **sin costo**. Martillo y Cinta Maskin marcados «Sin stock» ✔ |
| Cemento ×9 / ×10 | S/ 60.21 normal → **S/ 50.00 MAYORISTA** desde 10 ✔ |
| Clavos 60 + 40 | Una sola línea de 100 al precio mayorista S/ 0.05 ✔ (PS3-4) |
| IGV de S/ 541.89 | Subtotal 459.23 + IGV 82.66 = 541.89 ✔ (PS3-5) |
| Cinta ×13 (stock 12) / Martillo | «Stock insuficiente… (disponible: 12)» / «Sin stock» ✔ |
| En la pantalla, cantidad 1001 | Alerta y la cantidad vuelve a la anterior ✔ |
| Boleta de S/ 728 sin DNI | «Confirmar» desactivado y el servidor también lo rechaza ✔ |
| Factura sin RUC / con DNI · Boleta con RUC | Rechazadas con su mensaje ✔ |
| Registrar cliente desde el ticket | El DNI buscado se pasa al formulario y el cliente queda elegido ✔ |
| Registrar el mismo DNI otra vez | `yaExistia = true`, no se duplica ✔ (CU27 4.1) |
| Confirmar | T-20261126-0003, 0004 y 0005 correlativos, después de los 0001 y 0002 que creaste tú ✔ |
| Ticket impreso | Formato de 80 mm con «PENDIENTE DE PAGO» ✔ |
| Stock después de confirmar | Sin cambios (Cinta sigue en 12) ✔ |
| Mis tickets de hoy | Los 5 tickets con su hora, cliente, total y estado ✔ |

**Observación:** el ticket T-20261126-0001 (boleta de S/ 1,031.50) usa un cliente registrado a mano como «cliente varios» con un DNI real. Las reglas se cumplieron, pero el nombre anula el sentido de C07. **Resuelto con PS3-10:** ya no se aceptan nombres genéricos (prueba `ClienteServiceTest.rechazaNombresGenericos`; ahora son 48 pruebas). El cliente «cliente varios» que ya existía no se modificó.

**No probado en el navegador:** la pantalla «Clientes» del Encargado. Su acceso lo cubre `RutasPorRolTest`.

## 0. Qué se programó

| Capa | Archivos |
|---|---|
| Migración | `db/migration/V3__sprint3_clientes_tickets.sql` |
| model | `Cliente`, `TicketPedido`, `TicketDetalle` |
| repository | `ClienteRepository`, `TicketPedidoRepository` (con el contador atómico) |
| service | `ClienteService`, `TicketService` (cotizar, confirmar, reglas de C07, mayorista, IGV) |
| controller | `ClienteController`, `TicketController` |
| Pantallas | `panel.html` (Nuevo ticket, Mis tickets de hoy, Clientes, ticket impreso), `js/ventas.js` |
| Pruebas | `TicketServiceTest` (10), `ClienteServiceTest` (3), `RutasPorRolTest` (+1) |

**API:**

| Método | Ruta | Rol |
|---|---|---|
| GET / POST | `/api/clientes?texto=` | Encargado, Vendedor |
| GET | `/api/tickets/productos?texto=` | Vendedor (sin costo) |
| POST | `/api/tickets/cotizar` | Vendedor (no guarda) |
| POST | `/api/tickets` | Vendedor |
| GET | `/api/tickets/hoy`, `/api/tickets/{id}` | Vendedor |

## 1. Objetivo del sprint

Que el **Vendedor** arme un ticket de pedido: busca productos, se aplica solo el precio mayorista, elige boleta o factura e identifica al cliente según las reglas de C07. Al confirmar, el sistema genera un número único `T-AAAAMMDD-NNNN` y el ticket queda **Pendiente de pago** para cobrarse en caja (Sprint 4).
El **Encargado** puede listar y buscar clientes.

**No entra en este sprint:**
- la consulta a RENIEC y a SUNAT (Sprint 5);
- el cobro, la caja y la anulación de tickets por el Cajero (Sprint 4).

## 2. Backlog del sprint (historias de usuario)

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU3.1 | Como **Vendedor**, quiero buscar productos por nombre o código. | RF12, CU03 | Muestra nombre, código, precio y stock **de su sede**. Sin coincidencias → «Producto no encontrado». Stock 0 → «Sin stock» y no se puede agregar. Producto sin precio → no se puede agregar (PS2-1). **No muestra el costo.** |
| HU3.2 | Como **Vendedor**, quiero agregar productos y cantidades al ticket y ver el total. | CU02 2–3, 2.1, C11 | Si la cantidad supera el stock → «Stock insuficiente». Si la cantidad llega al mínimo mayorista, se aplica el precio mayorista solo. Al cambiar cantidades o quitar productos se recalcula el total. Se muestran el subtotal, el IGV (18 %) y el total. |
| HU3.3 | Como **Vendedor**, quiero elegir **Boleta** o **Factura**. | RF16 | |
| HU3.4 | Como **Vendedor**, quiero identificar al cliente por DNI, RUC o nombre. | RF14, RF15, CU04 | Busca en el registro de clientes. Si no está, permite registrarlo (HU3.5). Boleta de hasta S/ 700.00 → puede seguir **sin documento** («CLIENTES VARIOS»). |
| HU3.5 | Como **Vendedor**, quiero registrar un cliente nuevo durante el ticket. | RF10, CU27 | DNI de 8 dígitos o RUC de 11, más el nombre o la razón social. Si ya existe, muestra sus datos y lo asocia sin duplicarlo (CU27 4.1). |
| HU3.6 | Como **sistema**, quiero validar la identificación antes de confirmar. | RF17, RF18, C07 | Boleta de **más de S/ 700.00** sin DNI → bloquea y exige el DNI. Factura sin RUC → no deja continuar. |
| HU3.7 | Como **Vendedor**, quiero confirmar el ticket y entregarlo al cliente. | RF13, CU02 8 | Genera `T-AAAAMMDD-NNNN`, único por sede y día, en estado **Pendiente de pago**. Muestra el ticket listo para imprimir. **El stock no cambia** hasta el cobro. |
| HU3.8 | Como **Vendedor**, quiero ver mis tickets del día para reimprimirlos. | — (propuesta PS3-8) | Lista número, hora, cliente, total y estado. |
| HU3.9 | Como **Encargado**, quiero listar y buscar clientes. | RF11, CU28 | Tipo (persona: DNI / empresa: RUC), documento y nombre. Sin clientes → «No hay clientes registrados». Sin resultados → «No se encontraron clientes». |

**Definición de terminado:** igual que en los sprints anteriores. Pruebas obligatorias:
- regla de S/ 700 y de RUC en factura;
- precio mayorista automático;
- desglose del IGV;
- numeración correlativa sin repetidos;
- stock insuficiente;
- acceso por rol.

## 3. Propuestas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| PS3-1 | **Tabla nueva `ticket_correlativo`** (sede, fecha, último número). Cada ticket toma su número con una sola instrucción atómica de MySQL (`INSERT … ON DUPLICATE KEY UPDATE`). | Varios vendedores de la misma sede pueden confirmar a la vez. Calcular «el mayor + 1» podría repetir números. **Es una tabla que no estaba en el modelo v0.3.** |
| PS3-2 | **Quién hace qué:** solo el **Vendedor** genera tickets (RNF05). El Vendedor y el Encargado registran clientes. El Encargado lista clientes (CU28) y el Vendedor los busca dentro del ticket. | RNF05 da los tickets solo al Vendedor y los clientes al Encargado. |
| PS3-3 | **El stock se valida pero no se reserva:** se revisa al agregar y otra vez al confirmar, siempre con el stock de la sede del Vendedor. Dos tickets pendientes pueden pedir el mismo último producto; **el que se cobre primero se lo lleva** y el otro recibe «Stock insuficiente» en caja (Sprint 4, RNF06). | CU02 dice que «el stock no se modifica hasta que se cobra». |
| PS3-4 | Si se agrega **el mismo producto dos veces**, se suman las cantidades en una sola línea, y el precio mayorista se decide con la cantidad total. | Evita líneas duplicadas y que se pierda el precio mayorista. |
| PS3-5 | **Desglose del IGV** (los precios ya incluyen IGV, P5): `total = suma de las líneas`; `subtotal = total ÷ 1.18`, redondeado a 2 decimales; `IGV = total − subtotal`. | El total siempre cuadra al céntimo con lo que paga el cliente. |
| PS3-6 | Hasta el Sprint 5, los clientes se registran **a mano** (`origen_datos = MANUAL`). La búsqueda es solo en el registro local. | RENIEC y SUNAT llegan en el Sprint 5. |
| PS3-7 | **Ticket impreso:** número grande, fecha y hora, sede, vendedor, productos, total, comprobante pedido, cliente y la leyenda «Pendiente de pago — presente este ticket en caja». Se imprime desde el navegador. | CU02 8: «lo muestra para entregarlo al cliente». |
| PS3-8 | El Vendedor ve **sus tickets del día** y puede reimprimirlos. **No puede anularlos** después de confirmarlos: anular es tarea del Cajero (CU23, Sprint 4). | Si el cliente pierde el papel, se reimprime. |
| PS3-10 *(aprobada e implementada el 2026-11-26)* | **No aceptar nombres genéricos** como «cliente varios», «clientes varios», «varios» o «público general» al registrar un cliente con DNI o RUC. El problema de fondo se resuelve en el Sprint 5, cuando RENIEC y SUNAT completen el nombre real. | Visto en la prueba: una boleta de S/ 1,031.50 quedó a nombre de «cliente varios». |
| PS3-9 | **Boleta solo con DNI o sin documento; factura solo con RUC.** Un cliente con RUC no puede ir en una boleta. | Separa los dos tipos de comprobante, como piden RF17 y RF18. |

## 4. SQL propuesto (migración `V3__sprint3_clientes_tickets.sql`)

```sql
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
```

**Notas**
- El ticket se guarda **completo y de una vez**, al confirmar. Mientras el Vendedor lo arma, vive solo en la pantalla. Así, cancelar antes de confirmar no deja rastro (CU02 7.4).
- Al confirmar, el servidor **recalcula todo**: precios, mayorista, totales, stock y reglas de identificación. No confía en lo que manda la pantalla.
- `ticket_pedido.subtotal` es el valor **sin** IGV. `ticket_detalle.subtotal` es el importe de la línea **con** IGV. Así lo nombra el modelo v0.3.

## 5. Pantallas

- **Vendedor → Nuevo ticket:** a la izquierda, el buscador de productos; a la derecha, el ticket en armado.
  - Al pie: Boleta/Factura, la identificación del cliente, subtotal, IGV, total y el botón **Confirmar ticket**.
  - Al confirmar: el ticket listo para imprimir.
- **Vendedor → Mis tickets de hoy:** lista con la opción de reimprimir.
- **Encargado → Clientes:** buscador y listado. También permite registrar un cliente.
