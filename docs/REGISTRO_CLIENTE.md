# Registro completo de clientes

El formulario de registro manual solicita nombres, apellidos, tipo y número de
documento, fecha de nacimiento, correo electrónico, teléfono, domicilio y una
fotografía del dispositivo. Conserva contraseña y confirmación para crear la
cuenta en Firebase Authentication.

El selector ofrece DNI, Pasaporte y Carné de extranjería. En Firestore se guardan
los valores `DNI`, `PASAPORTE` y `CARNET_EXTRANJERIA`. La fecha se elige en un
calendario, no admite fechas futuras y se guarda en formato `yyyy-MM-dd`. El
teléfono y el domicilio son obligatorios.

Los datos viven en `usuarios/{uid}`:

- `nombres`, `apellidos`, `tipoDocumento`, `numeroDocumento`, `fechaNacimiento`.
- `email`, `telefono`, `direccion`, `fotoUrl`.
- `rol: CLIENTE`, `activo: true` y las fechas de creación/actualización.

La foto se selecciona con el Photo Picker de Android. La aplicación prepara la
imagen y la envía al endpoint autenticado `POST /api/clientes/me/foto`, usando un
ID token de Firebase. La clave privada de Cloudinary permanece en el servidor;
Android guarda la URL HTTPS confirmada, no el archivo ni una clave de Cloudinary
en el perfil.

El alta primero crea la identidad y un perfil con `registroCompleto: false` y
`solicitudRegistroFoto`. Al confirmar la foto, el servidor guarda su URL y marca
`registroCompleto: true` en la misma transacción. Un perfil explícitamente
pendiente no obtiene una sesión normal en la aplicación. El registro vuelve al
acceso cuando termina.

Si se corta la conexión, el usuario puede reintentar con el mismo correo y
contraseña. La aplicación comprueba esa contraseña y continúa el mismo UID
pendiente; no crea otra cuenta ni sobrescribe perfiles ya completos o de otro
rol. La misma foto conserva su UUID y sus bytes preparados para confirmar una
respuesta perdida. Elegir otra foto durante un registro pendiente genera una
solicitud nueva.

La contraseña no se persiste en el estado de la pantalla. La foto seleccionada,
su identificador y la fecha sobreviven a la recreación del formulario. No se
modifican ni publican reglas de Firestore. Los perfiles anteriores que no tengan
el marcador de registro pendiente conservan su acceso existente.
