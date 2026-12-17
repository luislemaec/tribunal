-- Estado del padrón de cada proceso electoral (pantalla padron.jsf, EstadoPadronService).
--
--   EN_ELABORACION  se asignan iglesias a las mesas y las iglesias actualizan sus miembros.
--   PRELIMINAR      publicado: cada elector puede consultar su mesa; solo corrigen Administrador y Tribunal.
--   DEFINITIVO      bloqueado: requisito para emitir padrones de mesa, actas parciales y certificados, y
--                   para abrir las mesas.
--
-- Lo cambian Administrador o Tribunal. Volver a un estado anterior exige motivo, y un padrón definitivo
-- solo se reabre mientras ninguna mesa haya iniciado su escrutinio.
--
-- Los procesos cerrados y los que ya tienen alguna mesa abierta quedan en DEFINITIVO; los demás, en
-- EN_ELABORACION. No modifica el padrón. Idempotente.

ALTER TABLE tec.proceso_electoral
    ADD COLUMN IF NOT EXISTS proce_estado_padron VARCHAR(20) NOT NULL DEFAULT 'EN_ELABORACION',
    ADD COLUMN IF NOT EXISTS proce_f_estado_padron TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proce_u_estado_padron VARCHAR(255),
    ADD COLUMN IF NOT EXISTS proce_motivo_padron VARCHAR(1000);

ALTER TABLE tec.proceso_electoral_aud
    ADD COLUMN IF NOT EXISTS proce_estado_padron VARCHAR(20),
    ADD COLUMN IF NOT EXISTS proce_f_estado_padron TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proce_u_estado_padron VARCHAR(255),
    ADD COLUMN IF NOT EXISTS proce_motivo_padron VARCHAR(1000);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_proceso_electoral_estado_padron') THEN
        ALTER TABLE tec.proceso_electoral
            ADD CONSTRAINT ck_proceso_electoral_estado_padron
            CHECK (proce_estado_padron IN ('EN_ELABORACION', 'PRELIMINAR', 'DEFINITIVO'));
    END IF;
END $$;

UPDATE tec.proceso_electoral p
   SET proce_estado_padron = 'DEFINITIVO', proce_f_estado_padron = NOW(), proce_u_estado_padron = 'flyway'
 WHERE p.proce_estado_padron = 'EN_ELABORACION'
   AND p.proce_f_estado_padron IS NULL
   AND (p.proce_cerrado = TRUE
        OR EXISTS (SELECT 1 FROM tec.escrutinio_cabecera e
                    WHERE e.proce_id = p.proce_id AND e.estado = TRUE AND e.esca_estado <> 'PENDIENTE'));

-- Última defensa del padrón definitivo: la base rechaza agregar, quitar o mover electores. Marcar que una
-- persona sufragó (columna sufrago) sigue permitido. El mensaje al usuario lo da el servicio.
CREATE OR REPLACE FUNCTION tec.fn_padron_definitivo_bloqueado() RETURNS TRIGGER AS $$
DECLARE
    v_anterior INTEGER;
    v_nuevo INTEGER;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.igpe_id IS NOT DISTINCT FROM OLD.igpe_id AND NEW.mesa_id IS NOT DISTINCT FROM OLD.mesa_id
           AND NEW.proce_id IS NOT DISTINCT FROM OLD.proce_id AND NEW.estado IS NOT DISTINCT FROM OLD.estado THEN
            RETURN NEW;
        END IF;
    END IF;
    IF TG_OP <> 'INSERT' THEN
        v_anterior := OLD.proce_id;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        v_nuevo := NEW.proce_id;
    END IF;
    IF EXISTS (SELECT 1 FROM tec.proceso_electoral
                WHERE proce_id IN (v_anterior, v_nuevo) AND proce_estado_padron = 'DEFINITIVO') THEN
        RAISE EXCEPTION 'El padrón del proceso electoral es definitivo: no se puede modificar'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_padron_definitivo ON tec.padron;
CREATE TRIGGER trg_padron_definitivo BEFORE INSERT OR UPDATE OR DELETE ON tec.padron
    FOR EACH ROW EXECUTE FUNCTION tec.fn_padron_definitivo_bloqueado();
