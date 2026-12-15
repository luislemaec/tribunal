-- Actas del cierre del proceso electoral (CierreProcesoService, ActasCierrePdf).
--
-- 1. tec.proceso_electoral.proce_base_reglamentaria: base reglamentaria que el Tribunal escribe al
--    cerrar el proceso; se imprime tal cual en el acta de resultados finales y en la de proclamación.
--    También en la tabla de auditoría (Envers).
-- 2. Tipos documentales de las dos actas. Se generan al cerrar, se guardan en el repositorio de
--    documentos (entidad = proceso) y se dan de baja (estado FALSE) si el Tribunal reabre el proceso.
--
-- Solo agrega una columna y dos tipos documentales; no modifica datos existentes. Idempotente.

ALTER TABLE tec.proceso_electoral
    ADD COLUMN IF NOT EXISTS proce_base_reglamentaria VARCHAR(2000);

ALTER TABLE tec.proceso_electoral_aud
    ADD COLUMN IF NOT EXISTS proce_base_reglamentaria VARCHAR(2000);

INSERT INTO tec.tipo_documentos (estado, f_crea, u_crea, tipdoc_nombre)
SELECT TRUE, NOW(), 'flyway', 'ACTA DE RESULTADOS FINALES'
WHERE NOT EXISTS (
    SELECT 1 FROM tec.tipo_documentos WHERE UPPER(tipdoc_nombre) = 'ACTA DE RESULTADOS FINALES'
);

INSERT INTO tec.tipo_documentos (estado, f_crea, u_crea, tipdoc_nombre)
SELECT TRUE, NOW(), 'flyway', 'ACTA DE PROCLAMACION'
WHERE NOT EXISTS (
    SELECT 1 FROM tec.tipo_documentos WHERE UPPER(tipdoc_nombre) = 'ACTA DE PROCLAMACION'
);
