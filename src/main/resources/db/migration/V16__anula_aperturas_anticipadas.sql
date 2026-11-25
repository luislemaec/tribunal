-- Anula automáticamente las aperturas de mesa registradas antes del inicio de la fase SUFRAGIO del
-- proceso activo (aperturas hechas antes de existir el control de horario en actaE y la App).
-- Mismo criterio que la acción manual EscrutinioService.anularAperturaAnticipada:
--   * proceso electoral activo con fase SUFRAGIO vigente (estado TRUE);
--   * escrutinio ABIERTO, con fecha de apertura anterior al inicio de la fase SUFRAGIO;
--   * sin ningún registro de conteo de la mesa en el proceso (tec.escrutinio).
-- Las mesas con conteo guardado, acta física o cierre NO se tocan.
-- Cada mesa vuelve a PENDIENTE y queda una entrada en la bitácora (tec.procesos) con la acción
-- ANULA_APERTURA_ANTICIPADA, que CatalogoActividades muestra como "Anuló apertura anticipada".
-- Salvaguarda: solo actúa antes de la fecha y hora de inicio de la fase SUFRAGIO; si se ejecutara el
-- día de la elección después de esa hora, no anula aperturas legítimas. Idempotente: una segunda
-- ejecución no encuentra mesas ABIERTAS anticipadas.
WITH anticipadas AS (
    SELECT c.esca_id,
           c.esca_fecha_apertura,
           c.esca_presidente,
           m.mesa_nombre,
           r.rec_nombre
    FROM tec.escrutinio_cabecera c
    JOIN tec.proceso_electoral p ON p.proce_id = c.proce_id AND p.proce_activo = TRUE
    JOIN tec.cronograma_fase f ON f.proce_id = c.proce_id AND f.cref_fase = 'SUFRAGIO' AND f.estado = TRUE
    JOIN tec.mesas m ON m.mesa_id = c.mesa_id
    LEFT JOIN tec.recintos r ON r.rec_id = m.rec_id
    WHERE c.esca_estado = 'ABIERTO'
      AND c.esca_fecha_apertura IS NOT NULL
      AND c.esca_fecha_apertura < f.cref_fecha_inicio
      AND LOCALTIMESTAMP < f.cref_fecha_inicio
      AND NOT EXISTS (
          SELECT 1 FROM tec.escrutinio e
          WHERE e.mesa_id = c.mesa_id AND e.proce_id = c.proce_id
      )
),
bitacora AS (
    INSERT INTO tec.procesos (actividad, ip, estado, f_crea, u_crea)
    SELECT LEFT('ANULA_APERTURA_ANTICIPADA | MÓDULO: ESCRUTINIO; RESULTADO: EXITOSO; DETALLE: Mesa: '
                || COALESCE(a.mesa_nombre, '') || '; Recinto: ' || COALESCE(a.rec_nombre, '')
                || '; Apertura: ' || to_char(a.esca_fecha_apertura, 'DD/MM/YYYY HH24:MI')
                || '; Registrada por: ' || COALESCE(a.esca_presidente, '')
                || '; Motivo: Anulación automática (Flyway V16): apertura anterior al inicio de la fase Sufragio',
                255),
           'flyway', TRUE, NOW(), 'flyway'
    FROM anticipadas a
)
UPDATE tec.escrutinio_cabecera c
SET esca_estado = 'PENDIENTE',
    esca_fecha_apertura = NULL,
    esca_fecha_inicio_conteo = NULL,
    esca_presidente = NULL,
    esca_obs_apertura = NULL,
    f_actualiza = NOW(),
    u_actualiza = 'flyway'
FROM anticipadas a
WHERE c.esca_id = a.esca_id;
