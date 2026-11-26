# Sprint 1 — Sedes, inicio de sesión, roles y empleados

> **Estado:** SQL y propuestas T1–T5 **aprobados** el 2026-11-25. **Código programado, 17 pruebas automáticas en verde y probado en el navegador contra MySQL** el 2026-11-25.
> **Sprint 1 terminado.** P-S1a, P-S1b y P-S1c aprobadas el 2026-11-25 y registradas en la bitácora como **C21**.

**Prueba en el navegador (2026-11-25):** base `ferrecorp` creada, Flyway aplicó V1 y se creó el primer Encargado. Resultados:
- Login con un usuario inexistente → «Usuario o contraseña incorrectos».
- API sin token → 401.
- Menú del Encargado: Empleados y Sedes; el resto aparece deshabilitado, con su sprint.
- Usuario repetido → «El usuario ya existe».
- Vendedor sin sede → «Seleccione la sede del empleado».
- Contraseña corta → rechazada.
- Darse de baja a sí mismo → «No puede dar de baja su propia cuenta». Además, en la tabla no aparece el botón de baja en la fila propia.
- Código de establecimiento inválido → rechazado.
- Búsqueda sin resultados → «No se encontraron empleados».
- Ninguna de estas pruebas guardó datos.
- El Encargado de una sede solo ve a los empleados de su sede (P-S1b).

Corrección hecha durante la prueba: si llegan datos vacíos, la API avisa primero del campo vacío (CU17 3.1) en lugar de un error de longitud.

## 0. Qué se programó

| Capa | Archivos |
|---|---|
| Migración | `src/main/resources/db/migration/V1__sprint1_acceso.sql` (Flyway la aplica sola al arrancar) |
| model | `Rol`, `Sede`, `Empleado`, `Configuracion` |
| repository | `SedeRepository`, `EmpleadoRepository`, `ConfiguracionRepository` |
| service | `AuthService`, `EmpleadoService`, `SedeService`, `ConfiguracionService`, `InicializadorEncargado` (HU1.8) |
| security | `SecurityConfig` (rutas por rol), `JwtService`, `JwtFiltro` (renueva el token), `EmpleadoAutenticado` |
| controller | `AuthController`, `EmpleadoController`, `SedeController`, `ManejadorErrores` |
| Pantallas | `static/index.html` (login), `static/panel.html` (menú por rol, empleados, sedes), `css/estilos.css`, `js/api.js` (token e inactividad), `js/login.js`, `js/panel.js` |
| Pruebas | `AuthServiceTest` (4), `EmpleadoServiceTest` (6), `RutasPorRolTest` (7) |

**API:**

| Método | Ruta | Rol |
|---|---|---|
| POST | `/api/auth/login` | público |
| GET | `/api/auth/yo` | cualquiera con sesión |
| GET / POST | `/api/empleados` (`?nombre=` para buscar) | Encargado |
| PATCH | `/api/empleados/{id}/baja` | Encargado |
| GET / POST | `/api/sedes` | Encargado (solo el general registra) |

**Propuestas aprobadas (C21):**
- **P-S1a:** la contraseña debe tener al menos **8 caracteres**. El informe no fija un mínimo.
- **P-S1b:** un Encargado **con sede** solo ve y administra a los empleados de su sede, y **solo el Encargado general** registra sedes.
- **P-S1c:** el usuario solo admite letras, números, punto, guion y guion bajo, entre 3 y 50 caracteres.

**Cómo arrancar** (después de la sección 5): `.\mvnw.cmd spring-boot:run` y abrir `http://localhost:8080`.

## 1. Objetivo del sprint

Que un Encargado pueda iniciar sesión, crear sedes y registrar empleados (Encargado, Vendedor y Cajero), y que cada empleado entre al sistema viendo solo las opciones de su rol.

## 2. Backlog del sprint (historias de usuario)

