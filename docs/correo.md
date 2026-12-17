# Correo del sistema

El TEC envía sus correos con la sesión `java:jboss/mail/Rpm` de WildFly. El servidor, la cuenta y la clave se
configuran ahí: el código no contiene ninguna clave. Sin esta sesión el sistema funciona, pero no sale ningún correo.

## 1. Cambiar la clave de la cuenta

La clave anterior estuvo escrita en `SendEmail.java` y sigue en el historial de Git. Cámbiela en el proveedor de
correo antes de configurar la nueva.

## 2. Entregar la clave a WildFly

Defina la variable de entorno `TEC_MAIL_PASSWORD` para el servicio de WildFly, con acceso solo para el
administrador del servidor, y reinícielo. No la escriba en el repositorio ni en los comandos.

## 3. Crear la sesión

En `jboss-cli --connect`, reemplazando `SERVIDOR` y `CUENTA`:

```
/socket-binding-group=standard-sockets/remote-destination-outbound-socket-binding=mail-rpm:add(host=SERVIDOR, port=587)
/subsystem=mail/mail-session=rpm:add(jndi-name="java:jboss/mail/Rpm", from="CUENTA")
/subsystem=mail/mail-session=rpm/server=smtp:add(outbound-socket-binding-ref=mail-rpm, username="CUENTA", password="${env.TEC_MAIL_PASSWORD:}", tls=true)
reload
```

Con el puerto 465 use `ssl=true` en lugar de `tls=true`.

Si la sesión ya existe (por ejemplo, en producción), agregue la cuenta y la clave a su servidor `smtp`:

```
/subsystem=mail/mail-session=NOMBRE/server=smtp:write-attribute(name=username, value="CUENTA")
/subsystem=mail/mail-session=NOMBRE/server=smtp:write-attribute(name=password, value="${env.TEC_MAIL_PASSWORD:}")
reload
```

## 4. Certificado

El sistema ya no acepta cualquier certificado. Si el log muestra `PKIX path building failed`, importe la autoridad
certificadora del servidor de correo en el almacén de confianza de la JVM. No use `mail.smtp.ssl.trust=*`.

## 5. Comprobar

En **Usuarios**, pulse «Enviar enlace para definir la contraseña» en un usuario de prueba. Si el correo no sale, se
abre un cuadro con el enlace y el motivo queda en `server.log` (`SendEmail`).
