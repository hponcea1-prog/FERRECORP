# Sprint 7 — Dashboard del dueño

> **Estado:** propuestas PS7-1 a PS7-10 **aprobadas** el 2026-11-29 y registradas en la bitácora como **C30**.
> **Programado:** backend, pantalla y **129 pruebas automáticas en verde** (19 nuevas).
> **Sprint 7 terminado:** probado en el navegador el 2026-11-29 con un Encargado de Trujillo_Esperanza.

**Prueba en el navegador (2026-11-29), Encargado de Trujillo_Esperanza:**

| Caso | Resultado |
|---|---|
| Al entrar | Se abre «Dashboard», la primera opción del menú (PS7-2); las 6 consultas responden 200 y la consola no muestra errores del dashboard ✔ |
| Alcance (PS7-1) | Sin filtro de sede ni pestaña «Sede»; todo limitado a Trujillo_Esperanza ✔ |
| Tarjetas | Ventas S/ 1,358.27 · ingresos S/ 1,151.07 · 7 ventas · ticket S/ 194.04 · margen −213.13 (−18.5 %) · devoluciones y anulaciones S/ 13.48 (1.0 %, 1 anulada). Dicen «nuevo» porque octubre no tiene ventas (PS7-4) ✔ |
| Tendencia | Por día, con el pico del 26/11 y el margen negativo por debajo de 0 ✔ |
| Alertas | Stock bajo (1), precios bajo el costo (3), faltante de caja (S/ 0.09). Al hacer clic en una alerta se abre «Productos» ✔ |
| Margen negativo | Cemento y Clavos vendidos bajo el costo, más los precios actuales bajo el costo ✔ |
| Sin ventas (30 días) | Cinta Maskin, nunca vendida ✔ |

**Correcciones durante la prueba:**
- Los montos negativos se escribían «S/ -213.13»; ahora salen «-S/ 213.13».
- Las dos últimas fechas del gráfico se montaban una sobre otra; ahora la última reemplaza a la anterior si quedan muy juntas.
- Las tablas del dashboard son más compactas, para desplazarse menos hacia los lados en pantallas angostas.

**No probado en el navegador:** la vista del Encargado general (filtro de sede y pestaña «Sede») y la descarga en CSV. El alcance por sede está cubierto por `DashboardServiceTest`.
> **Base de datos:** **sin tablas nuevas ni cambios.** Todo se calcula con lo que ya guardan los sprints 2 a 6.

**Prueba de las consultas contra la base real (2026-11-29).** Las 15 consultas del dashboard se ejecutaron en MySQL con noviembre de 2026:

| Caso | Resultado |
|---|---|
| Resumen frente a Finanzas (consulta independiente) | 7 ventas · S/ 1,151.48 sin IGV · S/ 0.41 devueltos · costo S/ 1,364.20 · gastos S/ 0.00: **iguales** ✔ (PS7-3) |
| Ingresos por método de pago | Efectivo 976.20 + Yape 174.26 + Tarjeta 0.61 = **1,151.07** = 1,151.48 − 0.41 ✔ |
| Por caja y por vendedor | Caja_Esperanza · Trujillo_Esperanza; un solo vendedor, con las 7 ventas ✔ |
| Venta anulada F001-00000001 | No aparece en ningún total ✔ |
| Vendidos bajo el costo | Cemento (1,102.58 sin IGV frente a 1,275.00 de costo) y Clavos (32.39 frente a 75.60) ✔ |
| Precios actuales bajo el costo | Los mayoristas del cemento, los clavos y la cinta aislante (PS4-12) ✔ |
| Sin ventas en 30 días | Cinta Maskin (nunca vendida, stock 2) ✔ |
| Alertas | 1 producto con stock bajo, 1 cierre de caja con faltante (S/ 0.09), Trujillo_ElPorvenir sin ventas hoy, 0 comprobantes con problemas ✔ |

