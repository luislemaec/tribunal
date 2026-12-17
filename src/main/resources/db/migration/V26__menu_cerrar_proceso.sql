-- El menú «Cierre del proceso» pasa a llamarse «Cerrar proceso». Solo cambia el nombre visible: la
-- página, el lugar en el menú y los roles con acceso quedan igual. Idempotente.
UPDATE public.tb_menu
   SET menu_nombre = 'Cerrar proceso', f_actualiza = NOW(), u_actualiza = 'flyway'
 WHERE componente_id = 'm_cierreProceso' AND menu_nombre IS DISTINCT FROM 'Cerrar proceso';
