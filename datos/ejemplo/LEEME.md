# Padrón de prueba (C27)

Datos **inventados** para la presentación del proyecto. No corresponden a personas ni empresas reales.
Los DNI empiezan con `99` y los RUC con `20999` o `10999` para que se note que son de prueba.

| Archivo | Formato | Uso |
|---|---|---|
| `padron_dni_ejemplo.csv` | `dni;nombres;apellido_paterno;apellido_materno` | Padrón DNI/RUC → «Cargar DNI» |
| `padron_ruc_ejemplo.csv` | `ruc;razon_social;estado;condicion;direccion` | Padrón DNI/RUC → «Cargar RUC» (sin marcar «padrón oficial») |

Incluye casos para probar los avisos:
- `20999000066`: **NO HABIDO**.
- `20999000077`: **SUSPENSION TEMPORAL**.

## Dataset del equipo (cargado el 2026-11-26)

En `datos/` están `dataset_ferrecorp_dni.csv` (500 personas) y `dataset_ferrecorp_ruc.csv` (500 proveedores).
- **Origen:** las hojas `Personas_DNI` y `Empresas_RUC` del libro `dataset_ferrocorp_dni_ruc.xlsx`. Son datos ficticios hechos por el equipo.
- **Estado:** ya están cargados en `padron_dni` y `padron_ruc` con origen SIMULADO.
- **Lo que no se cargó:** la columna «Rubro de Abastecimiento» del libro, porque el padrón no la usa.
- **Lo que falta:** los RUC no traen dirección. Para emitirles **factura**, en el ticket hay que usar «Completar dirección» (PS5-4).

## Formatos que acepta el sistema

- **Separador:** `;`, `,`, `|` o tabulación. Se detecta solo.
- **Cabecera:** puede estar o no.
- **Codificación:** UTF-8 o ISO-8859-1. Se detecta sola.
- **DNI:** `dni;nombres`, o `dni;nombres;apellido_paterno;apellido_materno`.
- **RUC:**
  - `ruc;razon_social`, con `estado`, `condicion` y `direccion` opcionales;
  - o el **«Padrón reducido del RUC»** oficial de SUNAT, de 15 columnas separadas por `|`. Al cargarlo, marca la casilla «Es el padrón oficial de SUNAT».

Las filas inválidas se rechazan, una por una, sin detener la carga: DNI de largo incorrecto, falta de nombre o nombre genérico como «cliente varios».

## Cambiar de proveedor sin tocar código

Variable de entorno `FERRECORP_CONSULTA_PROVEEDOR`, y luego reiniciar el sistema:
- `padron` (por defecto): este padrón.
- `decolecta`: la API real, con `DECOLECTA_TOKEN`.
- `ninguno`: siempre registro manual.