**Corrección durante la prueba:** el sistema no arrancaba porque `DashboardService` tiene dos constructores y ninguno indicaba cuál usar. Es el mismo error que tuvo `ProteccionLogin` en C29. Se corrigió y se agregó `ConstructoresSpringTest`, que revisa todas las clases de Spring. Se comprobó que la prueba falla si falta la marca.

## 0. Qué se programó

| Capa | Archivos |
|---|---|
| repository | `DashboardRepository` (consultas agrupadas con `NamedParameterJdbcTemplate`; agrupaciones en una lista cerrada, sin SQL armado con texto del usuario) |
| service | `DashboardService` (periodos, comparación, variaciones, tendencia, productos, margen negativo y alertas) |
| controller | `DashboardController` (`/api/dashboard/**`, solo Encargado en `SecurityConfig`) |
| dto | `DashboardDtos` |
| Pantallas | `panel.html` (vista «Dashboard»), `js/dashboard.js`, `js/graficos.js` (líneas y barras en SVG), estilos en `css/estilos.css`, `js/panel.js` (menú y `Panel.ir` para las alertas) |
| Pruebas | `DashboardServiceTest` (17), `RutasPorRolTest` (+1), `ConstructoresSpringTest` (1) |

## 1. Objetivo del sprint

Dar al **dueño** (Encargado general) una portada para **tomar decisiones**:
- cuánto vende y cuánto gana;
- quién, dónde y cómo vende;
- qué productos convienen y cuáles no;
- qué necesita atención hoy.

Hoy esa información está repartida en «Ventas», «Finanzas» e «Inventario». El dashboard la junta, la compara con el periodo anterior y la muestra en gráficos.

**Base en el informe:**
- **RF30:** historial de ventas con filtros.
- **RF32:** total de ventas y ganancia de un periodo.
- **D4:** fórmula de la ganancia.

El Sprint 6 ya cubre esos tres. El dashboard **amplía** RF32 con comparaciones, rankings y alertas.

**No entra en este sprint:**
- **Sprint 8:** inventario y compras (valor del inventario, cobertura, rotación, alzas de costo y mermas), clientes (top clientes y clientes inactivos), control de caja por empleado y punto de equilibrio.
- **Sprint 9 (opcional):** metas de venta y categorías de producto. Necesitan tablas nuevas.

## 2. Backlog

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU7.1 | Como **dueño**, quiero ver el resumen del periodo en tarjetas. | RF32, D4 | **Periodo:** hoy, semana, mes actual o rango de fechas. **Filtro de sede:** todas o una. **Tarjetas:** ventas con IGV, ingresos sin IGV, n.º de ventas, ticket promedio, margen bruto (S/ y %), gastos, ganancia neta, y devoluciones y anulaciones (S/ y % de las ventas). Cada tarjeta muestra su **variación frente al periodo anterior**, con ▲ o ▼ (PS7-4). Los números cuadran con Finanzas (PS7-3). |
| HU7.2 | Como **dueño**, quiero ver los ingresos **por sede, vendedor, cajero, caja, método de pago y tipo de comprobante**. | RF30 | Una tabla y una barra horizontal por grupo. **Cada fila:** ventas, ingresos sin IGV, n.º de ventas, ticket promedio y % del total. Se ordena por ingresos. |
| HU7.3 | Como **dueño**, quiero ver la **tendencia** de ventas. | RF32 | Gráfico de líneas por día, semana o mes, según la longitud del periodo (PS7-6). Muestra los ingresos y la ganancia bruta. Pasando el mouse sobre un punto se ve su valor. |
| HU7.4 | Como **dueño**, quiero ver las **horas punta**. | — | Cuadro de 7 días × horas de atención, con un color más intenso donde hay más ventas. Se puede ver por n.º de ventas o por monto. |
| HU7.5 | Como **dueño**, quiero el **top 10 de productos más vendidos**. | RF30 | **Orden:** por unidades, por ingresos o por **ganancia**. **Columnas:** código, nombre, unidades netas (sin lo devuelto), ingresos sin IGV, costo, ganancia, margen % y % de los ingresos. |
| HU7.6 | Como **dueño**, quiero el **top 10 de menos vendidos** y los **productos sin ventas**. | — | **Menos vendidos:** productos activos, incluidos los de 0 ventas en el periodo. **Sin ventas en N días** (30 por defecto): stock actual y **capital inmovilizado** = stock × costo promedio de la sede. |
| HU7.7 | Como **dueño**, quiero ver los productos con **margen negativo**. | PS4-12 | **Dos casos:** los que se **vendieron** por debajo del costo en el periodo y los que hoy tienen **precio** (normal o mayorista, sin IGV) por debajo del costo promedio de alguna sede. **Columnas:** producto, precio sin IGV, costo y pérdida por unidad. |
| HU7.8 | Como **dueño**, quiero **alertas** en la portada. | — | Stock en o por debajo del mínimo, precios por debajo del costo, faltantes de caja del periodo, comprobantes RECHAZADOS o pendientes con 3 o más intentos, y sedes sin ventas hoy. Cada alerta indica cuántos casos hay y lleva a la pantalla donde se resuelve. |
| HU7.9 | Como **dueño**, quiero **descargar** las tablas del dashboard. | — | Botón **CSV** en cada tabla, con el mismo formato que el reporte mensual (PS6-9). |
| HU7.10 | Como **sistema**, quiero que el dashboard sea rápido. | RNF de rendimiento | Las cifras se calculan **en la base de datos**, con consultas agrupadas. El dashboard no carga venta por venta en Java. **Meta:** menos de 2 s con un año de ventas de prueba. |

