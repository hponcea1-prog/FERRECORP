# Modelo de datos — FERRECORP (versión 0.3, borrador)

> **Estado:** en desarrollo. Ya existen en MySQL las tablas de los **Sprints 1 y 2**:
> - V1: `sede`, `empleado` y `configuracion`.
> - V2: `producto`, `stock_sede`, `proveedor`, `ingreso_mercaderia` y `movimiento_stock`.
> - V3: `cliente`, `ticket_correlativo` (nueva, C23), `ticket_pedido` y `ticket_detalle`.
> - V4: `caja`, `sesion_caja`, `caja_pausa`, `venta`, `venta_detalle`, `serie_comprobante` y `comprobante`, más 4 claves del emisor en `configuracion` (C24).
> - V5: `nota_credito`, `cliente.direccion`, estado SUNAT y anulación en `comprobante` (C25).
> - V6: `devolucion`, `devolucion_detalle` y `gasto` (C26).
> - V7: `padron_dni`, `padron_ruc` y el origen `SIMULADO` en `cliente` (C27, padrón local de consulta).
> - V8: clave `yape_qr_ruta` en `configuracion` (C28, QR de Yape).
>
> Están en `src/main/resources/db/migration/` y Flyway las aplica al arrancar. Las demás tablas siguen como propuesta.
> Se basa en `docs/informe-inso.md`, en las decisiones D1–D6 de `CLAUDE.md` y en los cambios C07–C19 de `docs/cambios-realizados.md`.
> **v0.3:** se agregan la nota de crédito (C17), el ajuste de inventario (C18) y el pago con tarjeta (C19). Son 22 tablas.
> Se irá puliendo sprint a sprint.

**Cambios frente a la v0.1:**
- Varias sedes, con su propio stock.
- Cajas físicas, sesiones de caja y pausas.
- Monto mínimo de S/ 100 para abrir la caja.
- Boleta simple o con DNI.
- Precio = costo + margen % + IGV, y precio mayorista.
- Fecha de vencimiento por ingreso.
- Stock inicial en 0.
- Plazo de devolución visible para el Encargado.
- Módulo de finanzas.

---

## 1. Vista general

Hay 22 tablas, agrupadas en 7 módulos:

| Módulo | Tablas | Origen |
|---|---|---|
| **Organización** | `sede`, `empleado` | RF01–RF03, RF35–RF37, C09 |
| **Inventario** | `producto`, `stock_sede`, `proveedor`, `ingreso_mercaderia`, `movimiento_stock` | RF04–RF09, D4, D5, C11–C13 |
| **Clientes** | `cliente` | RF10–RF11, RF14–RF15, CU27–CU28 |
| **Pedido** | `ticket_pedido`, `ticket_detalle` | RF12–RF18, RF21, C07 |
| **Caja y venta** | `caja`, `sesion_caja`, `caja_pausa`, `venta`, `venta_detalle`, `serie_comprobante`, `comprobante` | RF19–RF29, C08–C10 |
| **Postventa** | `devolucion`, `devolucion_detalle`, `nota_credito` | RF33–RF34, RF38, D3, C14, C17 |
| **Finanzas y configuración** | `gasto`, `configuracion` | RF32, D4, C15 |

### Flujo de una venta

```
Encargado ─► registra producto (stock 0) ─► ingreso_mercaderia (cantidad, costo, vencimiento) ─► stock_sede +
Vendedor  ─► ticket_pedido (PENDIENTE, en su sede)   — el stock no se toca todavía
Cajero    ─► sesion_caja ABIERTA (mín. S/ 100 en la 1.ª apertura del día)
              └─► venta (EFECTIVO / YAPE / TARJETA) ─► stock_sede −  ─► comprobante (serie de la sede)
              ticket → PAGADO   ·   pantalla del cajero: «Venta completada»
Encargado ─► ve «Venta completada» + tiempo restante del plazo de 48 h ─► devolución / anulación ─► nota_credito
```

---

## 2. Diagrama entidad-relación