| # | Historia | Origen | Criterios de aceptación |
|---|---|---|---|
| HU1.1 | Como **empleado**, quiero iniciar sesión con usuario y contraseña para usar el sistema. | RF01, CU01 | Credenciales erróneas → «Usuario o contraseña incorrectos». Cuenta de baja → «Cuenta desactivada». Si todo está bien, se abre la pantalla de su rol. |
| HU1.2 | Como **sistema**, quiero que cada rol acceda solo a sus funciones. | RF02, RNF05 | Si un Vendedor o un Cajero llama a una ruta de Encargado, el sistema responde 403 (acceso denegado). |
| HU1.3 | Como **sistema**, quiero proteger las rutas con un token JWT que expire tras 5 minutos de inactividad. | RF03, RNF04 | Sin token o con token vencido → 401 (no autenticado) y vuelta al login. Si el usuario sigue activo, el token se renueva solo. |
| HU1.4 | Como **Encargado**, quiero registrar empleados con su rol y su sede. | RF35, CU17, RNF03 | El usuario no se puede repetir («El usuario ya existe»). La contraseña se guarda con bcrypt. El empleado queda activo. |
| HU1.5 | Como **Encargado**, quiero listar y buscar empleados por nombre. | RF36, CU18 | Muestra nombre, usuario, rol, sede y estado. Sin resultados → «No se encontraron empleados». |
| HU1.6 | Como **Encargado**, quiero dar de baja a un empleado. | RF37, CU19 | Pide confirmación. No permite darse de baja a sí mismo («No puede dar de baja su propia cuenta»). El historial del empleado se conserva. |
| HU1.7 | Como **Encargado**, quiero registrar y listar las sedes. | C09 | Nombre, dirección y código de establecimiento SUNAT; los tres son únicos. |
| HU1.8 | Como **dueño**, quiero que el sistema cree el primer Encargado al arrancar por primera vez. | — | Solo si no hay empleados. El usuario y la contraseña se leen de variables de entorno, nunca del código. |

**Definición de terminado:**
- El código está por capas (controller, service, repository, model).
- Hay pruebas automáticas de las reglas: no repetir usuario, no darse de baja a sí mismo y rutas por rol.
- Se probó en el navegador.
- Las entradas de la bitácora pasan a "Implementado".

## 3. Propuestas técnicas (necesitan tu visto bueno)

| # | Propuesta | Por qué |
|---|---|---|
| T1 | Usar **Flyway** para crear las tablas: cada cambio de la base es un archivo `V1__...sql` versionado dentro del proyecto. | El SQL queda guardado y versionado, se aplica igual en cada sede o servidor, y encaja con Scrum (V1 en el sprint 1, V2 en el 2…). |
| T2 | El **primer Encargado** se crea con las variables de entorno `FERRECORP_ADMIN_USER` y `FERRECORP_ADMIN_PASSWORD`. | Así no hay contraseñas en el código y el sistema no arranca sin nadie que pueda entrar. |
| T3 | El Encargado puede tener `sede_id = NULL`, lo que significa que **administra todas las sedes**. Vendedores y Cajeros siempre tienen sede. | Hace falta para crear la primera sede: al arrancar todavía no existe ninguna. |
| T4 | El token **dura 5 minutos** y se **renueva con cada petición**. Si pasan 5 minutos sin actividad, vence. | Así se cumple RNF04 sin guardar sesiones en la base. |
| T5 | Spring Security + la librería `jjwt` para el token, y `BCryptPasswordEncoder` para las contraseñas. | Son el estándar en Spring Boot. |

## 4. SQL propuesto (migración `V1__sprint1_acceso.sql`)

```sql
-- La base de datos la creas tú una sola vez:
-- CREATE DATABASE ferrecorp CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;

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
```

**No incluye** valores que todavía no has definido, como el stock mínimo por defecto. Se agregan en el sprint que los necesite.

## 5. Lo que necesitas preparar antes de probar

1. Crear la base de datos (una vez), en SQLTools o en MySQL Workbench:
   `CREATE DATABASE ferrecorp CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;`
2. Crear las variables de entorno de tu usuario de Windows. **Pon tú los valores; yo no escribo contraseñas.**
   - `DB_PASSWORD`: tu contraseña de MySQL. Hoy **no está definida**.
   - `FERRECORP_ADMIN_USER` y `FERRECORP_ADMIN_PASSWORD`: el primer Encargado.
3. ~~Compilar: agregar el Maven Wrapper.~~ **Hecho:** `mvnw.cmd` y `.mvn/wrapper/` ya están en el proyecto (Maven 3.9.9, checksum verificado).
4. *(Opcional)* `FERRECORP_JWT_SECRET` (32 caracteres o más): sin ella, las sesiones se cierran cada vez que reinicias el sistema.
