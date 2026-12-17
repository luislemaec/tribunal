# Agents.md

Guia rapida para agentes que trabajen en este proyecto.

## Proyecto

- Nombre Maven: `tribunal`
- Modulo/aplicacion: Tribunal Electoral System (`TEC` en `web.xml`)
- Grupo Maven: `ec.com.antenasur.tec`
- Version: `1.0.1`
- Empaquetado: `war`
- Plataforma: Java 17, Jakarta EE 10, WildFly 39, JSF/Jakarta Faces 4, PrimeFaces 15, JPA/Hibernate 6
- Persistencia: JTA datasource `java:jboss/datasources/TribunalDS`
- Seguridad: FORM login con Elytron/WildFly mediante `request.login(...)`
- Security domain del deployment: `TribunalSecurityDomain`
- Password hashing: BCrypt (`at.favre.lib:bcrypt`) con costo 12, compatible con Elytron/modular crypt
- Configuracion de documentos: propiedad JVM `-Drpm.files.path=/var/app/tec/documentos` en `standalone.conf`

## Estructura Raiz

```text
tec/
|-- Agents.md
|-- pom.xml
|-- db_tribunal.backup
|-- docs/
+-- src/
    |-- main/
    |   |-- java/
    |   |-- resources/
    |   +-- webapp/
    +-- test/
        +-- resources/
```

Notas:

- `target/` es salida generada por Maven; no asumir que existe antes de compilar.
- No hay `src/test/java` con pruebas activas en la estructura actual.
- `README.md` no existe actualmente en la raiz.

## Backend Java

Base de paquetes:

```text
src/main/java/ec/com/antenasur/
|-- audit/          Auditoria Hibernate Envers
|-- bean/           Beans de sesion y estado de UI
|-- blockviewer/    Componentes de soporte visual
|-- component/      Componentes JSF personalizados
|-- controller/     Controladores JSF/CDI por pantalla
|-- converter/      Convertidores JSF
|-- dto/            Objetos de transferencia hacia UI
|-- enums/          Enumeraciones de dominio
|-- exception/      Excepciones de negocio
|-- facade/         Acceso a datos JPA
|   +-- tec/        Facades del modulo electoral
|-- itext/          Generacion de reportes PDF/XLSX
|-- model/          Entidades JPA
|   |-- generic/    Infraestructura generica JPA
|   +-- tec/        Entidades del modulo electoral
|-- report/         Controladores/plantillas de reportes
|-- service/        Servicios EJB/CDI de negocio
|   +-- tec/        Servicios del modulo electoral
+-- util/           Utilidades JSF, filtros, correo, archivos, constantes
```

## Capas Principales

- `controller/`: coordina eventos JSF, validaciones de pantalla, navegacion y llamadas a servicios.
- `service/`: concentra reglas de negocio y transacciones EJB/CDI.
- `facade/`: consultas JPA y persistencia directa.
- `model/`: entidades JPA, varias auditables mediante infraestructura generica/Envers.
- `dto/`: datos planos para vistas; preferir DTOs sobre entidades completas en JSF/sesion.
- `bean/`: estado conversacional o de sesion, especialmente `LoginBean`.
- `util/`: utilidades transversales; evitar agregar aqui reglas de negocio nuevas.

## Nucleo Electoral

El sistema esta migrado funcionalmente para usar `ProcesoElectoral` como eje del modulo electoral. Evitar volver a introducir logica basada solo en `Periodo` cuando se trate de padron, JRV, actas o escrutinios.

Entidades/tablas centrales:

- `ProcesoElectoral` / `tec.proceso_electoral`: proceso activo y contexto electoral.
- `Padron` / `tec.padron`: relaciona `igpe_id`, `mesa_id` y `proce_id`; la unicidad funcional es persona-iglesia por proceso.
- `MiembroJRV` / `tec.miembros_jrv`: designacion de miembros de Junta Receptora del Voto por `igpe_id`, `mesa_id`, `proce_id` y `cargo_id`.
- `EscrutinioCabecera` / `tec.escrutinio_cabecera`: estado normalizado de apertura, conteo y cierre de mesa por `mesa_id` y `proce_id`.
- `Escrutinio` / detalle de votos: totales por categoria de voto, mesa y proceso.

Reglas importantes:

- Consultas de padron por mesa deben filtrar tambien por `proce_id`; no usar solo `mesa_id`, porque existen datos historicos de procesos anteriores.
- La asignacion al padron solo debe considerar `IglesiaPersona.habilitadoPadron = true`.
- Una iglesia asignada a una mesa dentro de un proceso no debe aparecer como disponible para otra mesa del mismo proceso.
- JRV debe validar que la persona designada pertenezca al padron de la mesa y del proceso seleccionado. Excepcion: Administrador o Tribunal pueden designar por cedula a una persona habilitada en el padron del proceso en otra mesa, con aceptacion expresa (`MiembroJRVService.designarMiembroOtraMesa`): queda marcada `miem_otra_mesa` (V14), en la bitacora `DESIGNA_JRV_OTRA_MESA` y sigue votando en su mesa (no se toca el padron).
- La mesa del Presidente de Mesa en `actaE.xhtml` se resuelve primero desde `miembros_jrv` por `personaId + proce_id + cargo PRESIDENTE`; `mesa.responsable` queda como compatibilidad.
- Completar una JRV exige el correo del Presidente, crea o reutiliza su usuario (cuenta nueva: enlace de un solo uso, ver `NotificadorAcceso`), guarda el correo, asigna el rol `SITEC-Presidente-mesa` y le envia su acceso por correo (`NOTIFICA_PRESIDENTE_MESA` en la bitacora; un fallo del correo no deshace la junta).

## Seguridad y Login

Archivos relevantes:

