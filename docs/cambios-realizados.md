# Bitácora de cambios — FERRECORP

Registro de todo lo que se implementa distinto al informe base (`docs/informe-inso.md`).
Cada entrada indica qué decía el informe y cómo quedó en el código.

**Estado:** `Decidido` = aprobado, todavía sin código · `Implementado` = ya está en el código.

---

### C01 · Entrega de productos (RF20, CU20)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el listado completo de RF decía que el Cajero entrega los productos *antes* de registrar el cobro. La tabla del Cajero y CU20 decían *después*.
- **Ahora:** los productos se entregan **después** de registrar el pago y emitir el comprobante.

### C02 · Anulación de tickets al cerrar caja (RF29, CU22)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el listado completo de RF anulaba los tickets pendientes del día en cualquier cierre de caja. CU22 los anulaba solo en el último cierre.
- **Ahora:** se anulan **solo al cerrar la última caja abierta del día**. Si quedan otras cajas abiertas, los tickets siguen pendientes.

### C03 · Plazo de devolución (RF38, CU25)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** RF38 (máximo 48 horas) estaba en la tabla del Encargado y en CU25, pero no en el listado completo de RF.
- **Ahora:** RF38 **se aplica**. Pasadas 48 horas desde la emisión del comprobante, el sistema bloquea la devolución.

### C04 · Cálculo de ganancias, costo y gastos (RF32, RF04, RF09)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** RF32 pedía calcular las ganancias, pero el producto solo tenía nombre, precio y stock (RF04), sin costo. Tampoco existían los gastos operativos.
- **Ahora:**
  - `ganancia = ingresos por ventas − costo de los productos vendidos − gastos operativos` del periodo.
  - El ingreso de mercadería (RF09/CU26) registra el **costo unitario** pagado al proveedor.
  - **Módulo de gastos nuevo**, solo para el Encargado: fecha, categoría, monto, descripción y usuario.
  - El costo de lo vendido se calcula con **costo promedio ponderado**. Se recalcula en cada ingreso de mercadería y cada línea de venta guarda el costo vigente al cobrar.
  - ~~Al registrar un producto (RF04) se pide también el costo unitario del stock inicial.~~ Reemplazado por C12: el stock inicial es 0.

### C05 · Código de producto (RF04, RF12, CU03)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** RF12/CU03 buscaban productos por código, pero RF04 no definía ningún código.
- **Ahora:** el sistema asigna un **código correlativo automático** (`P0001`, `P0002`, …) al registrar el producto, y el código no se edita.

### C06 · Nombre del proyecto
- **Fecha:** 2026-11-25 · **Estado:** Implementado
- **Antes:** el proyecto se creó como "FERROCORP"; el informe dice "FERRECORP".
- **Ahora:** se usa **FERRECORP** en el paquete Java `com.ferrecorp`, la clase `FerrecorpApplication`, el artefacto Maven `ferrecorp`, la base de datos `ferrecorp` y la carpeta del proyecto `FERRECORP`.

### C07 · Boleta simple o con DNI (RF17, CU04)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el DNI era obligatorio en las boletas de **S/ 700 o más**; por debajo, el cliente podía no identificarse.
- **Ahora:** en boletas de **hasta S/ 700.00**, el cliente elige entre **boleta simple** (sin documento, sale como «CLIENTES VARIOS») y **boleta con DNI**. En boletas de **más de S/ 700.00**, el DNI es obligatorio. Con S/ 700.00 exactos se puede emitir boleta simple.

### C08 · Monto mínimo de apertura de caja (RF19, CU21)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** solo había que indicar un monto inicial mayor o igual a 0.
- **Ahora:** la **primera apertura del día** de cada caja exige un mínimo de **S/ 100.00**, para tener vuelto. El valor se puede cambiar en `configuracion`.

### C09 · Varias sedes y una caja por cajero (RNF08)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** no había sedes ni cajas físicas; la "caja" era solo la apertura y el cierre de un cajero.
- **Ahora:**
  - Sistema web para **varias sedes**, con al menos **2 cajas por sede** a mediano plazo.
  - Cada sede tiene **su propio stock y su propio costo promedio**. El catálogo y los precios son comunes.
  - Tablas nuevas: `sede`, `stock_sede`, `caja` (punto de cobro físico) y `sesion_caja`.
  - Un cajero atiende una sola caja a la vez, y una caja tiene un solo cajero a la vez.
  - Cada sede tiene su propia serie de comprobantes (`B001`/`F001`, `B002`/`F002`…).
  - D2 se aplica por sede.
  - *Sprint 1:* ya está programada la tabla `sede` y cada empleado pertenece a una sede (ver C20). `stock_sede`, `caja` y `sesion_caja` llegan en los sprints 2 y 4.

### C10 · Pausa de caja
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** la caja solo podía estar abierta o cerrada.
- **Ahora:** el cajero puede **pausar** su caja durante el día si surge algún inconveniente. Se registra el motivo, no hay arqueo, el dinero se queda en la caja y no se aceptan cobros hasta reanudarla. El arqueo se hace solo en el cierre final.

