@echo off
rem ======================================================================
rem  FERRECORP - Modo publico (para mostrar en clase con un enlace).
rem  1) Compila el sistema en un .jar (sin herramientas de desarrollo).
rem  2) Lo inicia con el perfil "publico" (solo escucha a esta PC).
rem  3) Abre un tunel de Cloudflare y muestra el enlace https para compartir.
rem  Cerrar esta ventana apaga el tunel; cerrar la del servidor apaga el sistema.
rem ======================================================================
title FERRECORP - Modo publico (tunel)
cd /d "%~dp0"

if "%DB_PASSWORD%"=="" (
    echo Falta la variable de entorno DB_PASSWORD. Creala con: setx DB_PASSWORD "tu_clave"
    pause & exit /b 1
)
if not exist "tools\cloudflared.exe" (
    echo Falta tools\cloudflared.exe. Descargalo desde la pagina oficial de Cloudflare:
    echo https://github.com/cloudflare/cloudflared/releases  ^(cloudflared-windows-amd64.exe^)
    echo y guardalo como tools\cloudflared.exe
    pause & exit /b 1
)

rem Si ya hay un FERRECORP corriendo (por ejemplo el de desarrollo), hay que cerrarlo antes.
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing http://127.0.0.1:8080 -TimeoutSec 2 | Out-Null; exit 0 } catch { exit 1 }"
if %errorlevel%==0 (
    echo.
    echo  Ya hay un FERRECORP corriendo en el puerto 8080.
    echo  Cierralo primero ^(su ventana negra^) y vuelve a abrir este archivo.
    echo.
    pause & exit /b 1
)

echo.
echo  [1/3] Compilando el sistema... ^(puede tardar un minuto^)
call mvnw.cmd -q -DskipTests package
if errorlevel 1 ( echo No se pudo compilar. & pause & exit /b 1 )
for %%f in (target\ferrecorp-*.jar) do set JAR=%%f

echo  [2/3] Iniciando el servidor en otra ventana...
start "FERRECORP - servidor (no cerrar)" java -jar "%JAR%" --spring.profiles.active=publico

powershell -NoProfile -Command "for ($i = 0; $i -lt 120; $i++) { try { Invoke-WebRequest -UseBasicParsing http://127.0.0.1:8080 -TimeoutSec 2 | Out-Null; exit 0 } catch { Start-Sleep -Seconds 1 } }; exit 1"
if errorlevel 1 ( echo El servidor no respondio. Revisa su ventana. & pause & exit /b 1 )

echo  [3/3] Abriendo el tunel. Busca abajo la linea con  https://....trycloudflare.com
echo        Ese es el enlace para compartir en clase. Cambia cada vez que lo abres.
echo.
tools\cloudflared.exe tunnel --no-autoupdate --url http://127.0.0.1:8080

echo.
echo  El tunel se cerro. El servidor sigue en su ventana; cierrala para apagarlo.
pause