```mermaid
erDiagram
    sede ||--o{ empleado : trabaja
    sede ||--o{ caja : tiene
    sede ||--o{ stock_sede : guarda
    sede ||--o{ ticket_pedido : ""
    sede ||--o{ serie_comprobante : ""
    sede ||--o{ ingreso_mercaderia : recibe

    producto ||--o{ stock_sede : "stock en cada sede"
    producto ||--o{ ticket_detalle : ""
    producto ||--o{ venta_detalle : ""
    producto ||--o{ ingreso_mercaderia : ""
    producto ||--o{ movimiento_stock : ""
    proveedor ||--o{ ingreso_mercaderia : abastece

    empleado ||--o{ ticket_pedido : "genera (vendedor)"
    empleado ||--o{ sesion_caja : "atiende (cajero)"
    caja ||--o{ sesion_caja : ""
    sesion_caja ||--o{ caja_pausa : ""
    sesion_caja ||--o{ venta : "cobra"

    cliente |o--o{ ticket_pedido : ""
    ticket_pedido ||--|{ ticket_detalle : contiene
    ticket_pedido ||--o| venta : "se cobra una vez"

    venta ||--|{ venta_detalle : contiene
    venta ||--|| comprobante : emite
    serie_comprobante ||--o{ comprobante : numera
    venta ||--o{ devolucion : tiene
    devolucion ||--|{ devolucion_detalle : contiene
    comprobante ||--o{ nota_credito : "se corrige con"
    devolucion |o--o| nota_credito : genera
    venta_detalle ||--o{ devolucion_detalle : ""

    empleado ||--o{ gasto : registra
```

---

## 3. Tablas

Convenciones:
- Clave primaria `id BIGINT AUTO_INCREMENT`.
- Montos en `DECIMAL(10,2)`; costos y porcentajes en `DECIMAL(12,4)`.
- Fechas en `DATETIME`.
- **Nada se borra físicamente** (RNF16).

### 3.1 Organización

**`sede`** — *nuevo (C09)*
| Campo | Nota |
|---|---|
| id, nombre, direccion | |
| codigo_establecimiento | código anexo SUNAT de la sede (lo usa el comprobante) |
| activo | |

**`empleado`** — RF35–RF37, RNF03
| Campo | Nota |
|---|---|
| id, nombres | |
| usuario | **UNIQUE** (CU17 4.1) |
| password_hash | bcrypt (RNF03) |
| rol | ENUM('ENCARGADO','VENDEDOR','CAJERO') |
| sede_id | sede donde trabaja. *Propuesta:* NULL para un Encargado que ve todas las sedes |
| activo, fecha_creacion, fecha_baja | baja lógica (RF37) |

La sesión usa JWT y no necesita tabla (RF03, RNF04).

### 3.2 Inventario

**`producto`** (catálogo común a todas las sedes) — RF04–RF08, D5, C11
| Campo | Nota |
|---|---|
| id | |
| codigo | **UNIQUE**, `P0001`… automático y no editable (D5) |
| nombre | aviso si es igual o parecido a otro (RF07) |
| descripcion | opcional (C11) |
| margen_utilidad | % de utilidad, por ejemplo 30.00 (C11) |
| precio_venta | PVP **con IGV**, confirmado por el Encargado (C11, P5) |
| precio_mayorista | PVP mayorista con IGV (C11) |
| cantidad_min_mayorista | desde cuántas unidades se cobra el precio mayorista (C11) |
| stock_minimo | umbral de alerta por producto (RF08, P1) |
| activo, fecha_creacion | baja lógica (RF06) |

Precio sugerido: `PVP = costo_promedio × (1 + margen_utilidad/100) × 1.18`. El sistema lo calcula y **el Encargado lo confirma** (RN02: solo él fija los precios).

**`stock_sede`** — *nuevo (C09)*
| Campo | Nota |
|---|---|
| producto_id + sede_id | **UNIQUE** |
| stock | INT, **CHECK ≥ 0** (RNF06); **empieza en 0** (C12) |
| costo_promedio | promedio ponderado de esa sede (D4) |

**`proveedor`** — RF09, P2 ✔
`id`, `nombre`, `ruc` (opcional), `telefono` (opcional), `activo`.