### C11 · Datos del producto y cálculo del precio (RF04, RN02)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el producto tenía nombre, precio y stock inicial.
- **Ahora:**
  - Código automático (D5), nombre, **descripción** (opcional), **% de utilidad**, **precio de venta** y **precio mayorista** con **cantidad mínima para mayorista**, y stock mínimo.
  - `PVP = costo × (1 + % utilidad) × 1.18` (con IGV incluido). El sistema lo sugiere y el Encargado lo confirma.
  - Si la cantidad del ticket alcanza el mínimo mayorista, se cobra el precio mayorista automáticamente.
  - El ingreso de mercadería lo sigue registrando el **Encargado** (RNF05).

### C12 · Stock inicial en cero (RF04)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el producto se registraba con un stock inicial.
- **Ahora:** todo producto empieza con **stock 0**. El stock solo entra mediante un ingreso de mercadería, que registra cantidad, costo y proveedor. Esto reemplaza la parte de C04 que pedía el costo del stock inicial.

### C13 · Fecha de vencimiento (RF09)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** no se registraba ninguna fecha de vencimiento.
- **Ahora:** cada ingreso de mercadería tiene una **fecha de vencimiento opcional**. Va por ingreso porque cada lote puede vencer en una fecha distinta.

### C14 · Seguimiento del plazo de devolución (RF31, RF38)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el plazo de 48 h solo se validaba al intentar una devolución.
- **Ahora:**
  - El comprobante impreso muestra el **código de cada producto** y la fecha límite de devolución.
  - El cajero ve «Venta completada».
  - El Encargado ve «Venta completada» y, al costado, una tabla con el **tiempo restante** de las 48 h y el estado del plazo: en plazo, devuelta parcial, devuelta o plazo vencido.

### C15 · Módulo de Finanzas (RF32, D4)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** el módulo de gastos era genérico.
- **Ahora:** hay un **módulo de Finanzas** para el Encargado, con gastos en las categorías **Sueldos**, **Servicios básicos**, **Alquiler** y **Otros**, registrados por sede. La ganancia se calcula sin IGV.

### C16 · QR de Yape pospuesto (RF24, CU09)
- **Fecha:** 2026-11-25 · **Estado:** Implementado el 2026-11-26 como QR estático con confirmación manual (ver C28)
- **Antes:** el sistema mostraba el QR de Yape con el monto.
- **Ahora:** **se deja para después**. Por ahora Yape se registra como método de pago y el cajero confirma manualmente que recibió el pago.

### C17 · Nota de Crédito para anulaciones y devoluciones (RF33, RF34)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** anular una venta solo "marcaba el comprobante como anulado"; el informe no mencionaba ningún documento ante SUNAT.
- **Ahora:**
  - Al anular una venta o registrar una devolución, el sistema emite una **Nota de Crédito electrónica**, con su propia serie por sede (`BC01`/`FC01`…), y la envía a SUNAT. Tabla nueva: `nota_credito`.
  - Se suma un **reporte mensual** de ventas y notas de crédito para que el contador presente la declaración mensual.

### C18 · Stock solo por movimientos, con ajuste de inventario (RF05)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** RF05 permitía editar el stock de un producto directamente.
- **Ahora:**
  - El stock **no se edita** en el formulario del producto. Solo cambia por ingresos, ventas, anulaciones, devoluciones y **ajustes de inventario**.
  - Los ajustes los hace solo el Encargado y exigen un motivo: conteo físico, merma, rotura, robo u otro.
  - Todo movimiento queda en el kardex (`movimiento_stock`).

### C19 · Pago con tarjeta (RF22)
- **Fecha:** 2026-11-25 · **Estado:** Decidido
- **Antes:** solo se aceptaban efectivo y Yape.
- **Ahora:**
  - Se agrega **TARJETA** (débito o crédito). El cobro se hace en un **POS externo** y el cajero registra el **número de operación** del voucher.
  - El cierre de caja muestra también el total cobrado con tarjeta.
  - La conexión directa con el POS queda para más adelante.

### C20 · Primer Encargado y Encargado de todas las sedes (RF35, CU17)
- **Fecha:** 2026-11-25 · **Estado:** Implementado (Sprint 1)
- **Antes:** CU17 exige que un Encargado con sesión iniciada registre a los empleados, pero el informe no explica cómo entra el primero. Tampoco había sedes.
- **Ahora:**
  - Al arrancar, si no hay ningún empleado, el sistema crea el **primer Encargado** con las variables de entorno `FERRECORP_ADMIN_USER` y `FERRECORP_ADMIN_PASSWORD`. La contraseña nunca está en el código.
  - Un Encargado **sin sede** administra **todas las sedes**. Vendedores y Cajeros siempre tienen sede, y la base de datos lo exige con `chk_empleado_sede`.
  - La sesión usa un token JWT que vence a los 5 minutos y se renueva con cada acción (RNF04). Se lee de `configuracion.sesion_inactividad_minutos`.
  - Una baja surte efecto de inmediato: el token de un empleado dado de baja deja de funcionar en la siguiente petición.