## 3. Propuestas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| PS7-1 | **Quién lo ve:** el **Encargado general** ve todas las sedes y puede filtrar por una. El **Encargado de sede** ve el mismo dashboard, pero **solo de su sede**. Vendedor y Cajero no lo ven. | Sigue P-S1b: cada Encargado administra lo suyo, y solo el general ve todo. |
| PS7-2 | **«Dashboard» es la primera opción del menú y la pantalla de inicio del Encargado.** | Es lo primero que el dueño quiere ver al entrar. |
| PS7-3 | **Mismas fórmulas que Finanzas (PS6-8):** ingresos y costo sin IGV; solo cuentan las ventas completadas; las **devoluciones restan en el periodo de su venta**; la ganancia neta resta los gastos no anulados. | Si el dashboard y Finanzas dieran números distintos para el mismo periodo, ninguno sería confiable. |
| PS7-4 | **Periodo anterior** = el mismo número de días justo antes. Para «mes actual», se compara con **los mismos días del mes anterior** (del 1 al 29 de noviembre contra del 1 al 29 de octubre). Si el anterior es 0, se muestra «nuevo» en lugar de un %. | Comparar el mes a medias contra un mes completo siempre daría una caída falsa. |
| PS7-5 | **Periodo por defecto:** el **mes actual**. | Es el que se usa para el resumen con el contador (C17). |
| PS7-6 | **Agrupación automática de la tendencia:** hasta 31 días → por día; hasta 6 meses → por semana; más → por mes. | El gráfico queda legible sin elegir nada. |
| PS7-7 | **Sede de una venta** = la sede del ticket. **Vendedor** = el del ticket. **Cajero y caja** = los de la sesión de caja. | Así cada venta se atribuye a quien realmente la hizo. |
| PS7-8 | **Gráficos sin librerías externas:** se dibujan con **SVG propio** (barras, líneas y cuadro de calor). | La política de seguridad (C29) no permite cargar scripts de internet. Un SVG propio no necesita descargas ni mantenimiento. |
| PS7-9 | **Umbral de «sin ventas»:** 30 días por defecto, y se puede cambiar en la misma pantalla (7, 15, 30, 60 o 90). | 30 días es un plazo razonable para una ferretería, pero depende del producto. |
| PS7-10 | **Alerta de comprobantes:** RECHAZADO, o PENDIENTE_ENVIO con 3 o más intentos. | Un pendiente con 1 intento es normal (PS5); con 3 indica un problema real. |

