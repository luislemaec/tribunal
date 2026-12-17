# Ensayo completo del proceso electoral

Recorre un proceso entero, desde convocar hasta cerrar, sin tocar los datos reales. Marque cada casilla y anote en la
tabla final lo que no coincida con «Debe verse».

**Dónde:** solo en el equipo de desarrollo (`https://tribunal.local`). **Nunca en producción.**

**Participan:** una persona con rol Administrador, una con rol Tribunal, una con rol IglesiaAdmin y quien haga de
Presidente de Mesa. Una sola persona puede hacer todos los papeles, con una ventana privada del navegador por cuenta.

## 1. Preparar

El ensayo se hace sobre `tecdb`, después de guardar una copia intacta con el nombre `tecdb_real`. Al final se borra lo
ensayado y la copia vuelve a su lugar. Mientras dure, nadie debe registrar datos reales en este equipo.

- [ ] El WAR con la V24 está desplegado y el sistema abre sin errores.
- [ ] Nadie más usa el sistema de este equipo.
- [ ] WildFly está **detenido**. Cierre también pgAdmin: no se puede copiar una base con conexiones abiertas.

Vea quién es el dueño de la base y anótelo:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -c "SELECT datname, datdba::regrole AS propietario FROM pg_database WHERE datname = 'tecdb'"
```

Cree la copia intacta. Reemplace `DUEÑO` por el nombre anterior:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\createdb.exe" -U postgres -O DUEÑO -T tecdb tecdb_real
```

Guarde también los documentos, porque el ensayo genera PDF en la misma carpeta:

```powershell
Copy-Item "C:\var\app\tec\documentos" "C:\var\app\tec\documentos_real" -Recurse
```

- [ ] Existen la base `tecdb_real` y la carpeta `documentos_real`. **No siga si falta alguna.**
- [ ] WildFly está iniciado otra vez.

### Correos

- La base tiene correos de personas reales. Si este WildFly tiene configurada la sesión de correo
  ([correo.md](correo.md)), el ensayo **les enviaría mensajes**. Ensaye sin esa sesión: el sistema funciona igual y los
  enlaces de acceso se copian desde Usuarios.
- Donde el sistema pida un correo, escriba uno suyo de prueba.

### Horario del ensayo

La votación depende de la hora (Ecuador). Elija una hora de inicio **V** que le deje tiempo para terminar las partes 2
a 6, y un fin **F** una hora después. Por ejemplo, V = 15:00 y F = 16:00.

| Momento | Qué permite el sistema |
|---|---|
| Antes de V | Organizar todo. No se puede abrir ninguna mesa |
| De V a F | Abrir mesas y contar. Los votos preliminares siguen ocultos |
| Desde F | Ver votos preliminares y entrar con el QR del acta parcial (solo durante 6 horas) |

Si cambia el horario después de generar las actas parciales, vuelva a generarlas: su QR queda ligado a F.

### Tamaño

Bastan **3 mesas con electores**: una para el recorrido normal, una con un error que se devuelve y una que quedará «no
computada». No hace falta repartir todas las iglesias.

## 2. Configurar y convocar

Cuenta: Administrador. Pantalla: **Cronograma**.

- [ ] Proceso activo: **debe verse** «En preparación», con la lista «Para convocar el proceso».
- [ ] Entre a Padrón. **Debe verse** que falta convocar y el botón de asignar deshabilitado.
- [ ] Entre a Cierre del proceso (ADMIN, después de Acta Escrutinio). **Debe verse** «El cierre todavía no aplica».
- [ ] En Cronograma, cree la fase de **actualización de miembros**, vigente hoy.
- [ ] Cree la fase de **sufragio** de V a F.
- [ ] Cree las fases de inscripción de iglesias y de asignación de usuarios, vigentes hoy.
- [ ] En Recintos, compruebe que hay recintos con mesas. Si no, use «Copiar de otro proceso».
- [ ] En Autoridades, registre todos los cargos. Incluya a la persona que hará de Tribunal.
- [ ] Pulse **Convocar proceso** y cancele. **Debe verse** que nada cambia.
- [ ] Púlselo otra vez y confirme. **Debe verse** «En curso · Organización» en la cabecera.
- [ ] Pulse **Volver a preparación**, escriba un motivo y confirme. Después convoque de nuevo.

## 3. Miembros, listas y candidatos

