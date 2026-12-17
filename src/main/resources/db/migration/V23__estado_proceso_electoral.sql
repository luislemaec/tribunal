-- Estado del proceso electoral (pantalla cronograma.jsf, EstadoProcesoService).
--
--   EN_PREPARACION  se configuran fechas, cronograma, autoridades, recintos y mesas. Sin padrón, listas,
--                   candidatos ni juntas, y sus fases todavía no habilitan nada.
--   EN_CURSO        convocado: todo el trabajo electoral.
--
-- «Cerrado» no se guarda aquí: lo sigue indicando proce_cerrado (V17), del que dependen los triggers de
-- solo lectura. Así los dos datos no pueden contradecirse.
--
-- Los procesos cerrados y los que ya tienen padrón, listas, candidatos, juntas o escrutinio quedan
-- EN_CURSO; los demás, EN_PREPARACION. No modifica ningún otro dato. Idempotente.

ALTER TABLE tec.proceso_electoral
    ADD COLUMN IF NOT EXISTS proce_estado VARCHAR(20) NOT NULL DEFAULT 'EN_PREPARACION',
    ADD COLUMN IF NOT EXISTS proce_f_convocatoria TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proce_u_convocatoria VARCHAR(255);

ALTER TABLE tec.proceso_electoral_aud
    ADD COLUMN IF NOT EXISTS proce_estado VARCHAR(20),
    ADD COLUMN IF NOT EXISTS proce_f_convocatoria TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proce_u_convocatoria VARCHAR(255);

DO $$
BEGIN
    -- La restricción marca la primera ejecución: una segunda no vuelve a cambiar los estados.
    IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_proceso_electoral_estado') THEN
        RETURN;
    END IF;
    ALTER TABLE tec.proceso_electoral
        ADD CONSTRAINT ck_proceso_electoral_estado CHECK (proce_estado IN ('EN_PREPARACION', 'EN_CURSO'));

    UPDATE tec.proceso_electoral p
       SET proce_estado = 'EN_CURSO'
     WHERE p.proce_cerrado = TRUE
        OR p.proce_estado_padron <> 'EN_ELABORACION'
        OR EXISTS (SELECT 1 FROM tec.padron x WHERE x.proce_id = p.proce_id AND x.estado = TRUE)
        OR EXISTS (SELECT 1 FROM tec.listas x WHERE x.proce_id = p.proce_id AND x.estado = TRUE)
        OR EXISTS (SELECT 1 FROM tec.candidatos x WHERE x.proce_id = p.proce_id AND x.estado = TRUE)
        OR EXISTS (SELECT 1 FROM tec.miembros_jrv x WHERE x.proce_id = p.proce_id AND x.estado = TRUE)
        OR EXISTS (SELECT 1 FROM tec.escrutinio_cabecera x WHERE x.proce_id = p.proce_id AND x.estado = TRUE);
END $$;