```text
src/main/webapp/login.xhtml
src/main/webapp/WEB-INF/web.xml
src/main/webapp/WEB-INF/jboss-web.xml
src/main/java/ec/com/antenasur/controller/LoginController.java
src/main/java/ec/com/antenasur/bean/LoginBean.java
src/main/java/ec/com/antenasur/service/PasswordService.java
src/main/java/ec/com/antenasur/service/UsuarioService.java
src/main/java/ec/com/antenasur/util/LoginFilter.java
```

Flujo esperado:

1. JSF envia credenciales desde `login.xhtml`.
2. `LoginController.login()` valida el formato (`FormatoUsuario`), pide permiso a `ControlIntentosLogin`, inicializa auditoria y llama a `request.login(...)`.
3. Elytron valida usuario/password contra `TribunalSecurityDomain`.
4. Solo si Elytron autentica, la app carga contexto con `UsuarioService.cargarContextoUsuarioAutenticado(...)`.
5. La sesion se prepara con usuario, roles, menu, timeout y auditoria de acceso.
6. Usuarios permanentes van a `dashboard.jsf` o `actaE.jsf` segun rol; usuarios no permanentes van a `cambioClave.jsf`.

Notas de seguridad:

- No validar password manualmente en controllers.
- No guardar passwords en texto plano.
- No usar SHA-1 ni utilidades legacy para contrasenas.
- No registrar passwords en logs, auditoria o mensajes.
- Ver `docs/seguridad-login.md`. Web y API comparten `security/acceso/ControlIntentosLogin` (solo cuenta fallos, por usuario+IP). Todo intento admitido termina en `exito`, `fallo` o `anular`.
- Eventos de ingreso solo con `RegistroSeguridad` (categoria `tec.seguridad`). Nunca escribir en el log el usuario tal como llega: usar `RegistroSeguridad.enmascarar`. Fail2ban lee ese formato.
- `AccessAuditory` guarda la huella SHA-256 de la sesion (`AccessService`), no su identificador.
- `/j_security_check` esta cerrado en `WEB-INF/undertow-handlers.conf`; no reabrirlo.
- No cargar `PersonaDTO` separado en sesion salvo necesidad demostrada; `UsuarioDTO` ya contiene datos planos utiles.
- Mantener `LoginBean.roles` porque varias vistas usan `loginBean.roles.contains(...)`.
- Si se agrega cambio/recuperacion de clave, usar `PasswordService.hashBcrypt(...)`.
- Si se cambia Elytron, verificar `standalone.xml`, `TribunalSecurityDomain`, `TribunalRealm` y `modular-crypt-mapper`.
- El rol `SITEC-Presidente-mesa` redirige a `actaE.jsf` y debe quedar limitado a la mesa asignada en JRV para el proceso activo.

## Webapp JSF

```text
src/main/webapp/
|-- index.html              Welcome file
|-- *.xhtml                 Pantallas JSF principales
|-- errors/                 Paginas de error
|-- WEB-INF/
|   |-- web.xml             Faces Servlet, FORM login, LoginFilter
|   |-- jboss-web.xml       Security domain del deployment
|   |-- faces-config.xml
|   |-- tribunal.taglib.xml
|   |-- template.xhtml      Layout base
|   |-- menu.xhtml          Menu de aplicacion
|   |-- toopbar.xhtml       Barra superior
|   |-- navegacion.xhtml    Navegacion/sesion
|   |-- globals.xhtml
|   |-- config.xhtml
|   |-- footer.xhtml
|   |-- right_panel.xhtml
|   +-- status.xhtml
+-- resources/
    |-- css/
    |-- demo/
    |-- ecuador-layout/
    |-- fonts/
    |-- img/
    |-- primeblocks/
    |-- primefaces-ecuador-*/
    +-- sass/
```

Mapeos JSF en `web.xml`:

- `/faces/*`
- `*.jsf`
- `*.faces`
- `*.xhtml`

Pantallas destacadas:

- `login.xhtml`: inicio de sesion.
- `cambioClave.xhtml`, `olvidoClave.xhtml`, `recuperaClaveCorrecto.xhtml`: claves y recuperacion.
- `dashboard.xhtml`, `perfil.xhtml`: entrada y perfil.
- `usuarios.xhtml`, `asignacionUsuarios.xhtml`: administracion de usuarios.
- `permisos.xhtml`, `roles.xhtml`, `menu.xhtml`: permisos y navegacion.
- `personas.xhtml`, `iglesias.xhtml`, `padron.xhtml`: gestion de personas/iglesias/padron.
- `procesos.xhtml`, `periodos.xhtml`, `cronograma.xhtml`: configuracion del proceso electoral.
- `recintos.xhtml`, `mesas.xhtml`, `mjrv.xhtml`: lugares y miembros JRV.
- `listas.xhtml`, `candidatos.xhtml`, `autoridades.xhtml`: postulaciones y autoridades.
- `actaE.xhtml`, `escrutinios.xhtml`, `consultar.xhtml`: flujo electoral y consulta.
- `catalogos.xhtml`, `plantillaCorreos.xhtml`: configuracion general.

## Recursos y Persistencia

```text
src/main/resources/
|-- META-INF/
|   +-- persistence.xml
|-- db/
|   +-- migration/
+-- ec/com/antenasur/resources/
    +-- messages_es.properties
```

`persistence.xml`:

```xml
<persistence-unit name="tribunalPU">
    <jta-data-source>java:jboss/datasources/TribunalDS</jta-data-source>
</persistence-unit>
```

Notas:

