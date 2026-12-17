-- Limpieza única: las cuentas que conservan el rol SITEC-Presidente-mesa de procesos ya cerrados
-- (desde ahora el cierre lo retira solo, CierreProcesoService.cerrar) lo pierden; si no les queda
-- otro rol activo, la cuenta se desactiva. Mismo criterio que UsuarioService.retirarRolPresidenteMesa.
-- Salvaguarda: no se toca a quien preside una mesa (u_responsable) del proceso activo y abierto, así
-- que es segura también en plena jornada. No borra nada, no cambia contraseñas y deja una entrada por
-- cuenta en la bitácora (tec.procesos). Idempotente: una segunda ejecución no encuentra cuentas.

DO $$
DECLARE
    v_rol    INTEGER;
    r        RECORD;
    v_cuenta BOOLEAN;
BEGIN
    SELECT rol_id INTO v_rol FROM public.tb_rol WHERE rol_nombre = 'SITEC-Presidente-mesa' ORDER BY rol_id LIMIT 1;
    IF v_rol IS NULL THEN
        RETURN;
    END IF;

    FOR r IN
        SELECT ru.rous_id, u.usu_id, u.usu_nombre
          FROM public.tb_role_user ru
          JOIN public.tb_usuario u ON u.usu_id = ru.usu_id
         WHERE ru.rol_id = v_rol AND ru.estado = TRUE
           AND NOT EXISTS (
               SELECT 1
                 FROM tec.mesas m
                 JOIN tec.proceso_electoral p ON p.proce_id = m.proce_id
                WHERE p.proce_activo = TRUE AND p.proce_cerrado = FALSE AND m.estado = TRUE
                  AND TRIM(m.u_responsable) = TRIM(u.usu_nombre))
    LOOP
        UPDATE public.tb_role_user
           SET estado = FALSE, f_actualiza = NOW(), u_actualiza = 'flyway'
         WHERE rous_id = r.rous_id;

        UPDATE public.tb_usuario
           SET estado = FALSE, f_actualiza = NOW(), u_actualiza = 'flyway'
         WHERE usu_id = r.usu_id AND estado = TRUE
           AND NOT EXISTS (SELECT 1 FROM public.tb_role_user o
                            WHERE o.usu_id = r.usu_id AND o.estado = TRUE);
        v_cuenta := FOUND;

        INSERT INTO tec.procesos (actividad, ip, estado, f_crea, u_crea)
        VALUES (LEFT('RETIRA_ROL_PRESIDENTE_MESA | MÓDULO: USUARIOS; RESULTADO: EXITOSO; DETALLE: Usuario: '
                     || COALESCE(r.usu_nombre, '') || '; Cuenta desactivada: '
                     || CASE WHEN v_cuenta THEN 'Sí' ELSE 'No' END
                     || '; Motivo: Limpieza automática (Flyway V25): rol de un proceso ya cerrado', 255),
                'flyway', TRUE, NOW(), 'flyway');
    END LOOP;
END $$;
