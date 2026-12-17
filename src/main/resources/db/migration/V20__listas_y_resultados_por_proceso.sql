-- Listas, candidatos y resultados propios de cada proceso electoral.
--
-- 1. tec.listas.proce_id: cada lista pertenece a un solo proceso. Antes eran comunes: al activar un
--    proceso se copiaban todas las vigentes y editar una cambiaba también los procesos anteriores.
--    Una lista usada en varios procesos conserva su id en uno (el que tiene candidatos o votos; si son
--    varios, el activo y luego el más reciente) y se copia para cada uno de los demás; sus categorías de
--    voto, candidatos, actas de inscripción y lista proclamada pasan a la copia. No se modifica ningún
--    voto: el escrutinio apunta a la categoría, que conserva su id.
--    Las listas que nunca se usaron quedan en el proceso activo (o en el más reciente).
-- 2. Con el proceso cerrado (proce_cerrado), la base rechaza cualquier cambio en sus listas,
--    candidatos, categorías, padrón, JRV, escrutinio y mesas no computadas, sea o no el activo.
-- 3. tec.proceso_resultado_final: copia fija de los resultados al cerrar (listas, candidatos, votos y
--    mesas con sus nombres de ese momento). No se puede editar ni borrar; al reabrir deja de ser vigente.

