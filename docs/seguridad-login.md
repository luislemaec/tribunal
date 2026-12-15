# Seguridad del ingreso (login)

Auditoría del 2026-12-15, tras un intento de SQL Injection y otro de acceso con `admin`, ambos rechazados.
El ingreso no era inyectable: las consultas de Elytron y de TEC usan parámetros. Se corrigió lo demás.

## Reglas vigentes

Paquete `security/acceso/`, compartido por el login web y `POST /api/v1/auth/login`:

| Regla | Valor |
|---|---|
| Formato del usuario | Letras, números y `. _ @ + -`, hasta 100 caracteres. Se valida antes de Elytron y al crear o editar usuarios |
| Clave enviada | Hasta 256 caracteres |
| Mismo usuario y misma IP | Cada 5 fallos: espera de 1, 5 y luego 15 minutos |
| Mismo usuario, todas las IP | 30 fallos en 15 minutos |
| Misma IP, todos los usuarios | 100 fallos en 15 minutos (IPv6 se agrupa por /64) |
| Recuperación de clave | 5 por usuario y 30 por IP cada 15 minutos; la respuesta no cambia |

- Solo cuentan los fallos. Un error técnico no cuenta y muestra «El ingreso no está disponible».
- Los contadores están en memoria: se reinician con WildFly y no se comparten entre nodos.
- El QR conserva sus propios límites (`LimiteIntentosQr`).
- `/j_security_check` responde 404 (`WEB-INF/undertow-handlers.conf`): TEC ingresa con `request.login(...)`.
- `tb_access_auditory.access_session` guarda el SHA-256 de la sesión. Las filas anteriores conservan el valor antiguo.

## Log de seguridad

Categoría `tec.seguridad`:

```text
2026-12-15 10:15:30,123 WARN evento=LOGIN resultado=RECHAZADO causa=CREDENCIALES canal=WEB ip=203.0.113.7 usuario=06******67
2026-12-15 10:20:11,456 WARN evento=ABUSO_IP resultado=LIMITADO causa=INTENTOS canal=WEB ip=203.0.113.7 usuario=-
```

No contiene claves, tokens ni sesiones. El usuario va enmascarado; el nombre del intento fallido sigue en la
bitácora (`tec.procesos`) para el Administrador.

## Instalación en el servidor (manual, en este orden)

1. **Antes de desplegar**, contar cuentas activas que quedarían fuera del formato (solo lectura; debe dar 0):

   ```sql
   SELECT count(*) FROM public.tb_usuario
   WHERE estado AND usu_nombre !~ '^[[:alnum:]._@+-]{1,100}$';
   ```

2. Desplegar el WAR y comprobar que `https://tribunal.conpociiech.org/j_security_check` responde 404.
3. Comprobar que 8080 solo escucha en `127.0.0.1` (`ss -ltnp | grep 8080`). Si está abierto a Internet, la IP
   se puede falsificar con `X-Forwarded-For` y **no se debe activar Fail2ban**.
4. Ejecutar `log-seguridad.cli` con `jboss-cli.sh --connect --file=...`.
5. Combinar en Nginx los cambios de `tribunal.nginx.conf`; luego `nginx -t` y recargar.
6. Instalar Fail2ban (0.10 o superior), copiar `deployment/fail2ban/`, ajustar `logpath` e `ignoreip` y probar:
   `fail2ban-regex /ruta/tec-seguridad.log /etc/fail2ban/filter.d/tec-seguridad.conf`.
7. Cambiar a `enabled = true` y recargar Fail2ban. Para liberar una IP: `fail2ban-client set tec-seguridad unbanip IP`.
8. Opcional: `realm-solo-activos.cli`, para que Elytron tampoco reconozca usuarios o roles inactivos.

## IP compartidas

TEC informa `ABUSO_IP` solo si la IP sumó 100 fallos en 15 minutos, probó 10 o más usuarios distintos (o con
formato imposible) y no tuvo ningún ingreso correcto en las últimas 12 horas. Un recinto donde alguien ya ingresó
no llega a Fail2ban; como máximo espera dentro de TEC. Si hay IP fijas conocidas, agregarlas a `ignoreip`.