**`ingreso_mercaderia`** — RF09, CU26, D4, C13
| Campo | Nota |
|---|---|
| id, producto_id, proveedor_id, sede_id | |
| cantidad | > 0 (CU26 4.1) |
| costo_unitario | lo que se pagó al proveedor (D4) |
| fecha_vencimiento | **opcional**, por ingreso: cada lote puede vencer en otra fecha (C13) |
| fecha_ingreso, empleado_id, fecha_registro | lo registra el **Encargado** (RNF05) |

**`movimiento_stock`** (kardex) — P4 ✔, C18
`producto_id`, `sede_id`, `tipo` (INGRESO, VENTA, ANULACION_VENTA, DEVOLUCION, AJUSTE), `cantidad` (+/−), `stock_resultante`, `costo_unitario`, `motivo`, `referencia_id`, `empleado_id`, `fecha`.

**El stock no se edita a mano** (C18): el formulario del producto no tiene un campo de stock. El stock solo cambia por:
- ingresos de mercadería;
- ventas, anulaciones y devoluciones;
- **ajustes de inventario** (`tipo = AJUSTE`), hechos solo por el Encargado.

Cada ajuste exige un motivo: `CONTEO_FISICO`, `MERMA`, `ROTURA`, `ROBO` u `OTRO`. Un ajuste positivo usa el costo promedio vigente.

### 3.3 Clientes

**`cliente`** — RF10–RF11, CU27–CU28, RNF18
`id`, `tipo_documento` ENUM('DNI','RUC'), `numero_documento` (8 / 11 dígitos), **UNIQUE(tipo, número)**, `nombre_razon_social`, `origen_datos` ENUM('RENIEC','SUNAT','MANUAL'), `registrado_por`, `fecha_registro`.

### 3.4 Pedido

**`ticket_pedido`** — RF13, RF16–RF18, RF21, C07
| Campo | Nota |
|---|---|
| id, sede_id | |
| numero | `T-20261125-0001` (P7 ✔). **UNIQUE(sede_id, numero)** |
| vendedor_id | |
| tipo_comprobante | ENUM('BOLETA','FACTURA') |
| identificacion | ENUM('SIN_DOCUMENTO','DNI','RUC') (C07) |
| cliente_id | se llena si `identificacion` es DNI o RUC |
| subtotal, igv, total | precios con IGV incluido (P5) |
| estado | ENUM('PENDIENTE','PAGADO','ANULADO') |
| fecha_creacion, motivo_anulacion, anulado_por, fecha_anulacion | |

Reglas de identificación (C07):
| Comprobante | Total | Identificación |
|---|---|---|
| Boleta | **hasta S/ 700.00** | lo que prefiera el cliente: **boleta simple** (sin documento, sale como «CLIENTES VARIOS») o **boleta con DNI** |
| Boleta | **más de S/ 700.00** | **DNI obligatorio** |
| Factura | cualquiera | **RUC obligatorio** (RF18) |

**`ticket_detalle`**: `ticket_id`, `producto_id`, `cantidad`, `precio_unitario`, `es_mayorista` (BOOLEAN), `subtotal`.
Si `cantidad ≥ cantidad_min_mayorista`, se cobra `precio_mayorista` (C11).

### 3.5 Caja y venta

**`caja`** (punto de cobro físico) — *nuevo (C09)*
`id`, `sede_id`, `nombre` («Caja 1», «Caja 2»), `activo`. Se planifican al menos 2 cajas por sede.

**`sesion_caja`** (un turno de un cajero en una caja) — RF19, RF29, CU21–CU22, C08–C10
| Campo | Nota |
|---|---|
| id, caja_id, cajero_id | |
| monto_inicial | **mínimo S/ 100.00 en la primera apertura del día de esa caja** (C08) |
| fecha_apertura, fecha_cierre | |
| total_efectivo, total_yape, total_tarjeta | resumen por método de pago |
| efectivo_esperado, efectivo_contado, diferencia | arqueo, solo en el cierre final (CU22) |
| estado | ENUM('ABIERTA','PAUSADA','CERRADA') (C10) |

Reglas:
- **Una caja tiene a un solo cajero a la vez**: no puede haber dos sesiones ABIERTAS o PAUSADAS en la misma caja.
- **Un cajero atiende una sola caja a la vez.**
- Con la sesión PAUSADA no se registran cobros.
- D2 se aplica **por sede**: los tickets pendientes del día se anulan al cerrar la última sesión abierta de esa sede.

