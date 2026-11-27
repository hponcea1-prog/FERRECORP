-- =====================================================================
-- FERRECORP · QR de Yape del negocio (C16, opción 1: QR estático + confirmación manual)
-- Aprobado el 2026-11-26. Solo agrega una clave de configuración; no crea ni cambia tablas.
-- La imagen se guarda en una carpeta del servidor; aquí va solo el nombre del archivo.
-- =====================================================================

INSERT INTO configuracion (clave, valor, descripcion) VALUES
('yape_qr_ruta', '', 'Archivo con la imagen del QR de Yape del negocio (C16); vacío = sin QR');
