-- Actas del cierre del proceso ya suscritas (CierreProcesoService.cargarActaFirmada).
--
-- Tipos documentales del escaneado firmado del acta de resultados finales y del acta de proclamación.
-- Cada uno queda enlazado al acta generada (doc_origen_id) y se da de baja (estado FALSE) al
-- reemplazarlo, al volver a generar las actas o al reabrir el proceso.
--
-- Solo agrega dos tipos documentales; no modifica datos existentes. Idempotente.

INSERT INTO tec.tipo_documentos (estado, f_crea, u_crea, tipdoc_nombre)
SELECT TRUE, NOW(), 'flyway', 'ACTA DE RESULTADOS FINALES FIRMADA'
WHERE NOT EXISTS (
    SELECT 1 FROM tec.tipo_documentos WHERE UPPER(tipdoc_nombre) = 'ACTA DE RESULTADOS FINALES FIRMADA'
);

INSERT INTO tec.tipo_documentos (estado, f_crea, u_crea, tipdoc_nombre)
SELECT TRUE, NOW(), 'flyway', 'ACTA DE PROCLAMACION FIRMADA'
WHERE NOT EXISTS (
    SELECT 1 FROM tec.tipo_documentos WHERE UPPER(tipdoc_nombre) = 'ACTA DE PROCLAMACION FIRMADA'
);
