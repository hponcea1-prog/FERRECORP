-- =====================================================================
-- V9 · Eliminar el kardex (C33, aprobado por el usuario el 2026-11-29).
-- Se borra la tabla movimiento_stock con todos sus registros.
-- Ventas, ingresos, anulaciones y devoluciones siguen guardados en sus propias tablas.
-- Los ajustes de inventario (C18) dejan de tener registro: solo cambia el stock.
-- Ninguna otra tabla tiene claves foráneas hacia movimiento_stock.
-- =====================================================================

DROP TABLE movimiento_stock;
