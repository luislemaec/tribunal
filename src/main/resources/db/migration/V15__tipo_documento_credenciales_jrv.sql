-- Tipo documental de las credenciales oficiales de los miembros de la JRV (reportesMesa.xhtml,
-- ReporteMesaService.generarCredencialesJrv). Un PDF por mesa y proceso, con versiones.
-- Solo agrega el catalogo; no modifica datos existentes. Idempotente.
INSERT INTO tec.tipo_documentos (estado, f_crea, u_crea, tipdoc_nombre)
SELECT TRUE, NOW(), 'flyway', 'CREDENCIALES JRV DE MESA'
WHERE NOT EXISTS (
    SELECT 1 FROM tec.tipo_documentos
    WHERE UPPER(tipdoc_nombre) = 'CREDENCIALES JRV DE MESA'
);
