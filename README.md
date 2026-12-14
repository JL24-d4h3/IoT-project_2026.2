# Estadía — aplicación Android

Aplicación de reservas de hoteles con perfiles de cliente, administrador de
hotel, superadministrador y conductor. Proyecto Android en Java con Firebase
Authentication y Cloud Firestore.

## Configuración local

1. Abrir el proyecto en Android Studio y configurar el SDK solicitado por Gradle.
2. Descargar el archivo de configuración de la aplicación Android desde el
   proyecto Firebase correspondiente y guardarlo en `app/google-services.json`.
   Este archivo es local, está ignorado por Git y es necesario para compilar.
3. Sincronizar Gradle y ejecutar la aplicación. Usar un JDK compatible con la
   versión del Android Gradle Plugin, por ejemplo el incluido con Android Studio.

La aplicación instala desde **Android 13 (API 33)**. Para un teléfono físico,
`10.0.2.2` no existe: configura `taxistas.api.baseUrl` con la IP de tu equipo en
la misma Wi-Fi o con el dominio HTTPS del backend, y vuelve a compilar. Para
cargar hoteles de demostración con descripciones y fotos, sigue
[`tools/firebase/seed/README.md`](tools/firebase/seed/README.md).

No subir claves, cuentas de servicio, archivos de firma ni configuraciones
personales. `tools/firebase/perfiles-ejemplo.json` contiene únicamente datos
ficticios para documentar la estructura de los perfiles.

## Código y verificación

- `app/src/main/`: código y recursos de la aplicación.
- `app/src/test/` y `app/src/androidTest/`: pruebas unitarias y de interfaz.
- `web/`: página y API Spring Boot de taxistas, con sus pruebas y esquema MySQL.
- `tools/`: utilidades de desarrollo y pruebas locales de Firebase.
- `docs/`: requisitos y documentación técnica.

Las pruebas Android con Firebase local se describen en
[`ANDROID_TESTS.md`](tools/firebase/rules-tests/ANDROID_TESTS.md).
Usar proyectos de demostración y emuladores para las pruebas de integración.

La conexión con el backend web de taxistas en localhost se configura siguiendo
[`API_TAXISTAS_LOCAL.md`](docs/API_TAXISTAS_LOCAL.md).
La clave local de Google Maps y el seguimiento GPS se configuran en
[`MAPAS_UBICACION.md`](docs/MAPAS_UBICACION.md).
El selector de ubicación para crear o editar hoteles se describe en
[`UBICACION_HOTEL.md`](docs/UBICACION_HOTEL.md).
Las imágenes del hotel se seleccionan desde el dispositivo y se suben a Cloudinary
mediante la API autenticada: [`FOTOS_HOTEL.md`](docs/FOTOS_HOTEL.md).
Cada habitación admite hasta cuatro imágenes del dispositivo:
[`FOTOS_HABITACION.md`](docs/FOTOS_HABITACION.md).
Las valoraciones de clientes se vinculan con la reserva y el hotel:
[`RESENAS_HOTELES.md`](docs/RESENAS_HOTELES.md).
La generación del QR y el escaneo para cerrar un traslado se describen en
[`QR_TAXI.md`](docs/QR_TAXI.md).

La aprobación y activación de taxistas desde el superadministrador requiere la
configuración del backend descrita en [`ADMIN_TAXISTAS.md`](docs/ADMIN_TAXISTAS.md).
Las credenciales del servidor y la cancelación autenticada se describen en
[`FIREBASE_ADMIN.md`](web/FIREBASE_ADMIN.md).
Los buscadores, el registro de administradores, las fichas de conductores y los reportes
por hotel se describen en [`SUPERADMIN_GESTION.md`](docs/SUPERADMIN_GESTION.md).

El acceso con Google se configura siguiendo [`ACCESO_GOOGLE.md`](docs/ACCESO_GOOGLE.md).
El formulario de registro completo y su foto en Cloudinary se describen en
[`REGISTRO_CLIENTE.md`](docs/REGISTRO_CLIENTE.md).