- `hibernate.hbm2ddl.auto` esta en `update`; para produccion preferir `validate` o `none` y aplicar cambios con scripts/versionado.
- `hibernate.jpa.compliance.query=false` conserva compatibilidad con queries heredadas de Hibernate 5, especialmente aliases en `JOIN FETCH`.
- Flyway es la fuente oficial de estructura y semillas en `src/main/resources/db/migration`.
- `V1__baseline_inicial.sql` genera el modelo completo para una base limpia; no ejecutarlo sobre una base existente.
- `V2__datos_iniciales.sql` contiene catalogos y datos operativos iniciales autorizados: geografia, personas, iglesias, usuarios BCrypt, proceso, cronograma, recintos, mesas, plantillas, menus y relaciones.
- V2 contiene datos personales y hashes BCrypt reales; tratar el repositorio y el WAR como artefactos sensibles y restringidos.
- No agregar claves en texto plano ni hashes distintos de BCrypt.
- Los archivos legacy `migraciones.sql` e `import.sql` fueron retirados para evitar doble fuente de verdad.
- Las migraciones legacy `@Startup` fueron retiradas; no ejecutar DDL/backfills desde beans al desplegar.
- El usuario runtime de `TribunalDS` requiere `USAGE` en schemas `public/tec`, DML en tablas y uso de secuencias. No conceder permisos a `PUBLIC`.
- Todos los textos visibles al usuario deben centralizarse en `messages_es.properties`.
- En `messages_es.properties`, usar caracteres especiales escapados en ASCII/Unicode (`\u00e1`, `\u00e9`, `\u00ed`, `\u00f3`, `\u00fa`, `\u00f1`, `\u00bf`, etc.).
- Las claves de configuracion antes tomadas de `rpm-catalogos.properties` se centralizan en `messages_es.properties` y/o propiedades JVM:
  - `rpm.files.path`
  - `rpm.server.pruebas`
  - `rpm.server.produccion`
  - `tec.actas.escrutinio.dir`
  - `rpm.actas.escrutinio.dir`
- `rpm-catalogos.properties` no debe tratarse como dependencia obligatoria de runtime.

## Documentos y Reportes

La ubicacion base de documentos se resuelve en `Constantes`:

1. Propiedad JVM `rpm.files.path`.
2. Clave `rpm.files.path` en `messages_es.properties`.
3. `jboss.server.data.dir/documentos`.
4. `java.io.tmpdir/tec/documentos`.

Con `-Drpm.files.path=/var/app/tec/documentos`:

- Actas de escrutinio PDF: `/var/app/tec/documentos/actas-escrutinio`.
- Listas/Excel de miembros: `/var/app/tec/documentos/listas-miembros`.

Notas:

- No usar rutas duras como `/opt/ACTASE` o `C:\ARCHIVOS\ACTASE`.
- Al guardar archivos, crear el directorio padre si no existe.
- `Documentos.doc_path` debe guardar la ruta real donde se escribio el archivo.
- Para PDF/XLSX revisar `itext/`, controladores involucrados y `DocumentoBean`/`DocumentoService`.
- Tipografia y colores PDF: solo via `itext/TipografiaPdf` (estilos por funcion: titulo 700, seccion/etiqueta/destacado 500, texto/valor/metadato 400; azul `#004385`). No crear `Font`/`BaseColor` sueltos ni registrar fuentes con `FontFactory`; las TTF viven en `src/main/resources/fonts`. Light 300 solo en la replica grafica de `PlantillaA4`.
- Plantilla A4: `PlantillaA4` la dibuja vectorial (fuente de diseno `docs/diseno/A4TEC.png`); los recursos graficos se crean una vez por documento, nunca por pagina ni por certificado.
- Certificados de votacion (`CertificadosVotacionPDF`): hoja de imprenta A3 horizontal exacta (420 x 297 mm, sin /Rotate), 5 x 5 = 25 certificados de 75 x 50 mm a tamano real, calles de 4 mm, margen minimo 10 mm, marcas de corte de 0,25 pt en el margen (sin linea punteada sobre el certificado) y doble cara volteando por el borde corto (reverso con columnas espejadas). Verificacion: `CertificadosVotacionPdfCheck`.
- El certificado de votacion no lleva QR; su codigo se imprime solo como Code 128 en el reverso.
- Los logos en reportes deben conservar proporcion y no distorsionarse.
- `ReportePFD.guardarDocumentosActasEObligatorio(...)` debe fallar si no existe contenido PDF o no se puede escribir el archivo.
- En `actaE.xhtml`, el cierre de mesa debe generar/guardar el PDF antes de marcar el escrutinio como `CERRADO`.
- Toda exportacion Excel con datos personales se registra en la bitacora como `EXPORTAR_REPORTE_EXCEL` con `ExportacionExcelRegistros.registrar(modulo, descripcion, registros, archivo)`, solo tras la descarga completada y con datos: Personas (miembros e inconsistencias), Personas eliminadas, Iglesias, Padron (mesa y general), Reporte de padron y Rep. Registros. Formato y limite de 255 en `specs/001-auditoria-exportaciones-excel/contracts/entrada-bitacora.md`; una exportacion nueva con datos personales debe seguir la misma regla.

## Pantallas Electorales Clave

`padron.xhtml`:

- Carga recintos bajo demanda; no cargar todo por defecto.
- Al cambiar canton/parroquia/recinto/mesa, liberar selecciones dependientes.
- El listado del padron debe respetar el proceso activo.
- El total de sufragantes de mesa sale de `tec.padron` filtrado por `mesa_id + proce_id + estado`.

`mjrv.xhtml`:

- Registra integrantes de JRV en `tec.miembros_jrv`.
- No permitir eliminar/modificar una junta completada salvo flujo autorizado.
- Mensajes deben salir por el growl global.
- La designacion de Presidente de Mesa habilita el usuario con rol `SITEC-Presidente-mesa`.
- La pestaña Mesas lista solo mesas del proceso: con padron (iglesias asignadas) o con miembros ya designados; se filtra en memoria con `consultarResumenMesas`, sin consultas extra.
- Una mesa sin empadronados que conserva miembros designados se muestra con el estado «Sin empadronados» (`ESTADO_SIN_PADRON`): no cuenta en el avance, no puede completarse (tambien lo valida `validarJuntaCompleta`) y solo admite retirar a sus miembros.
- Universo de mesas en los modulos siguientes: actaE y el selector de Escrutinios (`ResumenEscrutinioService.mesasDelProcesoActivo`) toman mesas con empadronados o con escrutinio. Documentos por mesa (tabla, avance, recintos y selector de mesa), Dashboard y App toman solo mesas con empadronados (`MesaFacade.listarResumenDocumentos`, `listarPorRecintoYProceso`, `RecintoFacade.listarPorProceso`); Documentos por mesa avisa cuantas mesas sin empadronados oculta (`contarMesasSinEmpadronados`, mismo conteo que Padron). `mesas.xhtml` (configuracion) sigue mostrando todas.
- Con la junta registrada como completa se ocultan el formulario de asignacion y las personas disponibles.
- Los contadores fuera de las tablas (iglesias asignadas, miembros designados) deben figurar en los `update` de cada accion; si no, quedan con el valor inicial.