-- ---------------------------------------------------------------- 1. Lista por proceso
ALTER TABLE tec.listas ADD COLUMN IF NOT EXISTS proce_id INTEGER;
ALTER TABLE tec.listas_aud ADD COLUMN IF NOT EXISTS proce_id INTEGER;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_listas_proceso_electoral') THEN
        ALTER TABLE tec.listas ADD CONSTRAINT fk_listas_proceso_electoral
            FOREIGN KEY (proce_id) REFERENCES tec.proceso_electoral(proce_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_listas_proceso ON tec.listas(proce_id);

DO $$
DECLARE
    v_lista RECORD;
    v_proceso RECORD;
    v_principal INTEGER;
    v_copia INTEGER;
    v_lista_actas INTEGER;
    v_corte TIMESTAMP;
BEGIN
    FOR v_lista IN SELECT * FROM tec.listas WHERE proce_id IS NULL ORDER BY lista_id LOOP
        v_principal := NULL;
        FOR v_proceso IN
            SELECT pe.proce_id, pe.f_crea,
                   (EXISTS (SELECT 1 FROM tec.candidatos c
                             WHERE c.lista_id = v_lista.lista_id AND c.proce_id = pe.proce_id)
                    OR EXISTS (SELECT 1 FROM tec.categoria_voto cv JOIN tec.escrutinio e USING (cat_voto_id)
                                WHERE cv.lista_id = v_lista.lista_id AND cv.proce_id = pe.proce_id)) AS con_datos
              FROM tec.proceso_electoral pe
             WHERE pe.proce_id IN (
                   SELECT c.proce_id FROM tec.candidatos c WHERE c.lista_id = v_lista.lista_id
                   UNION SELECT cv.proce_id FROM tec.categoria_voto cv WHERE cv.lista_id = v_lista.lista_id
                   UNION SELECT p.proce_id FROM tec.proceso_electoral p WHERE p.lista_id_proclamada = v_lista.lista_id)
             ORDER BY con_datos DESC, COALESCE(pe.proce_activo, FALSE) DESC, pe.proce_id DESC
        LOOP
            IF v_principal IS NULL THEN
                v_principal := v_proceso.proce_id;
                v_lista_actas := v_lista.lista_id;
                v_corte := v_proceso.f_crea;
                UPDATE tec.listas SET proce_id = v_principal WHERE lista_id = v_lista.lista_id;
                CONTINUE;
            END IF;
            INSERT INTO tec.listas (lista_nombre, lista_slogan, lista_numero, estado, f_crea, f_actualiza, u_crea,
                                    u_actualiza, proce_id)
            VALUES (v_lista.lista_nombre, v_lista.lista_slogan, v_lista.lista_numero,
                    EXISTS (SELECT 1 FROM tec.categoria_voto cv WHERE cv.lista_id = v_lista.lista_id
                               AND cv.proce_id = v_proceso.proce_id AND cv.estado = TRUE)
                    OR EXISTS (SELECT 1 FROM tec.candidatos c WHERE c.lista_id = v_lista.lista_id
                               AND c.proce_id = v_proceso.proce_id AND c.estado = TRUE),
                    v_lista.f_crea, NOW(), v_lista.u_crea, 'flyway', v_proceso.proce_id)
            RETURNING lista_id INTO v_copia;
            UPDATE tec.categoria_voto SET lista_id = v_copia, categoriavoto = v_copia
             WHERE lista_id = v_lista.lista_id AND proce_id = v_proceso.proce_id;
            UPDATE tec.candidatos SET lista_id = v_copia
             WHERE lista_id = v_lista.lista_id AND proce_id = v_proceso.proce_id;
            UPDATE tec.proceso_electoral SET lista_id_proclamada = v_copia
             WHERE lista_id_proclamada = v_lista.lista_id AND proce_id = v_proceso.proce_id;
            -- Las actas de inscripción no guardan el proceso: las anteriores a la creación del proceso
            -- más nuevo son de este.
            IF v_proceso.con_datos AND v_proceso.f_crea < v_corte THEN
                UPDATE tec.documentos d SET entidad_id = v_copia
                  FROM tec.tipo_documentos t
                 WHERE t.tipdoc_id = d.tipdoc_id
                   AND UPPER(t.tipdoc_nombre) IN ('ACTA DE INSCRIPCION GENERADA', 'ACTA DE INSCRIPCION FIRMADA')
                   AND d.entidad_id = v_lista_actas AND d.f_crea < v_corte;
                v_lista_actas := v_copia;
                v_corte := v_proceso.f_crea;
            END IF;
        END LOOP;
        IF v_principal IS NULL THEN
            UPDATE tec.listas
               SET proce_id = (SELECT pe.proce_id FROM tec.proceso_electoral pe
                                ORDER BY COALESCE(pe.proce_activo, FALSE) DESC, pe.proce_id DESC LIMIT 1)
             WHERE lista_id = v_lista.lista_id;
        END IF;
    END LOOP;
END $$;

-- ---------------------------------------------------------------- 2. Proceso cerrado: solo lectura
CREATE OR REPLACE FUNCTION tec.fn_proceso_cerrado_solo_lectura() RETURNS TRIGGER AS $$
DECLARE
    v_anterior INTEGER;
    v_nuevo INTEGER;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        v_anterior := OLD.proce_id;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        v_nuevo := NEW.proce_id;
    END IF;
    IF EXISTS (SELECT 1 FROM tec.proceso_electoral
                WHERE proce_id IN (v_anterior, v_nuevo) AND proce_cerrado = TRUE) THEN
        RAISE EXCEPTION 'El proceso electoral está cerrado: % es de solo lectura', TG_TABLE_NAME
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$ LANGUAGE plpgsql;

DO $$
DECLARE
    v_tabla TEXT;
BEGIN
    FOREACH v_tabla IN ARRAY ARRAY['listas', 'candidatos', 'categoria_voto', 'padron', 'miembros_jrv',
                                   'escrutinio', 'escrutinio_cabecera', 'mesa_no_computada'] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_proceso_cerrado ON tec.%I', v_tabla);
        EXECUTE format('CREATE TRIGGER trg_proceso_cerrado BEFORE INSERT OR UPDATE OR DELETE ON tec.%I '
            || 'FOR EACH ROW EXECUTE FUNCTION tec.fn_proceso_cerrado_solo_lectura()', v_tabla);
    END LOOP;
END $$;

-- ---------------------------------------------------------------- 3. Copia fija de los resultados
CREATE TABLE IF NOT EXISTS tec.proceso_resultado_final (
    prf_id INTEGER GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    proce_id INTEGER NOT NULL,
    prf_datos TEXT NOT NULL,
    prf_sha256 VARCHAR(64) NOT NULL,
    estado BOOLEAN NOT NULL DEFAULT TRUE,
    f_crea TIMESTAMP,
    f_actualiza TIMESTAMP,
    u_crea VARCHAR(255),
    u_actualiza VARCHAR(255),
    CONSTRAINT fk_proceso_resultado_final_proceso FOREIGN KEY (proce_id) REFERENCES tec.proceso_electoral(proce_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_proceso_resultado_final_vigente
    ON tec.proceso_resultado_final(proce_id) WHERE estado = TRUE;

CREATE OR REPLACE FUNCTION tec.fn_resultado_final_inmutable() RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' OR NEW.prf_datos IS DISTINCT FROM OLD.prf_datos
       OR NEW.prf_sha256 IS DISTINCT FROM OLD.prf_sha256 OR NEW.proce_id IS DISTINCT FROM OLD.proce_id THEN
        RAISE EXCEPTION 'Los resultados finales guardados no se pueden modificar ni borrar'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_resultado_final_inmutable ON tec.proceso_resultado_final;
CREATE TRIGGER trg_resultado_final_inmutable BEFORE UPDATE OR DELETE ON tec.proceso_resultado_final
    FOR EACH ROW EXECUTE FUNCTION tec.fn_resultado_final_inmutable();
