@echo off
rem ======================================================================
rem  FERRECORP - Inicia el Sistema Punto de Venta y abre el navegador.
rem  Uso: doble clic (o el acceso directo del Escritorio).
rem  Las claves (DB_PASSWORD, etc.) se leen de las variables de entorno
rem  de tu usuario de Windows; aqui no hay ninguna contrasena.
rem ======================================================================
title FERRECORP - Sistema Punto de Venta
cd /d "%~dp0"

rem 1) Si ya esta corriendo, solo abre la pagina.
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing http://localhost:8080 -TimeoutSec 2 | Out-Null; exit 0 } catch { exit 1 }"
if %errorlevel%==0 (
    echo FERRECORP ya esta en marcha. Abriendo el navegador...
    start "" http://localhost:8080
    exit /b 0
)

rem 2) Verifica que exista la contrasena de MySQL.
if "%DB_PASSWORD%"=="" (
    echo.
    echo  Falta la variable de entorno DB_PASSWORD ^(contrasena de MySQL^).
    echo  Creala con:  setx DB_PASSWORD "tu_clave"   y vuelve a abrir este acceso.
    echo.
    pause
    exit /b 1
)

echo.
echo  Iniciando FERRECORP... la primera vez puede tardar un minuto.
echo  El navegador se abrira solo cuando el sistema este listo.
echo  NO CIERRES ESTA VENTANA mientras uses el sistema: cerrarla lo apaga.
echo.

rem 3) En segundo plano: espera a que responda y abre el navegador.
start "" /min powershell -NoProfile -WindowStyle Hidden -Command "for ($i = 0; $i -lt 180; $i++) { try { Invoke-WebRequest -UseBasicParsing http://localhost:8080 -TimeoutSec 2 | Out-Null; Start-Process 'http://localhost:8080'; break } catch { Start-Sleep -Seconds 1 } }"

rem 4) Arranca el sistema (compila solo lo que cambio).
call mvnw.cmd -q spring-boot:run

echo.
echo  FERRECORP se detuvo.
pause