`actaE.xhtml`:

- Restringe al Presidente de Mesa a su mesa asignada por JRV.
- El listado (Administrador/Tribunal) excluye las mesas con padron sin junta JRV completa y avisa cuantas son (`getMesasSinJuntaGerencial`, respeta canton y parroquia). Los filtros Canton y Parroquia se arman en memoria con las mesas listadas (`cargarCantonesDelListado`).
- Lector de codigo de barras (Administrador/Tribunal): el campo lee el folio del formulario de Acta Parcial impreso (`AP-PE..-R...-M...-V..`, Code 128) y abre el acta fisica de la mesa como el boton de su fila; si la mesa no esta cerrada abre su escrutinio con aviso. Resuelve el folio `ActaFisicaEscrutinioService.resolverFolioActaParcial` (normaliza el guion alterado por el lector y acepta versiones anteriores con advertencia). Solo mesas del listado; el campo se limpia tras cada lectura.
- Cuadre de papeletas (`EscrutinioService`): sufragantes - votos emitidos - papeletas restantes. El kit es un sobre fisico y el sistema no sabe cuantas papeletas trae: si no cuadra, el presidente NO registra nada (tutorial ya difundido), el conteo queda `CONTEO_REGISTRADO`, avanza al acta fisica y cierra; la observacion automatica (`N PAPELETAS SIN JUSTIFICAR` / `N PAPELETAS EXCEDENTES`) queda en `esca_obs_conteo`. El Tribunal, al validar (`validarResultadosFinalesDTO`, actaE y Documentos por mesa), debe elegir un motivo de `motivosCuadre` (kit con mas/menos papeletas, danadas o mojadas, llevadas por electores, extraviadas u Otro con detalle); se guarda como `N PAPELETAS FALTANTES|EXCEDENTES JUSTIFICADAS. Motivo: ...; Validó: ...` (Envers) y en bitacora `JUSTIFICA_CUADRE_PAPELETAS`. Sin motivo, una mesa con diferencia no se valida (la App de Tribunal recibe 409). El listado de Acta E muestra -N/+N papeletas con la observacion en tooltip. Version minima de la App: `GET /api/v1/publico/app/version` (propiedad `tec.app.android.version-minima`).
- Escrutinios (`escrutinios.xhtml`): Canton, Parroquia y Recinto solo ofrecen opciones con mesas empadronadas en el proceso activo (`TotalVotosController.cargarAlcanceProceso`), y el KPI de recintos tampoco cuenta los recintos sin ellas.
- El valor "Sufragantes asignados" se calcula desde el padron del proceso activo, no desde `Mesa.totalVotos`.
- Flujo esperado: apertura -> conteo/borrador -> generar PDF -> cerrar mesa.
- La apertura (web, App y servicio) solo se permite desde el inicio de la fase SUFRAGIO del cronograma (fecha y hora de Ecuador, `VentanaAccesoQr.instante`), sin limite posterior y para todos los roles; sin fase SUFRAGIO vigente se bloquea. Regla en `DisponibilidadDocumentoMesaService.motivoHorarioApertura`, evaluada despues de junta y padron; el motivo se muestra en actaE y en la App. Conteo, acta fisica y cierre tampoco avanzan antes de ese inicio (`validarHorarioEscrutinio`, en EscrutinioService y ActaFisicaEscrutinioService), aunque la mesa se haya abierto antes del control. Una apertura anticipada (ABIERTO sin conteo y fecha de apertura anterior al inicio) la anula Administrador o Tribunal desde actaE con motivo (`EscrutinioService.anularAperturaAnticipada`, vuelve a PENDIENTE, bitacora ANULA_APERTURA_ANTICIPADA). La migracion V16 anula automaticamente, con el mismo criterio y entrada en la bitacora (u_crea flyway), las aperturas anticipadas existentes; solo actua antes del inicio de la fase SUFRAGIO.
- Si una mesa ya esta cerrada, puede regenerarse el acta PDF sin modificar el conteo.
- La tarjeta de cierre debe mostrar "Mesa cerrada" cuando el estado sea `CERRADO`, no "Validacion pendiente".
- La pestaña Mesas lista solo las mesas del proceso activo: con padron o con escrutinio ya iniciado (cabecera del proceso). El resumen y el avance usan esa misma base, igual que escrutinios.xhtml.
- El resumen distingue mesas cerradas de mesas validadas (acta fisica VALIDADA, `ResumenEscrutinioService.mesasValidadas`).
- Elegir una mesa no escribe en la base: si no hay cabecera se muestra una PENDIENTE en memoria; la cabecera real la crea `abrirMesa` al registrar la apertura, despues de `validarApertura`. No volver a llamar `obtenerOCrearCabeceraDTO` al seleccionar una mesa sin cabecera.
- La etapa 5 se llama "Validacion": "Pendiente" mientras el acta fisica espera revision y "Dato oficial" una vez validada.

`escrutinios.xhtml`:

- Solo el proceso electoral activo y solo mesas cerradas con acta fisica VALIDADA (mismo criterio que el portal publico).
- El calculo vive en `ResumenEscrutinioService` (consultas agregadas sobre `tec.escrutinio`, `tec.escrutinio_cabecera` y `tec.padron`); no usar la vista `vw_total_escrutinios` ni `Mesa.totalVotos` / `Mesa.estadoTarea`, que no distinguen proceso.
- Empadronados salen del padron del proceso; sufragantes = listas + blancos + nulos de las actas validadas; participacion = sufragantes / empadronados de las mesas escrutadas.
- Blancos y nulos son informativos: el porcentaje de cada lista es sobre los votos validos.
- Filtros encadenados: al cambiar uno se limpian los inferiores; «Todos» vuelve al nivel superior.
- Dos pestañas con formulario y controlador propios (`WEB-INF/escrutinios/`): Preliminares (`ResultadosPreliminaresController`) y Oficiales (`TotalVotosController`). Las reglas anteriores son de Oficiales.
- Preliminares: solo Administrador y Tribunal (`ResultadosPreliminaresService`, `@RolesAllowed`, nunca sesion QR); solo lectura. Suman las mesas CERRADAS, validadas o no, con la cifra vigente de `tec.escrutinio`; las parciales (`ReglasFlujoEscrutinio.conteoGuardado`: conteo sin cerrar o REABIERTO) se cuentan aparte y solo suman con «Incluir registros parciales»; OBSERVADO y ANULADO no suman. El avance es siempre cerradas / mesas con padron.
- Preliminares: los votos no se leen ni se entregan antes del fin de la fase SUFRAGIO activa (hora de Ecuador); sin fase activa tampoco. Antes solo se ve el avance de mesas.
- Preliminares: `PreliminaresCacheService` comparte una lectura por mesa (dos consultas) durante 20 s; los filtros se calculan en memoria (`CalculoPreliminares`, sin contenedor). El sondeo es de 60 s, con `global="false"` para no prolongar la sesion inactiva.

`cierreProceso.xhtml` (cierre del proceso electoral, V17):