## 4. SQL

**No hay migración en este sprint.** Las consultas leen:

| Dato | Tablas |
|---|---|
| Ventas, ingresos, costo, método de pago | `venta`, `venta_detalle` (costo guardado al cobrar, D4) |
| Sede y vendedor | `ticket_pedido` |
| Cajero y caja | `venta.cajero_id`, `sesion_caja` |
| Devoluciones | `devolucion`, `devolucion_detalle`, `venta_detalle.cantidad_devuelta` |
| Gastos | `gasto` |
| Stock, mínimo y costo promedio | `stock_sede`, `producto` |
| Faltantes de caja | `sesion_caja.diferencia` |
| Comprobantes con problemas | `comprobante.estado_sunat`, `intentos_envio` |

Los índices existentes (`ix_venta_fecha`, `ix_dev_fecha`, `ix_gasto_sede_fecha`) cubren los filtros por fecha. Si la meta de HU7.10 no se cumple, te propondré un índice antes de crearlo.

## 5. Qué se programaría

| Capa | Archivos |
|---|---|
| repository | `DashboardRepository` (consultas agrupadas con `JdbcTemplate`) |
| service | `DashboardService` (periodo anterior, variaciones, agrupación de la tendencia, alertas, alcance por sede según PS7-1) |
| controller | `DashboardController` |
| Pantallas | `panel.html` (vista «Dashboard»), `js/dashboard.js`, `js/graficos.js` (barras, líneas y calor en SVG), estilos en `css/estilos.css` |
| Pruebas | `DashboardServiceTest` (cálculos y periodos), `RutasPorRolTest` (+1: Vendedor y Cajero bloqueados; Encargado de sede limitado a la suya) |

**API (solo Encargado):**

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/dashboard/resumen?desde=&hasta=&sedeId=` | HU7.1 |
| GET | `/api/dashboard/ingresos?agrupar=sede\|vendedor\|cajero\|caja\|metodo\|comprobante&desde=&hasta=&sedeId=` | HU7.2 |
| GET | `/api/dashboard/tendencia?desde=&hasta=&sedeId=` | HU7.3 |
| GET | `/api/dashboard/horas?desde=&hasta=&sedeId=` | HU7.4 |
| GET | `/api/dashboard/productos/top?orden=unidades\|ingresos\|ganancia&desde=&hasta=&sedeId=` | HU7.5 |
| GET | `/api/dashboard/productos/menos?desde=&hasta=&sedeId=` y `/productos/sin-ventas?dias=&sedeId=` | HU7.6 |
| GET | `/api/dashboard/productos/margen-negativo?desde=&hasta=&sedeId=` | HU7.7 |
| GET | `/api/dashboard/alertas?sedeId=` | HU7.8 |

## 6. Pantallas

**Dashboard (Encargado):**
- **Barra superior:** periodo (Hoy, Semana, Mes, Rango), sede (solo para el Encargado general) y el botón **Actualizar**.
- **Fila 1:** las 8 tarjetas de HU7.1.
- **Fila 2:** el gráfico de tendencia y las **alertas**.
- **Fila 3:** pestañas de ingresos (Sede, Vendedor, Cajero, Caja, Método de pago, Comprobante), con su tabla y sus barras.
- **Fila 4:** pestañas de productos (Más vendidos, Menos vendidos, Sin ventas, Margen negativo).
- **Fila 5:** horas punta.

Cada tabla tiene su botón **CSV**. En pantallas angostas, las filas se apilan.

## 7. Prueba prevista

Con los datos actuales de la base:
- El resumen de noviembre debe dar **exactamente** lo mismo que **Finanzas → Resumen** para el mismo periodo y sede: ingresos, costo, gastos y ganancia.
- El cemento y los clavos deben salir en **Margen negativo**.
- La venta con tarjeta F001-00000001, anulada en el Sprint 5, **no debe contar** en ningún total ni grupo.

Datos reales de una ferretería se verían mejor; la base de prueba tiene pocas ventas.