### C21 · Reglas de usuario, contraseña y alcance del Encargado (RF35, CU17, CU18, CU19)
- **Fecha:** 2026-11-25 · **Estado:** Implementado (Sprint 1)
- **Antes:** CU17 solo decía "el sistema valida los datos ingresados", sin reglas concretas. El informe no distinguía Encargados por sede.
- **Ahora:**
  - **Contraseña:** mínimo 8 caracteres y máximo 72, que es el límite de bcrypt.
  - **Usuario:** entre 3 y 50 caracteres; solo letras, números, punto, guion y guion bajo.
  - **Alcance:** un Encargado **con sede** solo ve, registra y da de baja a los empleados de su sede. **Solo el Encargado general** (sin sede) registra sedes y empleados de cualquier sede.

### C22 · Reglas del inventario (RF04, RF07, RF08, CU11, CU26)
- **Fecha:** 2026-11-25 · **Estado:** Implementado (Sprint 2)
- **Antes:** RF04/CU11 pedían nombre, precio y stock inicial al registrar el producto. RF07 no definía «similar». RF08 decía «por debajo del umbral». CU26 no ponía límites a la fecha.
- **Ahora:**
  - **Precio opcional al registrar (PS2-1):** el producto nace sin stock ni costo (C12). El precio se fija en el primer ingreso, con el PVP sugerido, o editando el producto. Un producto sin precio no se podrá vender.
  - **PVP sugerido (PS2-2):** usa el costo promedio de la sede donde entra la mercadería. El precio es único para todas las sedes.
  - **Nombre similar (PS2-3):** sin mayúsculas, tildes ni espacios dobles, cuenta como similar si es igual, si uno contiene al otro o si se diferencian en 2 letras o menos. Es solo una advertencia: el Encargado puede confirmar.
  - **Mayorista (PS2-4):** el precio mayorista y la cantidad mínima van juntos. El precio mayorista es menor que el de venta, y la cantidad mínima es de 2 o más.
  - **Alcance (PS2-5):** el Encargado de una sede trabaja solo con su sede. El catálogo y los proveedores son comunes.
  - **Stock bajo (PS2-6):** cuando el stock de la sede es **menor o igual** al stock mínimo.
  - **Fecha de ingreso (PS2-7):** no puede ser futura.
  - **Stock por sede (PS2-8):** la fila de stock de una sede se crea con su primer movimiento; antes se muestra 0.

### C23 · Reglas del ticket de pedido y de clientes (RF13–RF18, CU02–CU04, CU27)
- **Fecha:** 2026-11-26 · **Estado:** Implementado (Sprint 3)
- **Antes:** el informe no decía cómo numerar sin choques, si se reserva stock, cómo se desglosa el IGV ni quién registra clientes. La tabla `ticket_correlativo` no estaba en el modelo v0.3.
- **Ahora:**
  - **Numeración (PS3-1):** tabla nueva `ticket_correlativo` (sede, fecha, último). El número `T-AAAAMMDD-NNNN` se toma con una instrucción atómica, así que no se repite aunque varios vendedores confirmen a la vez.
  - **Roles (PS3-2):** solo el Vendedor genera tickets. El Vendedor y el Encargado registran clientes. El Encargado los lista; el Vendedor los busca dentro del ticket.
  - **Stock (PS3-3):** se valida al agregar y al confirmar, **sin reservarlo**. Lo descuenta el cobro (Sprint 4).
  - **Mismo producto dos veces (PS3-4):** se suma en una sola línea, y el precio mayorista se decide con la cantidad total.
  - **IGV (PS3-5):** `subtotal = total ÷ 1.18`, redondeado a 2 decimales; `IGV = total − subtotal`.
  - **Clientes manuales (PS3-6):** hasta el Sprint 5, sin RENIEC ni SUNAT.
  - **Ticket impreso (PS3-7):** formato de ticketera de 80 mm, con la leyenda «Pendiente de pago».
  - **Mis tickets (PS3-8):** el Vendedor reimprime sus tickets del día, pero no los anula.
  - **Comprobante (PS3-9):** la boleta va sin documento o con DNI; la factura, solo con RUC.
  - **Nombres genéricos (PS3-10 — aprobada tras la prueba del 2026-11-26):** al registrar un cliente con DNI o RUC no se aceptan «cliente varios», «clientes varios», «varios» ni «público general». Se comparan sin mayúsculas, tildes ni espacios dobles. Motivo: en la prueba, una boleta de S/ 1,031.50 quedó a nombre de «cliente varios», y eso anula el sentido de C07. El cliente que ya existía con ese nombre no se modifica.

