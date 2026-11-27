# Firebase Admin: aprobacion de taxistas y cancelacion del cliente

Android ya envia el ID token del usuario Firebase a la API. El servidor verifica
la firma, el proyecto, la expiracion, la revocacion y si la cuenta esta deshabilitada.
Para aprobar taxistas, exige ademas que su UID figure en la lista privada del servidor.
El rol que Android o Firestore muestre no sustituye esta autorizacion.

## Credencial del servidor

En el proyecto Firebase usado por Android, abrir **Configuracion del proyecto >
Cuentas de servicio > Firebase Admin SDK > Generar nueva clave privada**.
Guardar el JSON fuera del repositorio, del APK y del directorio publico de la web.
El archivo `google-services.json` de Android no sirve para Firebase Admin.

Si se utiliza una cuenta de servicio dedicada, este servidor solo necesita
consultar usuarios para comprobar revocacion y cuentas deshabilitadas. El rol
**Firebase Authentication Viewer** (`roles/firebaseauth.viewer`) incluye
`firebaseauth.users.get`; no hace falta conceder escritura en Firestore.
La aprobacion de taxistas modifica MySQL, no Firebase Authentication.

Fuentes oficiales: [configurar Admin SDK](https://firebase.google.com/docs/admin/setup),
[verificar ID tokens](https://firebase.google.com/docs/auth/admin/verify-id-tokens),
[comprobar revocacion](https://firebase.google.com/docs/auth/admin/manage-sessions),
[permisos Firebase Authentication](https://docs.cloud.google.com/iam/docs/roles-permissions/firebaseauth).

## Variables privadas

Definir en el entorno del proceso Java o en el `.env` local (valores de ejemplo):

```properties
FIREBASE_PROJECT_ID=ID_DEL_PROYECTO
FIREBASE_SUPERADMIN_UIDS=UID_DEL_SUPERADMIN
GOOGLE_APPLICATION_CREDENTIALS=/ruta/privada/firebase-admin.json
```

`FIREBASE_PROJECT_ID` es el identificador del proyecto, no su numero ni su nombre
visible. El UID se obtiene en **Authentication > Users** del usuario que entra como
superadministrador en Android; no usar el correo. Varios UID se separan con comas.
Los clientes no se anaden a esta lista.

En Windows usar una ruta absoluta con barras normales para el archivo de
propiedades, por ejemplo `C:/credenciales/firebase-admin.json`. En Linux usar una
ruta absoluta legible por el usuario del servicio. El servidor lee explicitamente
esta propiedad Spring, por lo que funciona tambien desde `.env`, sin depender de
que dicho archivo modifique las variables del sistema operativo. Si se proporciona
un JSON de cuenta de servicio, su `project_id` debe coincidir con el configurado.
Una ruta incorrecta no cae silenciosamente a otras credenciales.

Si no se define la ruta, se utiliza Application Default Credentials del entorno.
No colocar el contenido JSON, su clave privada ni un ID token en `.env`, URLs,
capturas, logs o codigo. En EC2 guardar el archivo en un directorio privado y dar
lectura solo al usuario/grupo del proceso Java. Reiniciar el backend al cambiar
estas variables o el archivo.

## Comprobar el flujo

1. Arrancar el backend con las variables configuradas y HTTPS publico.
2. Instalar Android con `taxistas.api.baseUrl` apuntando a esa URL y el mismo
   proyecto Firebase. Iniciar sesion con el UID autorizado.
3. En **Superadministrador > Taxistas**, recargar la lista y aprobar una cuenta
   pendiente. Android usa `GET /api/admin/taxistas` y
   `PUT /api/admin/taxistas/{id}/habilitacion` con `{"habilitado":true}`.
4. La cuenta debe mostrar `HABILITADO`. La aprobacion y la cuenta activa son
   estados independientes: aprobar no reactiva una cuenta suspendida.
5. Desactivar/reactivar usa `PUT /api/admin/taxistas/{id}/cuenta` con
   `{"activa":false}` o `true`. No se puede desactivar ni retirar la habilitacion
   mientras exista un viaje en curso.

Las respuestas administrativas no incluyen contrasenas, hashes ni documentos
completos. La sesion web y el JWT de taxista no autorizan estos endpoints.

## Cancelacion de la solicitud

El cliente envia `PUT /api/servicios/{id}/cancelar`, sin cuerpo, con su ID token
Firebase en `Authorization: Bearer ...`. El UID verificado debe coincidir con
`clienteId` de la solicitud. Una solicitud antigua sin `clienteId` no se puede
cancelar atribuyendosela a quien conozca su ID.

Solo se cancela `SOLICITADO`, antes de asignar taxista. La respuesta es el detalle
con estado `CANCELADO`, sin el codigo QR. Repetir por el mismo propietario devuelve
el mismo resultado. Cancelar y aceptar comparten bloqueo de fila: si el taxista
acepta primero, la cancelacion responde `409` y conserva el viaje asignado. Los
pendientes solo consultan `SOLICITADO`, por lo que un viaje cancelado deja de
ofrecerse. `CANCELADO` es terminal y no se puede valorar ni finalizar por QR.
La fecha de cierre se conserva en `fechaFinalizacion` tambien para la cancelacion.

El esquema existente usa `VARCHAR(20)` para `estado`: no se necesita alterar
tablas para este nuevo valor. Hay que desplegar el backend actualizado antes de
utilizar la funcion Android.

## Diagnostico

| HTTP | Interpretacion |
| --- | --- |
| `401` | Falta el Bearer, no es un ID token Firebase valido, expiro, se revoco o la cuenta esta deshabilitada. Volver a iniciar sesion. |
| `403` | UID fuera de la lista administrativa, o cliente intentando cancelar una solicitud ajena. |
| `409` | El estado del recurso impide la operacion, por ejemplo taxi ya asignado. Recargar antes de actuar. |
| `503` | Falta proyecto/lista de UID/credencial, el JSON no coincide con el proyecto, no hay permisos para consultar usuarios o Firebase no esta accesible. Revisar configuracion del servidor. |

La web y la API de taxistas pueden arrancar sin Firebase Admin; esos flujos no
demuestran que la configuracion Firebase funcione. Las pruebas automatizadas usan
cuentas y claves sinteticas o mocks, sin conectarse a un proyecto real.

### Verificacion real de solo lectura en el servidor

Con las tres variables exportadas en el proceso y el JAR actualizado, se puede
comprobar la credencial, los permisos IAM y los UID autorizados sin arrancar Spring,
MySQL ni el servidor HTTP:

```bash
java -Dloader.main=com.taxi.gestion.security.VerificarFirebaseAdminCli \
  -cp application.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

El empaquetado ZIP de Spring Boot incluye `PropertiesLauncher`; `java -jar` sigue
arrancando la web normalmente. Este CLI exige la ruta privada absoluta y usa la
misma carga y validacion de proyecto que la API. Consulta `getUser` para cada UID,
sin escribir datos. Solo imprime un resumen; no incluye correos, UID, tokens ni
detalles de excepciones. No recibe credenciales como argumentos y no carga `.env`
automaticamente: el proceso que lo lanza debe suministrar las variables.

Codigos de salida: `0` credencial/IAM y cuentas activas comprobados; `2`
configuracion incompleta/invalida; `3` credencial o permisos IAM rechazados; `4`
algun UID inexistente o deshabilitado; `5` fallo de consulta/proveedor. Esto no
sustituye probar una peticion desde Android con su ID token real.

## Valoraciones

El cliente puede enviar una puntuacion de 1 a 5 despues de `FINALIZADO`, vinculada
al `servicioId` y taxista que realizo el viaje. Se persiste en MySQL y se actualizan
el promedio y el contador. Repetir la misma puntuacion para el mismo servicio
devuelve la valoracion guardada sin volver a sumarla; cambiar la puntuacion
responde `409`. Esto permite recuperar un POST confirmado si Android se cierra
antes de guardar su confirmacion local.

El contrato publico previo de valoraciones y creacion/consulta de viajes se
conserva; no se convierte en autenticacion Firebase por configurar Admin. La nueva
cancelacion si exige el ID token del propietario.

## Registrar administradores de hotel

`POST /api/admin/administradores-hoteles` exige el mismo ID token y UID autorizado
que las demas operaciones administrativas. Recibe `solicitudId` (UUID), `nombres`,
`apellidos`, `email`, `telefono` opcional y `contrasena` de 8 a 128 caracteres. Crea
una cuenta Firebase Authentication y `usuarios/{uid}` con rol `ADMIN_HOTEL`, activo
y sin hotel asignado. El superadministrador conserva su sesion. La respuesta
incluye el UID, datos de perfil, rol y estado; nunca devuelve la contrasena.

El UID es `adminhotel_` seguido del UUID sin guiones. La coleccion tecnica
`altasAdministradores` conserva la solicitud por actor y sus datos no secretos;
no guarda contrasenas ni sus hashes. La reserva lleva una firma del servidor
vinculada al UID, actor y datos. El endpoint no confia en que las reglas de
Firestore protejan esta coleccion: valida la firma antes de usar la reserva.
La clave `app.jwt.secret` del servidor debe conservarse para reanudar solicitudes
pendientes; rotarla invalida esas firmas.

Authentication nace deshabilitado. El servidor vincula la operacion mediante
custom claims tecnicos, confirma el perfil, habilita el acceso y marca el alta
terminada. Los claims tecnicos no conceden privilegios de superadministrador.
Una interrupcion se recupera enviando el mismo UUID y datos. Si Authentication
ya creo la cuenta, repetir no cambia su contrasena. No se borra una cuenta ante
una respuesta incierta. Otro actor/datos o un correo ya registrado responden
`409`; no se promueven clientes existentes a administradores.

La marca final de Authentication impide que reescribir `altaCompleta` en
Firestore haga reactivar una cuenta suspendida despues. Un reintento sobre un
alta ya terminada no modifica su perfil ni su estado. Una cuenta creada puede
asignarse posteriormente desde la ficha de un hotel.

La cuenta de servicio necesita `firebaseauth.users.get`, `firebaseauth.users.create`,
`firebaseauth.users.update`, `datastore.entities.get`, `datastore.entities.create`
y `datastore.entities.update`. El rol de solo lectura Authentication Viewer
no basta para registrar cuentas. No hacen falta permisos de borrado ni cambios
de reglas Firestore para este endpoint servidor.

Comprobar permisos sin crear datos ni modificar IAM:

```bash
java -Dloader.main=com.taxi.gestion.security.VerificarPermisosAltaCli \
  -cp application.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

Este CLI llama a
[`projects.testIamPermissions`](https://docs.cloud.google.com/resource-manager/reference/rest/v1/projects/testIamPermissions)
con las credenciales del entorno. Devuelve `0` si encuentra los seis permisos,
`3` si faltan, y `2` si no puede confirmar la consulta. Solo imprime un resumen
y los nombres de permisos faltantes; no imprime tokens ni datos de cuentas.
La comprobacion de permisos no sustituye verificar posteriormente un registro
real solicitado por el operador desde Android.