- [ ] Como IglesiaAdmin, edite un miembro de su iglesia en Personas. **Debe** permitirlo.
- [ ] Como Administrador o Tribunal, cree **dos listas** en Candidatos y asigne todos sus cargos.
- [ ] Intente poner a la misma persona en dos cargos de una lista. **Debe** rechazarlo.
- [ ] Genere el **Acta de Inscripción** de una lista. **Debe** permitirlo solo con todos los cargos completos.
- [ ] Cargue un PDF cualquiera como acta firmada.

## 4. Padrón y juntas

Pantalla: **Padrón**.

- [ ] Asigne iglesias a las 3 mesas del ensayo.
- [ ] Abra la consulta pública del lugar de votación sin iniciar sesión. **Debe verse** que el padrón aún no está
      publicado.
- [ ] Pulse **Publicar preliminar**. **Debe** advertir si hay iglesias habilitadas sin mesa; en el ensayo es normal.
- [ ] Repita la consulta pública con un elector asignado. **Debe** mostrar su recinto y mesa.
- [ ] Como IglesiaAdmin, intente editar un miembro. **Debe** estar bloqueado.
- [ ] En Documentos por mesa, **debe verse** que el padrón de mesa espera al padrón definitivo.

Pantalla: **MJRV**.

- [ ] En cada mesa designe presidente, secretario, tesorero y vocal.
- [ ] Pulse **Completar junta** con su correo de prueba. Sin correo configurado, **debe** pedir que el enlace se entregue
      desde Usuarios.
- [ ] Reabra una junta con un motivo y vuelva a completarla.
- [ ] En Usuarios, copie el enlace del Presidente de una mesa, ábralo en una ventana privada y defina su contraseña.
- [ ] Abra el mismo enlace otra vez. **Debe** rechazarlo, porque es de un solo uso.

De nuevo en **Padrón**:

- [ ] Pulse **Declarar definitivo**. **Debe** impedir asignar y retirar iglesias desde ese momento.
- [ ] Pulse **Reabrir padrón** con un motivo, y después declárelo definitivo otra vez.

## 5. Documentos de mesa

Pantalla: **Documentos por mesa**, en las 3 mesas.

- [ ] Genere padrón, acta parcial, certificados y credenciales. Revise que los PDF abran y que las tildes se vean bien.
- [ ] Compruebe que el acta parcial lleva el código QR.
- [ ] Imprima las actas parciales o téngalas a mano en otra pantalla.

## 6. Antes de la hora de votación

- [ ] Como Presidente de Mesa, intente registrar la apertura antes de V. **Debe** indicar la fecha y hora desde la que se
      podrá.
- [ ] Como Tribunal, intente reabrir el padrón y **cancele**. Todavía es posible porque ninguna mesa se abrió.

## 7. Votación y escrutinio

Desde V. Pantalla: **Acta Escrutinio**, como Presidente de Mesa.

**Mesa 1, recorrido normal**

- [ ] **Registrar apertura**. **Debe verse** «En curso · Votación» en la cabecera.
- [ ] Como Tribunal, intente reabrir el padrón. **Debe** rechazarlo: una mesa ya inició.
- [ ] Ingrese votos por lista, blancos y nulos, y pulse **Guardar borrador**.
- [ ] Intente cerrar la mesa sin acta física. **Debe** impedirlo.
- [ ] Cargue una imagen como acta física y pulse **Cerrar mesa**.
- [ ] Como Tribunal, abra la pestaña Preliminares en Escrutinios. Antes de F **debe** mostrar el avance, no los votos.

**Mesa 2, con error**

- [ ] Registre un conteo equivocado, cargue el acta y cierre la mesa.
- [ ] Como Tribunal, use **Devolver al presidente** con un motivo.
- [ ] Como Presidente, corrija el conteo, cargue una nueva versión del acta y cierre otra vez.

**Mesa 3**

- [ ] Déjela sin abrir.

Desde F:

- [ ] Escanee con un teléfono el QR del acta parcial de la mesa 3. **Debe** entrar directo a esa mesa, sin contraseña. No
      registre nada. El teléfono debe poder abrir `https://tribunal.local`; si no puede, anótelo y siga.
- [ ] Escanee el mismo QR otra vez. **Debe** rechazarlo.
- [ ] Preliminares **debe** mostrar ahora los votos de las mesas 1 y 2.
- [ ] La consulta pública del lugar de votación **debe** aparecer cerrada (puede tardar un minuto).