**`caja_pausa`** — *nuevo (C10)*
`id`, `sesion_caja_id`, `inicio`, `fin`, `motivo`. Es una pausa sin arqueo: el dinero se queda en la caja.

**`venta`** — RF22–RF27, RF33, RNF14–RNF16, C14
| Campo | Nota |
|---|---|
| id | |
| ticket_id | **UNIQUE**: un ticket se cobra una sola vez |
| sesion_caja_id, cajero_id, cliente_id | |
| metodo_pago | ENUM('EFECTIVO','YAPE','TARJETA') (C19) |
| monto_recibido, vuelto | solo en efectivo (CU08) |
| tipo_tarjeta | ENUM('DEBITO','CREDITO'): solo con tarjeta (C19) |
| numero_operacion | código del voucher del POS (tarjeta) o de la operación (Yape) |
| subtotal, igv, total | |
| estado | ENUM('COMPLETADA','ANULADA') |
| fecha_venta | |
| fecha_limite_devolucion | = fecha de emisión + 48 h (D3, C14) |
| motivo_anulacion, anulado_por, fecha_anulacion | solo el Encargado (RNF15) |

**`venta_detalle`**: `venta_id`, `producto_id`, `cantidad`, `precio_unitario`, `costo_unitario` (costo promedio de la sede al cobrar, D4), `subtotal`, `cantidad_devuelta`.

**`serie_comprobante`** — RF26, C09
`sede_id`, `tipo_comprobante`, `serie` (sede 1: `B001`/`F001`; sede 2: `B002`/`F002`…), `ultimo_numero`. La fila se bloquea al emitir, para que dos cajas no saquen el mismo número.

**`comprobante`** — RF25, RF26, RF28, CU10, RNF17, C14
| Campo | Nota |
|---|---|
| id, venta_id | **UNIQUE** |
| tipo, serie, numero | **UNIQUE(serie, numero)** |
| fecha_emision | |
| cliente_tipo_doc, cliente_num_doc, cliente_nombre | copia al emitir; «CLIENTES VARIOS» en la boleta simple |
| subtotal, igv, total | |
| estado | ENUM('EMITIDO','ANULADO') |
| estado_sunat | ENUM('PENDIENTE_ENVIO','ACEPTADO','RECHAZADO') |
| json_enviado, cdr_respuesta, intentos_envio, fecha_ultimo_envio | |

El comprobante impreso muestra el **código de cada producto** (C14) y la fecha límite de devolución.

### 3.6 Postventa

**`devolucion`** — RF34, RF38, CU25, D3
`id`, `venta_id`, `motivo`, `monto_devuelto`, `empleado_id`, `fecha`, `nota_credito_id`. Solo se puede si `now() ≤ venta.fecha_limite_devolucion`.

**`nota_credito`** — *nuevo (C17)*
| Campo | Nota |
|---|---|
| id | |
| comprobante_id | el comprobante que modifica |
| motivo_sunat | ANULACION_OPERACION (anular venta, RF33) o DEVOLUCION_ITEMS (devolución, RF34) |
| serie, numero | serie propia de la sede (por ejemplo, `BC01` / `FC01`); **UNIQUE(serie, numero)** |
| subtotal, igv, total | |
| fecha_emision, empleado_id | |
| estado_sunat, json_enviado, cdr_respuesta, intentos_envio | igual que en el comprobante |

Al anular una venta o registrar una devolución, el sistema emite automáticamente la nota de crédito. `serie_comprobante` también numera las series de notas de crédito.

**`devolucion_detalle`**: `devolucion_id`, `venta_detalle_id`, `cantidad` (≤ vendida − ya devuelta), `monto`.

**Seguimiento del plazo de devolución (C14)** — se calcula, no necesita tabla:
| Pantalla | Qué ve |
|---|---|
| Cajero | «Venta completada» |
| Encargado | «Venta completada» y, al costado, una tabla con: comprobante, productos (código), **tiempo restante** de las 48 h y estado del plazo: `EN PLAZO` · `DEVUELTA PARCIAL` · `DEVUELTA` · `PLAZO VENCIDO` |

### 3.7 Finanzas y configuración