- El proceso activo puede quedar CERRADO (`proce_cerrado`): sigue siendo el proceso activo y de consulta (no se desactiva), pero todo lo que modifica sus datos queda en solo lectura.
- Regla unica de solo lectura: `ProcesoElectoralService.exigirAbierto()`. Se aplica con `@RequiereProcesoAbierto` + `ProcesoAbiertoInterceptor` (declarado con `@Interceptors` en el servicio) en los metodos que escriben de Escrutinio, ActaFisicaEscrutinio, MiembroJRV, GestionPadron, Padron, Mesa, Lista, Candidato, CategoriaVoto, EmisionAccesoQr y ActaInscripcion, y de forma explicita en la generacion del Acta Parcial (`ReporteMesaService`). Todo metodo nuevo que escriba datos del proceso debe llevar la anotacion; solo funciona en llamadas desde fuera del bean. La App y el QR quedan cubiertos porque pasan por esos servicios. En Documentos por mesa (`DisponibilidadDocumentoMesaService.soloLectura`) el padron de mesa, las credenciales JRV y el acta parcial solo se descargan; los certificados de votacion si se emiten despues del cierre, sin numero de padron cuando el padron impreso falta o no coincide con los datos. El cronograma del proceso cerrado tambien es de solo lectura (`CronogramaService` usa `exigirAbierto(proceso)`, segun el proceso de la fase y no el activo) y los resultados finales se publican sin depender de la fase SUFRAGIO. La ficha del proceso sigue editable (con el proceso cerrado no se sincronizan categorias y no se puede eliminar).
- `CierreProcesoService`: consultan Administrador y Tribunal; solo el Tribunal justifica mesas no computadas (`tec.mesa_no_computada`), resuelve el empate, cierra y reabre, con motivo y bitacora (`CIERRE_PROCESO`, `REAPERTURA_PROCESO`, `JUSTIFICA_MESA_NO_COMPUTADA`, `RETIRA_MESA_NO_COMPUTADA`, `RESUELVE_EMPATE_PROCESO`). Usa bloqueo pesimista del proceso.
- Reglas (`ReglasCierreProceso`, sin contenedor): mesa oficial = CERRADA con acta fisica VALIDADA; cada mesa no oficial debe estar justificada para cerrar; una mesa no computada no suma votos y sus electores siguen en el padron; sin votos oficiales no se cierra; se proclama la lista mas votada y, con empate en el primer lugar, el Tribunal registra cual de las empatadas y como lo resolvio.
- Al cerrar o reabrir, el controlador llama a `ResultadosPublicosCacheService.refrescarAhora()` (fuera de la transaccion del servicio). Con el proceso cerrado, `resultados.json` lleva `publication.final=true` y la pagina publica deja de actualizarse sola. `template.xhtml` muestra el aviso de proceso cerrado (`EstadoProcesoBean`, lee la cache, no la base).
- Consulta publica del lugar de votacion (`consultar.xhtml` y App): `ConsultaLugarVotacionService.cierreConsulta()` la cierra al fin de la fase SUFRAGIO o al cerrar el proceso, lo primero (cache de 60 s). La regla se aplica en el servicio; la pagina cerrada solo muestra el aviso, sin formulario ni desafio. Se reabre sola con el siguiente proceso.
- Actas del cierre (V18, `ActasCierreProcesoService` + `itext/ActasCierreProcesoPdf`): al cerrar se generan el acta de resultados finales (resumen, listas, mesas no computadas, por canton y por mesa) y el acta de proclamacion (lista proclamada, empate y resolucion, candidatos electos). Firman el presidente (cargo 3) y el secretario (cargo 5) del Tribunal del proceso (`tec.tribunal`); si falta alguno o hay mas de uno, el cierre se bloquea (`FIRMANTES_INCOMPLETOS`). La base reglamentaria la escribe el Tribunal al cerrar (`proce_base_reglamentaria`) y se imprime tal cual. Se guardan como `Documentos` (entidad = proceso, tipos `ACTA DE RESULTADOS FINALES` y `ACTA DE PROCLAMACION`) en `actas-cierre-proceso/`; si la generacion falla, el cierre se revierte. Al reabrir se dan de baja; el Tribunal puede volver a generarlas con el proceso cerrado (bitacora `GENERA_ACTAS_CIERRE`). Con el proceso cerrado, solo el Tribunal carga el escaneado firmado de cada acta (V19, tipos `... FIRMADA`, `CierreProcesoService.cargarActaFirmada`, bitacora `CARGA_ACTA_CIERRE_FIRMADA`): PDF de hasta 10 MB (`ValidadorPdfFirmado`, comun con el acta de inscripcion), enlazado por `doc_origen_id`; cargar otro reemplaza al anterior, y regenerar o reabrir da de baja tambien los firmados.
- Listas por proceso (V20): `tec.listas.proce_id` es el dueño de la lista y nunca cambia. Un proceso nuevo empieza sin listas; nombre y numero son unicos solo dentro del proceso. Listas y candidatos solo se modifican en el proceso activo y abierto (`ProcesoElectoralService.exigirEditable`). Toda consulta de listas debe filtrar por proceso (`ListaFacade.listarPorProceso`), no usar `findAll()`.
- V20 agrega el trigger `trg_proceso_cerrado`: la base rechaza INSERT/UPDATE/DELETE en listas, candidatos, categoria_voto, padron, miembros_jrv, escrutinio, escrutinio_cabecera y mesa_no_computada de un proceso con `proce_cerrado`, sea o no el activo. Es la ultima defensa; el mensaje al usuario lo da el servicio. Una migracion que deba corregir esos datos tiene que reabrir el proceso o deshabilitar el trigger.
- Recintos y mesas por proceso (V21): `tec.recintos.proce_id` y `tec.mesas.proce_id` son el proceso dueño y nunca cambian; la mesa y su recinto son siempre del mismo. Las pantallas y selectores usan los del proceso activo; toda consulta nueva de recintos o mesas debe filtrar por `procesoId`. Solo se modifican en el proceso activo y abierto (`exigirEditable`); padron, JRV, escrutinio y documentos rechazan una mesa de otro proceso (`Mesa.esDelProceso`).
- Un proceso nuevo empieza sin recintos ni mesas. `CopiaRecintosService` (recintos.xhtml, «Copiar de otro proceso», Administrador y Tribunal) copia nombre y parroquia del recinto y nombre de la mesa de otro proceso; nunca padron, JRV, responsable, votos ni documentos. No repite los que ya existen con el mismo nombre y parroquia, y deja una sola entrada de bitacora (`COPIA_RECINTOS_MESAS`). Despues sigue la conformacion del padron.
- V21 agrega `recintos` y `mesas` al trigger `trg_proceso_cerrado`.
- Estado del proceso electoral (V23, `proce_estado`, `EstadoProcesoService`, pantalla Cronograma): EN_PREPARACION y EN_CURSO; CERRADO se deriva de `proce_cerrado` y no se guarda. Todo proceso nuevo nace EN_PREPARACION: solo se configuran fechas, cronograma, autoridades, recintos y mesas; sus fases no habilitan nada (`CronogramaService`) y `@RequiereProcesoAbierto` rechaza el resto (salvo `enPreparacion = true`). Convocan Administrador y Tribunal cuando se cumplen todos los requisitos; se deshace con motivo solo sin datos electorales. El proceso activo no se desmarca: deja de serlo al activar otro, y solo si esta cerrado o en preparacion. Solo se elimina un proceso en preparacion, no activo y sin datos.
- Al cerrar, todas las cuentas pierden el rol `SITEC-Presidente-mesa` y las que no tienen otro rol quedan desactivadas (`UsuarioService.retirarRolPresidenteMesaATodos`); al reabrir lo recuperan los Presidentes de las juntas completadas del proceso (`restituirRolPresidenteMesa`). Lo registra la bitacora del cierre y de la reapertura. V25 hizo una limpieza unica de las cuentas que conservaban el rol de procesos ya cerrados (no toca a quien preside una mesa del proceso activo y abierto).
- El bloqueo de miembros de iglesias empadronadas (`IglesiaPersonaFacade.iglesiasEnPadronActivo`) solo rige con el proceso activo abierto: con el proceso cerrado, Administrador y Tribunal pueden corregir miembros hasta el proceso siguiente.
- Cierre del proceso (`cierreProceso.jsf`, menu «Cerrar proceso» en ADMIN despues de Acta Escrutinio, V24 y V26): recorrido de cinco pasos (`PasoCierreDTO`: mesas, resultados, firmantes, cierre, actas firmadas) que solo orienta; lo que impide cerrar lo decide `ReglasCierreProceso`.
- Etapa (`EtapaProceso`: organizacion, votacion, escrutinio, resultados): se calcula con la fase SUFRAGIO y las mesas cerradas, nunca se guarda; la muestra `EstadoProcesoBean` en todas las paginas.
- Estado del padron por proceso (V22, `proce_estado_padron`, `EstadoPadronService`, pantalla Padron): EN_ELABORACION, PRELIMINAR y DEFINITIVO, de uno en uno. Lo cambian Administrador y Tribunal; volver atras exige motivo y el definitivo solo se reabre si ninguna mesa salio de PENDIENTE. En elaboracion no hay consulta publica del lugar de votacion; desde el preliminar las iglesias ya no editan miembros (`CronogramaService.permiteEdicionPadron`); el definitivo bloquea toda escritura de `tec.padron` (servicio y trigger `trg_padron_definitivo`, salvo `sufrago`) y es requisito para padron de mesa, acta parcial, certificados y apertura de mesas.
- Todo cambio del padron de una mesa da de baja sus documentos ya emitidos (`GestionPadronFacade.darDeBajaDocumentosDelPadron`), y con ello el QR del acta.
- Autoridades del Tribunal por proceso (`tec.tribunal.proce_id`): un proceso nuevo empieza sin autoridades y nunca se copian. Mientras falten cargos (`TribunalService.contarCargosPendientes`) lo piden dashboard, cronograma y autoridades. Solo se modifican en el proceso activo (aunque este cerrado, para corregir un firmante y volver a generar actas); las de otros procesos son de consulta. Al completar el ultimo cargo, `TribunalService` retira el rol `SITEC-Tribunal` a las autoridades de otros procesos que no continuan (antes no, para no dejar el sistema sin Tribunal).
- Acceso inicial: toda cuenta nueva nace con una clave aleatoria que nadie conoce y recibe un enlace de un solo uso de 72 horas (`UsuarioService.emitirEnlaceInicial`, `NotificadorAcceso`). Nunca usar la cedula como clave ni enviar claves por correo. Si el correo falla, el enlace se entrega desde Usuarios.
- Correo: servidor, cuenta y clave viven en la sesion `java:jboss/mail/Rpm` de WildFly ([`docs/correo.md`](docs/correo.md)), nunca en el codigo. No volver a poner `mail.smtp.ssl.trust=*`.
- Copia fija de resultados (`tec.proceso_resultado_final`, `ResultadoFinalService`, `ResultadoFinalJson`): al cerrar se guarda en JSON con huella SHA-256 (listas, candidatos, votos y mesas con los nombres de ese momento). No se edita ni se borra (trigger); reabrir la deja no vigente. La consultan Administrador y Tribunal en «Procesos anteriores cerrados» de `cierreProceso.xhtml`; la pagina publica toma de ella la lista proclamada y los electos. No cambiar las claves del JSON.
- Si un proceso cerrado no tiene copia fija (cerrado antes de V20), `ProcesoElectoralService.guardarDesdeDTO` la guarda justo antes de que deje de ser el activo (`CierreProcesoService.conservarResultados`), sin tocar las actas. Si falla, no se activa el otro proceso.
- Con el proceso cerrado, `resultados.json` lleva `finalResults` (lista proclamada, candidatos electos y mesas no computadas con el motivo del catalogo, nunca el detalle interno); la cache lo arma con facades porque el refresco programado corre sin usuario.
- Resultados publicos de procesos anteriores: `ResultadosPublicosCacheService` guarda tambien los cerrados que ya no son el activo (`obtenerSnapshot(procesoId)`, `resultados.json?proceso=ID`). Portal y `resultados.xhtml` tienen selector; al entrar se muestra el activo o, si no tiene resultados ni fase SUFRAGIO programada, el ultimo cerrado (`procesoInicial`).

