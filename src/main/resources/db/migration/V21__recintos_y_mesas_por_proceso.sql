-- Recintos y mesas propios de cada proceso electoral.
--
-- Antes eran comunes: renombrar un recinto, inactivar una mesa o completar su junta en un proceso cambiaba
-- también los anteriores. Ahora tec.recintos.proce_id y tec.mesas.proce_id indican su único proceso.
--
-- 1. Un recinto o una mesa usados en varios procesos (padrón, JRV, escrutinio, documentos, QR o mesa no
--    computada) conservan su id en uno (el activo; si no lo usa, el más reciente) y se copian para cada uno
--    de los demás. Solo cambia a qué mesa apuntan esos registros: no se modifica ningún voto, elector ni
--    designación. La copia lleva los mismos datos, para que cada proceso se siga viendo igual.
-- 2. Una mesa sin uso queda en el proceso de su recinto; un recinto sin uso, en el activo (o el más reciente).
-- 3. Con el proceso cerrado, la base rechaza también los cambios en sus recintos y mesas.
--
-- Se puede repetir: solo toca los recintos y mesas que aún no tienen proceso.

ALTER TABLE tec.recintos ADD COLUMN IF NOT EXISTS proce_id INTEGER;
ALTER TABLE tec.recintos_aud ADD COLUMN IF NOT EXISTS proce_id INTEGER;
ALTER TABLE tec.mesas ADD COLUMN IF NOT EXISTS proce_id INTEGER;
ALTER TABLE tec.mesas_aud ADD COLUMN IF NOT EXISTS proce_id INTEGER;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_recintos_proceso_electoral') THEN
        ALTER TABLE tec.recintos ADD CONSTRAINT fk_recintos_proceso_electoral
            FOREIGN KEY (proce_id) REFERENCES tec.proceso_electoral(proce_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_mesas_proceso_electoral') THEN
        ALTER TABLE tec.mesas ADD CONSTRAINT fk_mesas_proceso_electoral
            FOREIGN KEY (proce_id) REFERENCES tec.proceso_electoral(proce_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_recintos_proceso ON tec.recintos(proce_id);
CREATE INDEX IF NOT EXISTS idx_mesas_proceso ON tec.mesas(proce_id);

DO $$
DECLARE
    -- Con proce_id y mesa_id. Las cinco primeras tienen el bloqueo de proceso cerrado de V20.
    c_con_bloqueo CONSTANT TEXT[] := ARRAY['padron', 'miembros_jrv', 'escrutinio', 'escrutinio_cabecera',
                                           'mesa_no_computada'];
    c_con_mesa CONSTANT TEXT[] := c_con_bloqueo || ARRAY['documentos', 'acceso_qr_acta'];
    v_tabla TEXT;
    v_defecto INTEGER;
    v_fila RECORD;
    v_nuevo INTEGER;
BEGIN
    SELECT pe.proce_id INTO v_defecto FROM tec.proceso_electoral pe
     ORDER BY COALESCE(pe.proce_activo, FALSE) DESC, pe.proce_id DESC LIMIT 1;
    IF v_defecto IS NULL THEN
        RETURN; -- base sin procesos: no hay a quién asignarlos
    END IF;

    -- En qué procesos se usó cada mesa y cada recinto que aún no tiene proceso.
    CREATE TEMP TABLE v21_mesa (mesa_id INTEGER, proce_id INTEGER, nuevo_id INTEGER, principal BOOLEAN,
                                PRIMARY KEY (mesa_id, proce_id)) ON COMMIT DROP;
    CREATE TEMP TABLE v21_recinto (rec_id INTEGER, proce_id INTEGER, nuevo_id INTEGER, principal BOOLEAN,
                                   PRIMARY KEY (rec_id, proce_id)) ON COMMIT DROP;
    FOREACH v_tabla IN ARRAY c_con_mesa LOOP
        EXECUTE format('INSERT INTO v21_mesa (mesa_id, proce_id) SELECT DISTINCT t.mesa_id, t.proce_id '
            || 'FROM tec.%I t JOIN tec.mesas m ON m.mesa_id = t.mesa_id AND m.proce_id IS NULL '
            || 'JOIN tec.proceso_electoral pe ON pe.proce_id = t.proce_id ON CONFLICT DO NOTHING', v_tabla);
    END LOOP;
    INSERT INTO v21_recinto (rec_id, proce_id)
    SELECT u.rec_id, u.proce_id
      FROM (SELECT m.rec_id, v.proce_id FROM v21_mesa v JOIN tec.mesas m ON m.mesa_id = v.mesa_id
            UNION SELECT d.rec_id, d.proce_id FROM tec.documentos d
            UNION SELECT q.rec_id, q.proce_id FROM tec.acceso_qr_acta q) u
      JOIN tec.recintos r ON r.rec_id = u.rec_id AND r.proce_id IS NULL
      JOIN tec.proceso_electoral pe ON pe.proce_id = u.proce_id;
    INSERT INTO v21_recinto (rec_id, proce_id)
    SELECT r.rec_id, v_defecto FROM tec.recintos r
     WHERE r.proce_id IS NULL AND NOT EXISTS (SELECT 1 FROM v21_recinto v WHERE v.rec_id = r.rec_id);

    UPDATE v21_mesa v SET principal = (v.proce_id = (SELECT x.proce_id FROM v21_mesa x
        JOIN tec.proceso_electoral pe ON pe.proce_id = x.proce_id WHERE x.mesa_id = v.mesa_id
        ORDER BY COALESCE(pe.proce_activo, FALSE) DESC, pe.proce_id DESC LIMIT 1));
    UPDATE v21_recinto v SET principal = (v.proce_id = (SELECT x.proce_id FROM v21_recinto x
        JOIN tec.proceso_electoral pe ON pe.proce_id = x.proce_id WHERE x.rec_id = v.rec_id
        ORDER BY COALESCE(pe.proce_activo, FALSE) DESC, pe.proce_id DESC LIMIT 1));

    -- Mesas sin uso: el proceso que conserva su recinto (o el que el recinto ya tenga).
    INSERT INTO v21_mesa (mesa_id, proce_id, principal)
    SELECT m.mesa_id, COALESCE(r.proce_id, v.proce_id, v_defecto), TRUE
      FROM tec.mesas m
      LEFT JOIN tec.recintos r ON r.rec_id = m.rec_id
      LEFT JOIN v21_recinto v ON v.rec_id = m.rec_id AND v.principal
     WHERE m.proce_id IS NULL AND NOT EXISTS (SELECT 1 FROM v21_mesa x WHERE x.mesa_id = m.mesa_id);

    UPDATE v21_recinto SET nuevo_id = rec_id WHERE principal;
    UPDATE v21_mesa SET nuevo_id = mesa_id WHERE principal;
    UPDATE tec.recintos r SET proce_id = v.proce_id FROM v21_recinto v WHERE v.rec_id = r.rec_id AND v.principal;

    FOR v_fila IN SELECT * FROM v21_recinto WHERE NOT principal ORDER BY proce_id, rec_id LOOP
        INSERT INTO tec.recintos (rec_nombre, gelo_id, estado_tarea, estado, f_crea, f_actualiza, u_crea,
                                  u_actualiza, proce_id)
        SELECT rec_nombre, gelo_id, estado_tarea, estado, f_crea, NOW(), u_crea, 'flyway', v_fila.proce_id
          FROM tec.recintos WHERE rec_id = v_fila.rec_id
        RETURNING rec_id INTO v_nuevo;
        UPDATE v21_recinto SET nuevo_id = v_nuevo WHERE rec_id = v_fila.rec_id AND proce_id = v_fila.proce_id;
    END LOOP;

    FOR v_fila IN SELECT * FROM v21_mesa WHERE NOT principal ORDER BY proce_id, mesa_id LOOP
        INSERT INTO tec.mesas (mesa_nombre, rec_id, gelo_id, estado_tarea, totalvotos, totalpapetelasuso,
                               totalausentismo, tieneerrorconteo, observacion, u_responsable, estado, f_crea,
                               f_actualiza, u_crea, u_actualiza, proce_id)
        SELECT mesa_nombre, rec_id, gelo_id, estado_tarea, totalvotos, totalpapetelasuso, totalausentismo,
               tieneerrorconteo, observacion, u_responsable, estado, f_crea, NOW(), u_crea, 'flyway', v_fila.proce_id
          FROM tec.mesas WHERE mesa_id = v_fila.mesa_id
        RETURNING mesa_id INTO v_nuevo;
        UPDATE v21_mesa SET nuevo_id = v_nuevo WHERE mesa_id = v_fila.mesa_id AND proce_id = v_fila.proce_id;
    END LOOP;

    UPDATE tec.mesas m SET proce_id = v.proce_id FROM v21_mesa v WHERE v.mesa_id = m.mesa_id AND v.principal;
    -- Cada mesa (la original o su copia) queda en el recinto de su mismo proceso.
    UPDATE tec.mesas m SET rec_id = r.nuevo_id
      FROM v21_mesa v JOIN v21_recinto r ON r.proce_id = v.proce_id
     WHERE v.nuevo_id = m.mesa_id AND r.rec_id = m.rec_id AND r.nuevo_id <> m.rec_id;

    -- Los registros de los demás procesos pasan a su copia. El bloqueo de los procesos cerrados se
    -- levanta solo aquí: cambia el id de la mesa, no el dato.
    FOREACH v_tabla IN ARRAY c_con_bloqueo LOOP
        EXECUTE format('ALTER TABLE tec.%I DISABLE TRIGGER trg_proceso_cerrado', v_tabla);
    END LOOP;
    FOREACH v_tabla IN ARRAY c_con_mesa LOOP
        EXECUTE format('UPDATE tec.%I t SET mesa_id = v.nuevo_id FROM v21_mesa v '
            || 'WHERE NOT v.principal AND t.mesa_id = v.mesa_id AND t.proce_id = v.proce_id', v_tabla);
    END LOOP;
    FOREACH v_tabla IN ARRAY ARRAY['documentos', 'acceso_qr_acta'] LOOP
        EXECUTE format('UPDATE tec.%I t SET rec_id = v.nuevo_id FROM v21_recinto v '
            || 'WHERE NOT v.principal AND t.rec_id = v.rec_id AND t.proce_id = v.proce_id', v_tabla);
    END LOOP;
    FOREACH v_tabla IN ARRAY c_con_bloqueo LOOP
        EXECUTE format('ALTER TABLE tec.%I ENABLE TRIGGER trg_proceso_cerrado', v_tabla);
    END LOOP;
END $$;

-- Proceso cerrado: sus recintos y mesas también quedan en solo lectura (función de V20).
DO $$
DECLARE
    v_tabla TEXT;
BEGIN
    FOREACH v_tabla IN ARRAY ARRAY['recintos', 'mesas'] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_proceso_cerrado ON tec.%I', v_tabla);
        EXECUTE format('CREATE TRIGGER trg_proceso_cerrado BEFORE INSERT OR UPDATE OR DELETE ON tec.%I '
            || 'FOR EACH ROW EXECUTE FUNCTION tec.fn_proceso_cerrado_solo_lectura()', v_tabla);
    END LOOP;
END $$;
