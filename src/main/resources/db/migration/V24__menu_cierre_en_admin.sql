-- «Cierre del proceso» pasa al grupo de «Acta Escrutinio» (ADMIN), justo después de ese menú.
-- Solo cambia la ubicación: el nombre, la página y los roles con acceso quedan igual. Idempotente.

DO $$
DECLARE
    v_cierre INTEGER;
    v_padre  INTEGER;
    v_orden  INTEGER;
BEGIN
    SELECT menu_id INTO v_cierre FROM public.tb_menu WHERE componente_id = 'm_cierreProceso' ORDER BY menu_id LIMIT 1;

    SELECT menu_padre_id, COALESCE(menu_orden, 0) INTO v_padre, v_orden
      FROM public.tb_menu
     WHERE menu_url IN ('/actaE.jsf', 'actaE.jsf') AND estado = TRUE AND menu_padre_id IS NOT NULL
     ORDER BY menu_id
     LIMIT 1;

    IF v_cierre IS NULL OR v_padre IS NULL THEN
        RAISE NOTICE 'Menú de cierre o de acta de escrutinio no encontrado: no se mueve nada.';
        RETURN;
    END IF;

    -- Ya está en su sitio.
    IF EXISTS (SELECT 1 FROM public.tb_menu
                WHERE menu_id = v_cierre AND menu_padre_id = v_padre AND menu_orden = v_orden + 1) THEN
        RETURN;
    END IF;

    -- Hace sitio sin alterar el orden de los demás.
    UPDATE public.tb_menu
       SET menu_orden = menu_orden + 1
     WHERE menu_padre_id = v_padre AND menu_orden > v_orden AND menu_id <> v_cierre;

    UPDATE public.tb_menu
       SET menu_padre_id = v_padre, menu_orden = v_orden + 1, f_actualiza = NOW(), u_actualiza = 'flyway'
     WHERE menu_id = v_cierre;

    -- Una página solo es accesible si el rol también tiene su grupo (PaginasMenu.conectados): quien ya
    -- entraba al cierre conserva el acceso.
    PERFORM setval(pg_get_serial_sequence('public.tb_menu_rol', 'mero_id'),
                   GREATEST((SELECT COALESCE(MAX(mero_id), 1) FROM public.tb_menu_rol), 1), TRUE);
    INSERT INTO public.tb_menu_rol (rol_id, menu_id, estado, f_crea, u_crea)
    SELECT DISTINCT mr.rol_id, v_padre, TRUE, NOW(), 'flyway'
      FROM public.tb_menu_rol mr
     WHERE mr.menu_id = v_cierre AND mr.estado = TRUE
       AND NOT EXISTS (SELECT 1 FROM public.tb_menu_rol g
                        WHERE g.rol_id = mr.rol_id AND g.menu_id = v_padre AND g.estado = TRUE);
END $$;