## 8. Validación del Tribunal

- [ ] En Acta Escrutinio, valide la mesa 1 con **Validar como dato oficial**.
- [ ] En la pestaña Oficiales de Escrutinios, **debe** sumar solo la mesa 1.
- [ ] Use **Revertir validación** en la mesa 1 con un motivo. **Debe** dejar de sumar y reabrirse la mesa.
- [ ] Como Presidente, cargue una nueva versión del acta y ciérrela otra vez.
- [ ] Como Tribunal, valide las mesas 1 y 2.
- [ ] Compare a mano la suma de las dos mesas con Oficiales y con la página pública. **Deben** coincidir.

## 9. Cierre del proceso

Cuenta: Tribunal. Pantalla: **Cierre del proceso**.

- [ ] **Debe verse** «Siguiente paso: Mesas» y la mesa 3 pendiente.
- [ ] Entre también como Administrador. **Debe** poder consultar, sin botones para justificar ni cerrar.
- [ ] Justifique la mesa 3 como no computada. El paso Mesas **debe** quedar completo.
- [ ] Revise la lista que se proclamará y los dos firmantes.
- [ ] Pulse **Cerrar el proceso**. Compruebe el resumen del cuadro, escriba el motivo y una base reglamentaria de prueba,
      y confirme.
- [ ] Descargue las dos actas. Revise totales, mesa no computada, lista proclamada, electos, firmantes y base
      reglamentaria.
- [ ] Cargue un PDF cualquiera como cada acta firmada. **Debe verse** «Cierre completo».
- [ ] Intente cambiar un candidato, el padrón y una mesa. **Debe** estar todo en solo lectura.
- [ ] La página pública **debe** mostrar resultados finales, lista proclamada, electos y la mesa no computada.
- [ ] Pulse **Reabrir el proceso** con un motivo. Las actas del cierre **deben** darse de baja.
- [ ] Cierre de nuevo.

**Empate (opcional).** Con el proceso reabierto, revierta la validación de la mesa 2 y corrija los votos para que las dos
listas sumen lo mismo en total. Al validarla, **debe** impedir el cierre hasta que el Tribunal registre cómo lo resolvió.

## 10. Siguiente proceso

- [ ] En Cronograma, cree otro proceso de prueba y actívelo. **Debe** nacer «En preparación», sin listas, recintos ni
      autoridades.
- [ ] En Cierre del proceso, consulte el que acaba de cerrar en «Procesos anteriores cerrados». **Debe** conservar listas,
      candidatos y votos.

## 11. Volver a los datos reales

Este paso **borra todo lo ensayado** y no se puede deshacer. Guarde antes las capturas y los PDF que quiera conservar.

- [ ] WildFly está **detenido** y pgAdmin cerrado.
- [ ] Compruebe que la copia existe. **Deben** aparecer las dos bases:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -c "SELECT datname FROM pg_database WHERE datname IN ('tecdb', 'tecdb_real')"
```

Aparte la base ensayada, sin borrarla todavía:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -c "ALTER DATABASE tecdb RENAME TO tecdb_ensayo"
```

Devuelva la copia intacta a su nombre:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -c "ALTER DATABASE tecdb_real RENAME TO tecdb"
```

Haga lo mismo con los documentos:

```powershell
Rename-Item "C:\var\app\tec\documentos" "documentos_ensayo"
```

```powershell
Rename-Item "C:\var\app\tec\documentos_real" "documentos"
```

- [ ] Inicie WildFly y entre. **Debe verse** el proceso activo como estaba antes del ensayo, sin las listas de prueba.
- [ ] Solo después de comprobarlo, borre la base y los documentos del ensayo. Contienen datos personales reales:

```powershell
& "C:\Program Files\PostgreSQL\17\bin\dropdb.exe" -U postgres tecdb_ensayo
```

```powershell
Remove-Item "C:\var\app\tec\documentos_ensayo" -Recurse
```

- [ ] Borre también las copias impresas y descargadas de padrones, actas y certificados.

## Registro de observaciones

| Parte | Cuenta | Qué hice | Qué esperaba | Qué pasó | Hora |
|---|---|---|---|---|---|
| | | | | | |

Con la hora se encuentra la causa en `server.log`. No copie en la tabla cédulas, contraseñas ni enlaces de acceso.