### C24 · Reglas de caja, cobro y comprobante (RF19–RF29, CU07, CU08, CU10, CU20–CU23)
- **Fecha:** 2026-11-26 · **Estado:** Implementado (Sprint 4)
- **Antes:** el informe no decía cómo numerar las series por sede, qué cuenta como «primera apertura del día», si una caja en pausa cuenta como abierta para D2, qué precio se cobra si cambió, ni qué datos del emisor van en el comprobante. RF22 y CU22 solo mencionaban efectivo y Yape.
- **Ahora:**
  - **Series (PS4-1):** `B` y `F` + id de la sede con 3 dígitos (`B001`, `F001`); nota de crédito `BC`/`FC` + 2 dígitos. Número de 8 dígitos (`B001-00000001`). Las sedes nuevas reciben sus series solas.
  - **Un cajero por caja y una caja por cajero (PS4-2):** lo exige MySQL con dos columnas calculadas `UNIQUE`.
  - **Primera apertura del día (PS4-3):** es la primera sesión de esa caja hoy (hora de Lima). Exige el mínimo de `monto_min_apertura_caja` (C08); las reaperturas aceptan desde S/ 0.
  - **D2 por sede (PS4-4):** una caja pausada cuenta como abierta. Al cerrar la última, se anulan los tickets pendientes de la sede de hoy y anteriores, con el motivo «Anulado automáticamente al cerrar la última caja del día».
  - **Precio cobrado (PS4-5):** el del ticket, aunque el precio haya cambiado después.
  - **Número de operación (PS4-6):** obligatorio en Yape y en tarjeta.
  - **SUNAT (PS4-7):** el JSON y el envío pasan al Sprint 5. Todo comprobante nace «Pendiente de envío».
  - **Plazo de devolución (PS4-8):** fecha de la venta + `devolucion_horas_max`.
  - **Arqueo (PS4-9):** efectivo esperado = monto inicial + ventas en efectivo. Diferencia negativa = faltante, positiva = sobrante.
  - **Emisor (PS4-10):** RUC, razón social, nombre comercial y dirección fiscal en `configuracion`. **Pendiente: el usuario todavía no dio los valores**, así que el impreso dice «(por configurar)».
  - **Ventas (PS4-11):** el Encargado general ve todas las sedes y el de sede, solo la suya.
  - **Atajo del Cajero:** para los tickets de hoy basta escribir el correlativo («7» → `T-AAAAMMDD-0007`).
  - **Aviso de precio bajo el costo (PS4-12 — aprobada tras la prueba del 2026-11-26):** se compara el precio **sin IGV** (`precio ÷ 1.18`) con el costo promedio. Motivo: en la prueba, el cemento se vendió a S/ 50.00 mayorista con un costo de S/ 51.00, y los clavos a S/ 0.05 con un costo de S/ 0.10.
    - **Al editar un producto:** si el precio de venta o el mayorista queda por debajo del costo de alguna sede, el sistema **avisa** con los montos y la sede, y deja **confirmar** o cancelar. No bloquea.
    - **En el ingreso de mercadería:** la simulación y el registro muestran el aviso si el precio queda por debajo del nuevo costo promedio. El ingreso **siempre se registra**, porque la mercadería ya llegó.
    - Con costo 0 (sin ingresos todavía) no hay aviso.

### C25 · RENIEC, SUNAT y nota de crédito (CU05, CU06, CU10, CU24, RF28, RF33, RNF17)
- **Fecha:** 2026-11-26 · **Estado:** Implementado (Sprint 5)
- **Antes:** el informe hablaba de consultar «a RENIEC» y «a SUNAT» y de enviar el JSON «al facturador», sin decir con qué servicio. CU24 solo marcaba la venta como anulada, sin documento ante SUNAT y sin plazo.
- **Ahora:**
  - **DNI/RUC (PS5-1, PS5-2):** conector a **Decolecta**, con el token en `DECOLECTA_TOKEN`. Primero se busca en el registro local. Sin token o sin respuesta en 5 s → «Servicio de consulta no disponible» y registro manual. Los clientes obtenidos quedan con `origen_datos` RENIEC o SUNAT.
  - **RUC no habido (PS5-3):** se avisa, sin bloquear.
  - **Dirección fiscal (PS5-4):** columna nueva `cliente.direccion`, obligatoria para facturar.
  - **Facturador (PS5-5):** conector a **Nubefact** (manual JSON v3.1), con la ruta y el token en `NUBEFACT_RUTA` y `NUBEFACT_TOKEN`. Sin cuenta, todo queda «Pendiente de envío».
  - **Envío fuera del cobro (PS5-6):** se envía después de guardar, con un límite de 5 s. El cobro nunca se deshace por SUNAT.
  - **Reintento (PS5-7):** cada minuto revisa los pendientes que esperaron 5 minutos, hasta 10 intentos. Ante «documento ya existe» (código 23) se consulta en vez de duplicar. El Encargado puede reenviar a mano.
  - **Anular venta (PS5-8):** solo el Encargado, con motivo y **sin límite de tiempo**. El stock vuelve al costo con que se vendió (recalcula el promedio, D4). Se emite una nota de crédito tipo 1 con serie `BC01`/`FC01`.
  - **Pantalla «Comprobantes» (PS5-9)** con el estado SUNAT, «Reenviar» y el PDF.
  - **Privacidad (PS5-10):** la consulta la usan solo el Vendedor y el Encargado, y no se escriben nombres ni documentos en los registros del servidor.
  - **Código nuevo fuera de las 4 capas:** el paquete `com.ferrecorp.integracion` aísla a los proveedores externos.