**`gasto`** — módulo de **Finanzas** del Encargado (D4, C15)
`id`, `sede_id`, `fecha`, `categoria` ENUM('SUELDOS','SERVICIOS_BASICOS','ALQUILER','OTROS'), `monto`, `descripcion`, `empleado_id` (quien lo registra), `empleado_pagado_id` (solo en sueldos), `fecha_registro`.

**`configuracion`** (clave/valor)
| Clave | Valor |
|---|---|
| `igv_tasa` | 0.18 |
| `monto_max_boleta_sin_dni` | 700.00 |
| `monto_min_apertura_caja` | 100.00 |
| `devolucion_horas_max` | 48 |
| `stock_minimo_por_defecto` | |
| `yape_qr_ruta` | *se deja para después (C16)* |

---

## 4. Ganancia del periodo (RF32, D4) — módulo de Finanzas

Como los precios incluyen IGV (P5), la ganancia se calcula **sin IGV**:

```
ingresos  = Σ venta.subtotal (ventas COMPLETADAS) − devoluciones sin IGV
costo     = Σ venta_detalle.cantidad × costo_unitario   (sin contar lo devuelto)
gastos    = Σ gasto.monto   (sueldos, servicios, alquiler, otros)
ganancia  = ingresos − costo − gastos
```
Las ventas que siguen dentro del plazo de 48 h aparecen marcadas como «en plazo de devolución».

---

## 5. Preguntas abiertas

| # | Tema | Estado |
|---|---|---|
| P1 | Umbral de stock bajo | ✔ Por producto (`stock_minimo`) |
| P2 | Proveedor | ✔ Tabla |
| P3 | Anular o devolver un comprobante que SUNAT ya aceptó | ✔ Nota de Crédito, más un reporte mensual para el contador (C17) |
| P4 | Edición directa del stock (RF05) | ✔ Solo por ajuste de inventario con motivo (C18) |
| P5 | ¿El precio incluye IGV? | ✔ Sí |
| P6 | Categorías de gasto | ✔ Sueldos, servicios básicos, alquiler y otros |
| P7 | Formato del ticket | ✔ `T-20261125-0001` |
| P8 | Pago con tarjeta | ✔ `TARJETA` con POS externo y confirmación manual (C19) |

No quedan preguntas abiertas en esta versión.

---

## 6. Orden por sprints (Scrum)

| Sprint | Objetivo | Tablas |
|---|---|---|
| 1 ✅ | Sedes, login, roles y empleados (programado, ver `docs/sprint-1.md`) | `sede`, `empleado`, `configuracion` |
| 2 ✅ | Inventario (programado, migración V2; ver `docs/sprint-2.md`) | `producto`, `stock_sede`, `proveedor`, `ingreso_mercaderia`, `movimiento_stock` |
| 3 ✅ | Clientes y ticket de pedido (programado, migración V3; ver `docs/sprint-3.md`) | `cliente`, `ticket_correlativo`, `ticket_pedido`, `ticket_detalle` |
| 4 ✅ | Caja, cobro y comprobante, sin SUNAT real (programado, migración V4; ver `docs/sprint-4.md`) | `caja`, `sesion_caja`, `caja_pausa`, `venta`, `venta_detalle`, `serie_comprobante`, `comprobante` |
| 5 ✅ | RENIEC, SUNAT y notas de crédito (programado, migración V5; ver `docs/sprint-5.md`) | `nota_credito` y campos de `cliente` y `comprobante` |
| 6 ✅ | Postventa, finanzas y reporte mensual (programado, migración V6; ver `docs/sprint-6.md`) | `devolucion`, `devolucion_detalle`, `gasto` |
| Después | QR de Yape (C16) | `configuracion` |
| 7 ✅ | Dashboard del dueño: resumen con comparación, ingresos por grupo, tendencia, horas punta, productos más y menos vendidos, margen negativo y alertas (programado, C30; ver `docs/sprint-7.md`) | Ninguna nueva: solo consultas |
| 8 | Inventario y compras, clientes, control de caja y punto de equilibrio (por planificar) | Ninguna prevista |
| 9 (opcional) | Metas de venta y categorías de producto (por planificar) | Tablas nuevas, por aprobar |