`reportePadron.xhtml`:

- Exporta Excel usando las utilidades existentes de `ReporteXLSX`.
- El reporte de padron por mesa tiene encabezado independiente con proceso, provincia, canton, parroquia, recinto y mesa.
- No repetir en columnas los datos que ya estan en la cabecera del reporte por mesa.

## Pruebas

```text
src/test/resources/
|-- arquillian.xml
|-- test-ds.xml
+-- META-INF/test-persistence.xml
```

- JUnit Jupiter esta declarado como dependencia de test.
- Surefire esta configurado con `<skip>true</skip>`, por lo que `mvn test` no ejecuta pruebas por defecto.
- Perfiles Arquillian disponibles: `arq-wildfly-managed` y `arq-wildfly-remote`.

## Build

Comandos utiles:

```bash
mvn -DskipTests compile
mvn clean package
mvn clean package wildfly:deploy
mvn wildfly:undeploy
```

Antes de finalizar cambios de codigo, ejecutar:

```bash
mvn -DskipTests compile
```

## Dependencias Clave

- Jakarta EE API `10.0.0` (`provided`)
- WildFly BOM `39.0.1.Final`
- WildFly Maven Plugin `5.1.3.Final`
- PrimeFaces `15.0.0` con classifier `jakarta`
- PrimeFaces Extensions `15.0.0` con classifier `jakarta`
- Hibernate Envers (`provided`)
- BCrypt `at.favre.lib:bcrypt:0.10.2`
- SLF4J API `2.0.16` (`provided`)
- Lombok `1.18.34`
- iText `5.5.13.4` / XMLWorker `5.5.13.3`
- Apache POI `5.3.0`
- Jakarta Mail API `2.1.3` (`provided`)
- Commons BeanUtils `1.9.4`
- Commons Lang `3.14.0`
- JUnit Jupiter `5.10.3` (`test`)

## Convenciones de Trabajo

- Mantener controllers delgados; mover reglas de negocio a `service/`.
- Mantener consultas JPA en `facade/`.
- Usar DTOs para vistas; no exponer entidades JPA completas en sesion.
- Evitar cargar objetos pesados en `LoginBean`.
- Preservar `request.login(...)` como autoridad de autenticacion.
- Preservar auditoria de acceso con `AccessAuditory`/`AccessService` cuando se modifique login/logout.
- Mantener `listaPermisos` en sesion cuando se altere menu/navegacion.
- Respetar los prefijos/propiedades de roles usados por `JsfUtil.getProperty("roles.sitec", true)` y `roles.mnemonic`.
- Al agregar una pantalla JSF, revisar permisos/menu y rutas permitidas, no solo el `.xhtml`.
- Si se cambian reportes, revisar tanto `itext/` como controladores `report/` y recursos usados por el PDF/XLSX.
- Evitar cambios amplios en temas PrimeFaces generados (`primefaces-ecuador-*`) salvo que el objetivo sea theming.
- En entidades JPA, preferir nombres explicitos de foreign keys con `@ForeignKey(name = "...")`.
- Para nuevas relaciones `@ManyToOne`, revisar `nullable`, `fetch`, indices y nombres de constraints.
- Para JSF/PrimeFaces, respetar `id`, `process`, `update`, `action`, `actionListener`, `rendered`, `disabled` y validaciones existentes.
- Usar el componente global de mensajes (`WEB-INF/globals.xhtml`) y evitar duplicar growls locales salvo necesidad justificada.
- Al cambiar seleccion multiple en PrimeFaces, actualizar explicitamente botones/resumenes afectados mediante AJAX.
- En interfaces institucionales, mantener diseno sobrio, claro y consistente; no saturar formularios ni tablas.

## Acceso QR de Acta Parcial