### C26 · Devoluciones, Finanzas y reporte mensual (CU25, RF32, RF34, RF38, C14, C15, C17)
- **Fecha:** 2026-11-26 · **Estado:** Implementado (Sprint 6)
- **Antes:** CU25 no decía a qué precio se devuelve, si se puede devolver varias veces ni de dónde sale el dinero. RF32 no definía la ganancia; D4 y C15 la definieron, pero sin reglas para los gastos. C17 pedía un reporte mensual sin formato.
- **Ahora:**
  - **Monto (PS6-1):** se devuelve el precio que se cobró. La nota de crédito tipo 7 lleva solo los ítems devueltos.
  - **Plazo (PS6-2):** hasta `fecha_limite_devolucion`, medido al confirmar. Fuera de plazo: «Plazo de devolución expirado (máx. 48 horas)».
  - **Stock (PS6-3):** vuelve al costo de venta y recalcula el promedio. Kardex `DEVOLUCION`.
  - **Anulación (PS6-4):** una venta con devoluciones no se anula, y una venta anulada no admite devoluciones.
  - **Varias devoluciones (PS6-5)** dentro del plazo. Estados de C14: EN PLAZO, DEVUELTA PARCIAL, DEVUELTA y PLAZO VENCIDO.
  - **Dinero (PS6-6):** se entrega fuera de la caja del día y se resta en Finanzas.
  - **Gastos (PS6-7):** monto tal como se pagó, fecha no futura, descripción obligatoria, empleado obligatorio en sueldos. No se borran: se anulan con motivo.
  - **Ganancia (PS6-8):** ingresos sin IGV − devoluciones sin IGV − costo neto − gastos. Las devoluciones se atribuyen al periodo de su venta.
  - **Reporte mensual (PS6-9):** comprobantes y notas (en negativo) del mes, con descarga CSV (`;`, UTF-8 con BOM, coma decimal).
  - **Ventas (PS6-10):** el listado muestra el margen bruto sin IGV de las ventas filtradas.

### C27 · Padrón local de DNI/RUC y módulo de consulta intercambiable (CU05, CU06, RNF18)
- **Fecha:** 2026-11-26 · **Estado:** Implementado
- **Antes (C25):** la consulta usaba Decolecta, que requiere crear una cuenta y gastar cuota. El proyecto se presentará en clase, sin cuentas externas.
- **Ahora:**
  - **Módulo intercambiable:** la variable `FERRECORP_CONSULTA_PROVEEDOR` elige el proveedor **sin tocar código**: `padron` (por defecto), `decolecta` o `ninguno`. Conectar otra API (por ejemplo, una de SUNAT) es agregar una clase que implemente `ConsultaDocumentoCliente`.
  - **Migración V7:** tablas `padron_dni` y `padron_ruc`; nuevo origen de cliente **`SIMULADO`**.
  - **DNI:** solo datos de prueba, siempre `SIMULADO`. RENIEC no publica estos datos y la Ley 29733 protege los datos personales.
  - **RUC:** datos de prueba (`SIMULADO`) o el **«Padrón reducido del RUC»** oficial de SUNAT (origen `SUNAT`).
  - **Pantalla «Padrón DNI/RUC» del Encargado:**
    - muestra el proveedor en uso y cuántos DNI y RUC hay cargados;
    - permite cargar archivos CSV de hasta 50 MB (separador, cabecera y codificación se detectan solos);
    - permite vaciar el padrón.

    Cargar y vaciar es solo para el Encargado general.
  - **Datos de ejemplo ficticios** en `datos/ejemplo/`: DNI que empiezan con `99` y RUC con `20999` o `10999`.

### C28 · QR de Yape estático con confirmación manual (RF24, CU09, C16)
- **Fecha:** 2026-11-26 · **Estado:** Implementado y probado por el usuario (pantalla Cobrar con el ticket T-20261126-0007)
- **Antes:** RF24 pedía mostrar el QR del negocio con el monto exacto. C16 lo había pospuesto.
- **Ahora (opción 1, sin costo ni cuentas):**
  - **Subir el QR:** el **Encargado general** sube en «Configuración» la imagen que la app de Yape permite descargar («Mi QR»).
    - Formatos: PNG, JPG o WEBP de hasta 2 MB. Se revisa el contenido real del archivo, no solo su nombre.
    - La imagen se guarda en `datos/archivos/` (configurable con `FERRECORP_ARCHIVOS_DIR`), fuera de git. La clave `yape_qr_ruta` (migración V8) guarda el nombre del archivo.
  - **Cobrar:** al elegir Yape, el Cajero ve el QR junto al **monto exacto** en grande. El cliente escanea, escribe el monto y paga. El Cajero confirma en su celular y registra el número de operación (PS4-6).
  - **Límite:** el QR personal de Yape no lleva el monto dentro y el sistema no se entera solo del pago. Para cobro automático hace falta una pasarela (Culqi, Izipay o Niubiz), con RUC y comisiones: queda para producción.

