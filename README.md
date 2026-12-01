# FERRECORP · Sistema Punto de Venta

Sistema Punto de Venta para la ferretería **FERRECORP**, hecho para el curso de Ingeniería del Software (UPAO, 2026-20).

Sirve para:
- registrar tickets de pedido;
- abrir y cerrar cajas y cobrar en efectivo, con tarjeta o con Yape;
- emitir boletas y facturas electrónicas;
- registrar devoluciones y notas de crédito;
- llevar el inventario de cada sede;
- registrar gastos y ver reportes de ganancias.

Tiene tres roles: **Encargado**, **Vendedor** y **Cajero**.

> Proyecto académico. Los DNI, RUC y nombres de `datos/` son **ficticios**. La conexión con SUNAT (Nubefact) y con la consulta de DNI/RUC (Decolecta o ApiPeru) está preparada, pero queda apagada si no se definen sus tokens.

## Tecnologías

- **Backend:** Java 21, Spring Boot 3.5 y Maven (incluye `mvnw`, así que no hace falta instalar Maven).
- **Base de datos:** MySQL 8. Flyway crea las tablas solo (`src/main/resources/db/migration`).
- **Seguridad:** Spring Security con JWT y contraseñas cifradas con BCrypt.
- **Frontend:** HTML, CSS y JavaScript sin frameworks (`src/main/resources/static`).

## Requisitos

- [Java 21](https://adoptium.net/) (JDK)
- [MySQL 8](https://dev.mysql.com/downloads/installer/)
- Windows, para usar los lanzadores `.cmd`. En otro sistema, usa `./mvnw spring-boot:run`.

## Instalación

1. **Crea la base de datos** en MySQL (una sola vez):

   ```sql
   CREATE DATABASE ferrecorp CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;
   ```

2. **Define las variables de entorno.** Las claves nunca se escriben en el código. En PowerShell:

   ```powershell
   setx DB_PASSWORD "tu_clave_de_mysql"
   setx FERRECORP_ADMIN_USER "admin"
   setx FERRECORP_ADMIN_PASSWORD "una_clave_de_8_o_mas_caracteres"
   ```

   Cierra y vuelve a abrir la terminal para que se apliquen.

   | Variable | Obligatoria | Para qué sirve |
   |---|---|---|
   | `DB_PASSWORD` | Sí | Contraseña de MySQL |
   | `DB_USER` | No (`root`) | Usuario de MySQL |
   | `FERRECORP_ADMIN_USER` / `FERRECORP_ADMIN_PASSWORD` | La primera vez | Crean el primer Encargado si no hay empleados |
   | `FERRECORP_JWT_SECRET` | No | Clave de 32 o más caracteres para que las sesiones sobrevivan a un reinicio |
   | `FERRECORP_CONSULTA_PROVEEDOR` | No (`padron`) | Consulta de DNI/RUC: `padron`, `decolecta`, `apiperu` o `ninguno` |
   | `DECOLECTA_TOKEN`, `APIPERU_TOKEN`, `NUBEFACT_RUTA`, `NUBEFACT_TOKEN` | No | Servicios reales de consulta y facturación |

3. **Inicia el sistema:** doble clic en `iniciar-ferrecorp.cmd`. También puedes ejecutar `mvnw spring-boot:run`.

   La primera vez tarda unos minutos, porque descarga las dependencias y crea las tablas. Luego abre `http://localhost:8080` y entra con el Encargado del paso 2.

4. **Opcional: carga el padrón de prueba.** En el panel del Encargado, entra a **Padrón DNI/RUC** y carga los CSV de `datos/`. Están explicados en `datos/ejemplo/LEEME.md`.

## Mostrarlo por internet (modo público)

`iniciar-publico.cmd`:
- compila el sistema;
- lo inicia solo para esta PC;
- abre un túnel gratuito de Cloudflare que da un enlace `https://….trycloudflare.com` para compartir.

Necesita `tools\cloudflared.exe` (`cloudflared-windows-amd64.exe` de [las versiones oficiales](https://github.com/cloudflare/cloudflared/releases)).

El enlace cambia cada vez y deja de funcionar al cerrar la ventana. Usa contraseñas fuertes antes de compartirlo.

## Pruebas

```powershell
.\mvnw.cmd test
```

## Documentación

- `docs/modelo-datos.md`: modelo de datos y plan de sprints.
- `docs/sprint-1.md` a `docs/sprint-6.md`: lo planificado y lo entregado en cada sprint.
- `docs/cambios-realizados.md`: bitácora de cambios frente a los requisitos originales.
- `docs/diagrama-clases.html`: diagrama de clases interactivo (ábrelo en el navegador). Se genera del código con
  `node scripts/diagrama-clases/generar.js`; vuelve a ejecutarlo cuando cambien las clases.

El informe de requisitos del curso (`docs/informe-inso.md`) no se publica en este repositorio.
