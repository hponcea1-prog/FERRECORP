# FERRECORP — Instrucciones para Claude

## Contexto de la empresa (leer primero)

El contexto del negocio de FERRECORP está en **`docs/informe-inso.md`**.

Cómo debes usar el informe:

1. **Léelo completo al empezar cada sesión** o antes de cualquier tarea que afecte el modelo de datos, las reglas de negocio o las pantallas. No te quedes solo con un fragmento.
2. **Es la fuente de verdad del negocio.** Las entidades, los procesos, los roles y las reglas que describe mandan sobre cualquier suposición tuya. Si el código y el informe no coinciden, avísame antes de cambiar algo.
3. **No inventes datos de la empresa.** Si falta información (un campo, una regla o un flujo), pregúntame en vez de suponer. Puedes proponer una opción, pero márcala como propuesta.
4. **Cita la sección** del informe en la que te basas cuando tomes una decisión de diseño importante.
5. **No modifiques `docs/informe-inso.md`** salvo que yo te lo pida.

### Mapa del informe

El informe describe un **Sistema Punto de Venta** para la ferretería FERRECORP. Viene convertido desde Word, así que las tablas salen con formato roto: lee el contenido de cada celda aunque las líneas `| --- |` se vean desordenadas.

| Sección | Qué contiene | Cómo usarla |
|---|---|---|
| 1 / 1.1 y RN01–RN08 | El proceso **manual de antes** (cuaderno, solo efectivo, sin SUNAT) | Contexto del problema. **No son reglas del sistema nuevo.** |
| 2.1 RF01–RF38 | Requisitos funcionales por actor (Encargado, Vendedor, Cajero, Cliente, RENIEC, SUNAT) y un listado completo | Qué debe hacer el sistema |
| 2.2 RNF01–RNF18 | Requisitos no funcionales: seguridad, rendimiento, trazabilidad e integridad | Restricciones técnicas obligatorias |
| 2.4 CU01–CU28 | Casos de uso con flujo básico, flujos alternos, pre y post condiciones | El detalle más preciso: mensajes, validaciones y estados |
| 3 a 6 | Diagramas e interfaces | Solo títulos; las imágenes no se convirtieron |

**Roles del sistema:** Encargado, Vendedor y Cajero. Los permisos de cada uno están en RNF05.

### Decisiones tomadas (mandan sobre el informe)

El informe tenía contradicciones y vacíos que ya resolví. Aplica estas decisiones aunque el informe diga otra cosa:

- **D1 · Entrega (RF20):** el Cajero entrega los productos **después** de registrar el pago y emitir el comprobante, como dice CU20. Lo que dice el listado completo (entregar antes del cobro) no aplica.
- **D2 · Cierre de caja (RF29):** los tickets pendientes del día se anulan **solo al cerrar la última caja abierta del día**. Si quedan otras cajas abiertas, los tickets siguen pendientes (CU22, flujo 5.1).
- **D3 · Devoluciones (RF38):** plazo máximo de **48 horas** desde la emisión del comprobante. Pasado ese plazo, el sistema bloquea la devolución (CU25, flujo 2.1).
- **D4 · Ganancias (RF32):** `ganancia = ingresos por ventas − costo de los productos vendidos − gastos operativos` del periodo.
  - El **costo** es lo que se paga al proveedor, no el precio al consumidor. Se registra como **costo unitario en cada ingreso de mercadería** (RF09/CU26), porque cambia entre compras.
  - Los **gastos operativos** (sueldos, servicios básicos, alquiler, etc.) se registran en un **módulo de gastos** nuevo, solo para el Encargado: fecha, categoría, monto, descripción y usuario.
  - El costo de lo vendido se valora con **costo promedio ponderado**:
    - Cada producto guarda su `costo_promedio`.
    - En cada ingreso de mercadería se recalcula: `nuevo_promedio = (stock_actual × costo_promedio + cantidad_ingresada × costo_unitario) / (stock_actual + cantidad_ingresada)`.
    - Cada línea de venta guarda el costo promedio **vigente al momento del cobro**, para que la ganancia histórica no cambie con compras posteriores.
    - El stock inicial es 0 (C12), así que no hace falta un costo inicial.
- **D5 · Código de producto (RF12/CU03):** el sistema asigna un **código correlativo automático** al registrar el producto (`P0001`, `P0002`, …). El código no se edita.
- **D6 · Nombre:** el negocio se llama **FERRECORP**. El paquete Java es `com.ferrecorp` y la base de datos `ferrecorp`.

**Decisiones posteriores (C07 en adelante):** están en `docs/cambios-realizados.md` y también mandan sobre el informe. Las más importantes:
- **Multisede:** cada sede tiene su propio stock.
- **Cajas:** pausa sin arqueo; la primera apertura del día exige un mínimo de S/ 100.
- **Boletas:** boleta simple o con DNI hasta S/ 700; DNI obligatorio por encima de S/ 700.
- **Precios:** PVP = costo × (1 + % utilidad) × 1.18, con precio mayorista por cantidad.
- **Finanzas:** módulo para el Encargado.
- **Yape:** QR pospuesto.

Léelas junto con `docs/modelo-datos.md`.

Si aparece otra contradicción, no la resuelvas por tu cuenta: pregúntame.

## Metodología: Scrum

- El informe tiene errores, así que trabajamos **por sprints**: cada sprint entrega un módulo funcional y en el camino vamos puliendo los requisitos.
- El orden de los sprints y el modelo de datos están en **`docs/modelo-datos.md`**. Es un documento vivo: actualízalo cuando cambie el modelo.
- Las preguntas abiertas (P1, P2, …) de ese documento se resuelven conmigo antes o durante el sprint que las necesita.
- Todo cambio aprobado que se aparte del informe va a la bitácora.

## Control de cambios (bitácora)

- `docs/informe-inso.md` es la **línea base inicial**. Durante el desarrollo puedo aprobar mejoras o cambios técnicos.
- **Cada vez que implementemos algo distinto al informe original**, regístralo brevemente en **`docs/cambios-realizados.md`**: qué decía el informe antes y cómo quedó finalmente en el código.
- Registra solo cambios que yo haya aprobado. Agrega cada entrada en el mismo trabajo en que implementas el cambio, no después.
- El informe base no se edita: los cambios viven en la bitácora.

## Stack del proyecto

- **Backend:** Java 21 con Spring Boot y Maven (`pom.xml`).
- **Base de datos:** MySQL 8.0 local (`localhost:3306`).
- **Frontend:** HTML, CSS y JavaScript en `src/main/resources/static/`.
- **Paquete base:** `com.ferrecorp`.
- **Base de datos:** `ferrecorp`.

## Estructura

```
FERRECORP/
├── CLAUDE.md
├── docs/informe-inso.md          contexto de la empresa (línea base)
├── docs/cambios-realizados.md    bitácora de cambios frente al informe
├── docs/modelo-datos.md          modelo de datos y plan de sprints
├── pom.xml
└── src/
    ├── main/java/com/ferrecorp/  código Java
    ├── main/resources/
    │   ├── application.properties
    │   └── static/               HTML / JS / CSS
    └── test/java/com/ferrecorp/  pruebas
```

## Reglas de trabajo

- Responde y comenta el código en **español**.
- **No escribas contraseñas en el código.** La contraseña de MySQL se lee de la variable de entorno `DB_PASSWORD`.
- Organiza el backend por capas: `controller`, `service`, `repository` y `model`.
- Antes de crear o cambiar tablas, explícame el cambio y espera mi visto bueno.