- Ver `docs/acceso-qr-acta-parcial.md` para estado real y pendientes de seguridad.
- `V4__credenciales_qr_acta_parcial.sql` agrega credenciales/concesiones/auditoria; no modificar migraciones anteriores.
- `security/qr`, `AccesoQrActaFacade` y servicios `*AccesoQrService` contienen el nucleo local.
- `V5__canje_qr_elytron.sql` agrega el puente BCrypt efimero y la vista JDBC sin cambiar claves de usuarios.
- Endpoint `/acceso-acta`: QR HTTPS con consulta token opaco; GET redirige a fragmento temporal sin consumir, POST automatico/CSRF sin clic, limitador y sesion de 15 minutos. Proteger logs del proxy antes de habilitar. Una vista previa que ejecute JavaScript puede consumir el QR.
- Acta Parcial exige QR y configuracion habilitada; no generar documentos silenciosamente sin QR. PDF valida una pagina y firmas Presidente/Secretario.
- Credenciales JRV (`TipoDocumentoMesa.CREDENCIALES_JRV`, tipo documental V15): un PDF por mesa desde reportesMesa (submenu Miembros de JRV), CR80 54x85.6 mm, 9 por A4 a doble cara (`CredencialesJrvPDF`). Exige junta completa (4 dignidades) y rol revisor (Administrador/Tribunal), como los certificados. Datos solo de `miembros_jrv` del proceso y mesa; folio `CJ-PE{proceso}-M{mesa}-{PRE|SEC|TES|VOC}-V{version}` en Code 128 (sin cedula). Fondo vectorial `FondoCredencialJrv` (redibujo del diseno oficial con colores de los logos, simetria 180, sangrado 2 mm; separacion 8 mm y marcas de corte) con logos y textos fijos en Form XObject y datos dinamicos aparte, fuera de las esquinas decorativas; verificacion: `CredencialesJrvPdfCheck`.
- Por decision del Tribunal el QR NO se imprime en el PDF (`ReportePFD.QR_VISIBLE_ACTA_PARCIAL = false`): la emision y sus validaciones siguen activas, pero el acceso por QR desde el papel no esta disponible; el Presidente ingresa con su usuario.
- ReporteMesaService coordina PDF, registro, emision y revocacion en la transaccion documental.
- Elytron conserva el principal `TECQR:username`; el realm consulta el username real. Exigir roles `TEC-QR` y `SITEC-Presidente-mesa`.
- AlcanceSesionQrService y el interceptor de Escrutinio validan mesa/proceso/detalles y deniegan comandos no autorizados.
- WildFly usa default-missing-method-permissions-deny-access=true: DeclareRoles no autoriza invocaciones.
- Solo contexto() es PermitAll en AlcanceSesionQrService: consulta sin HTTP/QR devuelve null, no concede permisos. Las guardas operativas usan RolesAllowed electoral.
- No convertir una identidad TEC-QR/TECQR: sin concesion HTTP en acceso normal: debe fallar cerrado.
- No publicar el resultado de CanjeAccesoQrService: es una concesion interna, NO una identidad autenticada.
- No llenar LoginBean para simular autenticacion ni registrar un proveedor JASPI global sin preservar FORM.
- Conservar tokens originales solo durante emision/canje; BD guarda hashes. Nunca registrar tokens/URLs completas.
- Pruebas focalizadas: `mvn -Pqr-tests test`. Compilacion: `mvn -DskipTests compile`.
- Deshabilitado por defecto. Instalar `docs/deployment/instalar-qr-elytron.cli`, validar FORM/proxy y luego activar `tec.qr.enabled`.
- Pendiente aceptacion integrada WildFly/PostgreSQL/HTTPS; las pruebas unitarias no sustituyen el despliegue real.

## Archivos Sensibles

- `pom.xml`: versiones Java/WildFly/PrimeFaces y dependencias.
- `src/main/resources/META-INF/persistence.xml`: datasource JTA y comportamiento Hibernate.
- `src/main/webapp/WEB-INF/web.xml`: filtros, Faces Servlet, FORM login, session timeout y errores.
- `src/main/webapp/WEB-INF/jboss-web.xml`: security domain.
- `src/main/java/ec/com/antenasur/controller/LoginController.java`: flujo de autenticacion.
- `src/main/java/ec/com/antenasur/bean/LoginBean.java`: estado de sesion/logout.
- `src/main/java/ec/com/antenasur/service/PasswordService.java`: hashing/verificacion BCrypt.
- `src/main/java/ec/com/antenasur/util/LoginFilter.java`: control transversal de acceso.
- `src/main/java/ec/com/antenasur/service/UsuarioService.java`: carga de contexto autenticado.
- `src/main/java/ec/com/antenasur/util/Constantes.java`: rutas centralizadas, roles y propiedades de configuracion.
- `src/main/java/ec/com/antenasur/controller/PadronController.java`: asignacion de iglesias/personas al padron por proceso.
- `src/main/java/ec/com/antenasur/controller/JrvController.java`: designacion de JRV y habilitacion de Presidente de Mesa.
- `src/main/java/ec/com/antenasur/controller/ActaEController.java`: apertura, conteo, cierre y generacion de acta PDF.
- `src/main/java/ec/com/antenasur/service/tec/EscrutinioService.java`: reglas de estado de escrutinio.
- `src/main/java/ec/com/antenasur/itext/ReportePFD.java`: generacion y guardado obligatorio de PDF.
- `src/main/java/ec/com/antenasur/itext/ReporteXLSX.java`: reportes Excel institucionales.
- `src/main/resources/ec/com/antenasur/resources/messages_es.properties`: textos visibles y configuracion centralizada.
- `src/main/resources/db/migration/V1__baseline_inicial.sql`: baseline estructural de base nueva.
- `src/main/resources/db/migration/V2__datos_iniciales.sql`: datos iniciales versionados.
- `db_tribunal.backup`: respaldo de BD; no modificar ni reemplazar sin indicacion explicita.