### C29 · Seguridad básica para mostrar el sistema por internet (RNF01–RNF05)
- **Fecha:** 2026-11-26 · **Estado:** Implementado (110 pruebas en verde; cabeceras, errores y bloqueo verificados en el sistema en marcha; túnel probado desde internet con HTTPS, y el sistema no es accesible desde la red local)
- **Antes:** el sistema solo se usaba en la PC local. El informe pide autenticación y control de acceso (RNF01–RNF05), pero no habla de exponerlo a internet.
- **Ahora:**
  - **Fuerza bruta en el inicio de sesión:** 5 fallos seguidos de un mismo usuario, o 20 desde una misma IP, bloquean el inicio de sesión por 15 minutos (respuesta 429). Es configurable con `ferrecorp.login.*`. Un inicio correcto limpia los fallos de ese usuario.
  - **Usuario inexistente:** se responde lo mismo y se tarda lo mismo que con una contraseña errada, para no revelar qué usuarios existen.
  - **Cabeceras del navegador:** CSP estricta (solo recursos propios), prohibido mostrarse dentro de otra página (contra clickjacking), `nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy` sin cámara, micrófono, ubicación ni pagos, y HSTS. El servidor no anuncia su nombre.
  - **Errores sin detalles internos:** las respuestas de error nunca incluyen la traza, la excepción ni consultas SQL. Un error inesperado muestra «Ocurrió un error inesperado» y el detalle queda solo en el registro del servidor.
  - **Límites de tamaño** en el usuario (50) y la contraseña (72) del inicio de sesión.
  - **Modo público (`iniciar-publico.cmd`, perfil `publico`):**
    - el sistema corre como `.jar`, sin herramientas de desarrollo, y solo escucha en `127.0.0.1`;
    - desde internet se entra únicamente por un túnel HTTPS de Cloudflare (`cloudflared`, gratis y sin cuenta), con un enlace `https://….trycloudflare.com` que cambia cada vez;
    - la IP real del visitante se toma de la cabecera del túnel, solo en este perfil.
  - `tools/` (donde va `cloudflared.exe`) queda fuera de git.
- **Recomendado, a cargo del usuario:** contraseñas fuertes para los empleados, la variable `FERRECORP_JWT_SECRET` y un usuario de MySQL propio en lugar de `root`.
### C30 · Dashboard del dueño (amplía RF30 y RF32; Sprint 7)
- **Fecha:** 2026-11-29 · **Estado:** Implementado y probado en el navegador con un Encargado de sede. 129 pruebas en verde. El resumen cuadra con Finanzas.
- **Antes:**
  - RF30 pedía consultar el historial de ventas con filtros.
  - RF32 pedía el total de ventas y la ganancia de un periodo.
  - El Sprint 6 los cubrió con «Ventas» y «Finanzas», pero sin comparaciones, rankings ni alertas.
- **Ahora:** nueva vista **«Dashboard»**, la primera del menú y la pantalla de inicio del Encargado (PS7-2). Muestra:
  - **8 tarjetas** con su variación frente al periodo anterior: ventas con IGV, ingresos sin IGV, n.º de ventas, ticket promedio, margen bruto, gastos, ganancia neta, y devoluciones y anulaciones.
  - **Ingresos** por sede, vendedor, cajero, caja, método de pago y tipo de comprobante.
  - **Tendencia** de ingresos y margen, y **horas punta**.
  - **Productos:** los 10 más vendidos (por unidades, ingresos o ganancia), los 10 menos vendidos, los que no se venden hace N días (con el capital inmovilizado) y los de **margen negativo**: vendidos por debajo del costo y precios actuales por debajo del costo.
  - **Alertas** que llevan a la pantalla donde se resuelven: stock bajo, precios bajo el costo, faltantes de caja, comprobantes con problemas ante SUNAT y sedes sin ventas hoy.
  - **Descarga en CSV** de cada tabla.
- **Reglas (PS7-1 a PS7-10):**
  - **Quién lo ve:** el Encargado general ve todas las sedes; el Encargado de sede, solo la suya. Vendedor y Cajero no lo ven.
  - **Fórmulas:** las mismas de Finanzas (PS6-8).
  - **Comparación:** el mes en curso se compara con los mismos días del mes anterior; otros periodos, con los mismos días justo antes.
  - **Periodo y agrupación:** por defecto, el mes actual. La tendencia se agrupa sola por día, semana o mes.
  - **Gráficos:** en SVG propio, sin librerías externas, por la CSP de C29.
  - **Umbrales:** «sin ventas» se mide en 7, 15, 30, 60 o 90 días. Un comprobante es alerta si fue rechazado o sigue pendiente tras 3 intentos.
- **Base de datos:** sin cambios. Solo consultas de lectura, agrupadas en MySQL.
- **Detalle:** los montos por producto se calculan línea por línea y pueden diferir en céntimos del resumen por el redondeo del IGV.
### C31 · Una sola sesión abierta por usuario (RF01, CU01, RNF04)
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **Antes:** el mismo usuario podía iniciar sesión a la vez en varios equipos o navegadores.
- **Ahora:**
  - Mientras un usuario tenga una sesión abierta, **otro inicio de sesión con los mismos datos se rechaza** con el aviso «Este usuario ya tiene una sesión abierta en otro equipo o navegador. Ciérrela allí o espere N minuto(s) sin actividad» (HTTP 409).
  - **Cuándo se libera el usuario:**
    - al pulsar «Cerrar sesión», o cuando el sistema cierra la sesión por inactividad (el navegador avisa al servidor: `POST /api/auth/logout`);
    - si se cierra el navegador sin cerrar sesión, a los **5 minutos sin actividad** (RNF04, el mismo plazo configurable de siempre).
  - Un token de otra sesión deja de servir.
  - El aviso solo aparece con la contraseña correcta: con una errada se responde «Usuario o contraseña incorrectos», así nadie descubre qué usuarios están conectados.
  - Las sesiones se guardan en memoria: al reiniciar el sistema, todas se cierran.

### C32 · Lista de tickets por cobrar para el Cajero (CU20)
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **Antes (CU20):** el Cajero solo podía buscar el ticket escribiendo su número.
- **Ahora:**
  - La pantalla «Cobrar» muestra **todos los tickets pendientes de su sede**, del más antiguo al más reciente, con número, hora, cliente, vendedor, tipo y total. Así el Cajero no depende de que el cliente recuerde su número o de escribirlo bien.
  - El botón **«Atender»** carga el ticket como si se hubiera buscado por número.
  - La lista se actualiza sola cada 30 s y después de cada cobro o anulación.
  - Igual que la búsqueda, necesita la caja abierta.

### C33 · Eliminación del kardex (revierte HU2.10 y parte de C18)
- **Fecha:** 2026-11-29 · **Estado:** Implementado; aprobado por el usuario sabiendo que se pierden datos.
- **Antes:**
  - Cada cambio de stock (ingreso, venta, anulación, devolución y ajuste) dejaba una línea en `movimiento_stock`, con su usuario, fecha y motivo.
  - El Encargado lo consultaba con el botón «Kardex».
- **Ahora:**
  - **Migración V9:** `DROP TABLE movimiento_stock`; se borraron sus 23 registros.
  - Se quitaron el botón, el diálogo y la API (`/api/inventario/kardex`).
  - Ventas, ingresos, anulaciones y devoluciones siguen guardados en sus propias tablas.
  - **Los ajustes de inventario ya no dejan constancia** de quién, cuándo ni por qué se hicieron. El formulario de ajuste solo pide la cantidad.

### C34 · Ajustes de pantalla: QR de Yape y comprobante de 80 mm (C28, CU10)
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **QR de Yape:**
  - **Antes:** la imagen vertical (980 × 1600) se encogía en un cuadro de 200 × 200 y el QR quedaba diminuto.
  - **Ahora:** se muestra completa, en vertical (220 × 360), con el botón **«Ampliar QR para el cliente»** (o clic en la imagen) para verla a pantalla completa junto al monto.
- **Comprobante impreso:**
  - **Antes:** se imprimía oculto el resto de la página, que seguía ocupando espacio (hojas en blanco, ticket corrido).
  - **Ahora:** se imprime solo el ticket o comprobante, en papel de **80 mm** (área útil de 72 mm, sin márgenes), con letra ajustada. Vale también para el ticket de pedido del Vendedor.
### C35 · El Encargado general cambia contraseñas de empleados (RF35–RF37; informe, Seguridad)
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **Pedido:** que el «Administrador_Ferrecorp» pueda **ver** y cambiar la contraseña de los usuarios, volviendo a escribir la suya.
- **Decisión:**
  - **Ver no es posible.** El informe exige guardar las contraseñas cifradas con bcrypt, que no se puede revertir: ni el sistema puede leerlas. Guardarlas legibles contradice el informe y expone todas las claves. El usuario eligió **cambiarlas**.
- **Ahora:**
  - En **Empleados**, el **Encargado general** (no el de sede) tiene el botón **«Cambiar contraseña»** para cada empleado activo, incluida su propia cuenta.
  - Escribe la nueva contraseña (mínimo 8 caracteres, P-S1a), que puede **mostrar** mientras la escribe para dársela al empleado.
  - **Debe confirmar con su propia contraseña.** Los fallos cuentan para el bloqueo por intentos de C29 (5 fallos, 15 minutos).
  - La nueva se guarda con bcrypt. Si el empleado tenía una sesión abierta, **se cierra** (C31) y debe entrar con la nueva.
  - El registro del servidor anota qué empleado cambió y quién lo hizo (por id), nunca la contraseña.
  - No hay cambios en la base de datos.
### C36 · Menú del Encargado general sin «Clientes» ni «Ingreso de mercadería»
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **Antes:** todos los Encargados veían las mismas opciones del menú.
- **Ahora:**
  - El **Encargado general** (de todas las sedes, por ejemplo «Administrador_Ferrecorp») ya no ve **Clientes** ni **Ingreso de mercadería**: no los usa.
  - Los **Encargados de sede** las siguen teniendo y siguen registrando los ingresos de su sede (CU26).
  - Es un cambio solo de menú: los permisos del servidor no cambiaron.
### C37 · Un solo Encargado general (T3)
- **Fecha:** 2026-11-29 · **Estado:** Implementado
- **Antes (T3):** al registrar un Encargado se podía elegir «Todas las sedes», con lo que se creaba **otro Encargado general**.
- **Ahora:**
  - **Todo empleado nuevo debe tener sede**, también los Encargados.
  - El único Encargado general (sin sede) es el que crea el sistema al instalarse (`FERRECORP_ADMIN_USER`, hoy «Administrador_Ferrecorp»).
  - El formulario ya no ofrece «Todas las sedes» y el servidor rechaza un registro sin sede con «Seleccione la sede del empleado».
  - El general sigue pudiendo registrar Encargados **de sede**.
- **Dato existente:** «User_Admi_Esperanza» se creó antes como Encargado sin sede, pero está **dado de baja** y no puede iniciar sesión. No se modificó.### C38 · Límite de peticiones a la API (RNF01, RNF02; amplía C29)
- **Fecha:** 2026-11-30 · **Estado:** Implementado
- **Antes:** el informe no pide un límite de peticiones. C29 solo frenaba los intentos fallidos de inicio de sesión.
- **Origen:** un integrante propuso en su copia un filtro de 60 peticiones por minuto por IP. En las pruebas de estrés esa versión bloqueó el 88 % del uso normal de 7 sedes que salen por la misma IP, y se evadía cambiando la cabecera `X-Forwarded-For`. El usuario aprobó traer la idea corregida.
- **Ahora:**
  - Cada **empleado** puede hacer hasta **300 peticiones por minuto** a la API, y cada **IP** hasta **600**. Al pasarse, el sistema responde 429 «Demasiadas peticiones seguidas. Espere N segundo(s)…», con la cabecera `Retry-After`.
  - La IP es la real de la conexión. No se lee `X-Forwarded-For` a mano: en el perfil «publico», Spring ya la reemplaza por la IP que informa el túnel (C29).
  - Solo cubre `/api/`; las pantallas y archivos estáticos no se limitan.
  - Los contadores vencidos se borran cada minuto, así que la memoria no crece sin fin.
  - Los topes se cambian en `application.properties` (`ferrecorp.limite.por-empleado` y `ferrecorp.limite.por-ip`).
  - No hay cambios en la base de datos.
### C39 · Mejoras de rendimiento (RNF06–RNF10)
- **Fecha:** 2026-11-30 · **Estado:** Implementado
- **Antes:** con muchas sedes trabajando a la vez el sistema se volvía lento. En las pruebas de estrés, «Tickets por cobrar» cargaba todos los pendientes con sus líneas (1,8 s con miles de pendientes) y ocupaba las 10 conexiones a la base. Ventas, Comprobantes y Finanzas hacían una consulta por cada fila (problema N+1).
- **Ahora:**
  - **Tickets por cobrar** muestra los **50 más antiguos** y el total de la sede, por ejemplo «(180 · se muestran los 50 más antiguos)». Se trae en una sola consulta, sin cargar las líneas.
  - **Comprobantes** ya no carga el JSON enviado a SUNAT ni la venta completa de cada documento. El Encargado de sede ve sus 200 comprobantes más recientes; antes se tomaban los 200 de todas las sedes y luego se filtraban los suyos.
  - Las relaciones entre tablas se cargan **en bloques** (`hibernate.default_batch_fetch_size=100`), no fila por fila.
  - **Caché de 30 segundos:**
    - **Configuración:** antes se leía la tabla dos veces en cada petición. Al cambiar un valor desde el sistema se actualiza al instante.
    - **Dashboard:** sus cifras pueden tener hasta 30 s de antigüedad. Cada sede solo comparte caché con la suya.
  - **20 conexiones** a MySQL (antes 10) y **compresión gzip** de JSON, HTML, CSS y JS.
- **Medición en la base real** (consultas SQL por pantalla, contando las de control de transacción):

  | Pantalla | Antes | Ahora |
  |---|---|---|
  | Petición simple | 24 | 12 |
  | Ventas del mes | 58 | 20 |
  | Comprobantes | 57 | 13 |
  | Finanzas del mes | 54 | 19 |
  | Dashboard completo | 231 | 120 (54 con caché) |

- No hay cambios en la base de datos.

### C40 · Consulta de DNI/RUC con ApiPeru (CU05, CU06, RNF17, RNF18)
- **Fecha:** 2026-11-30 · **Estado:** Implementado
- **Antes (C25, C27):** la consulta de DNI/RUC podía usar el padrón local, Decolecta o ninguno.
- **Ahora:**
  - **Proveedor nuevo:** `apiperu` (apiperu.dev), que se elige con `FERRECORP_CONSULTA_PROVEEDOR=apiperu` y se activa con el token en `APIPERU_TOKEN`. El token no va en el código. El padrón local sigue siendo el valor por defecto.
  - **DNI:** se consulta `POST /dni`. El nombre se guarda como «NOMBRES APELLIDOS», igual que con Decolecta.
  - **RUC:** se consulta `POST /ruc-sunat`, que trae la dirección completa. Si el plan no incluye ese servicio (HTTP 403), se usa `POST /ruc`, que trae el padrón reducido de SUNAT.
  - **Fallos:** si no hay token, se acabaron los créditos (429), el token es inválido (401) o no hay respuesta en 5 s, el sistema muestra «Servicio de consulta no disponible» y pasa al registro manual (CU05 2.1). Si el documento no existe, se trata como «no encontrado».
  - **Origen de los datos:** los clientes quedan con origen RENIEC (DNI) o SUNAT (RUC), como con Decolecta. ApiPeru aclara que no se conecta directamente con RENIEC: sus datos de DNI vienen de fuentes públicas.
  - **Privacidad (PS5-10):** no se escriben nombres, documentos ni el token en los registros del servidor.
- No hay cambios en la base de datos.
