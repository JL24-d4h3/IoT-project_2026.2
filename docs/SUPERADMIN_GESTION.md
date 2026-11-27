# Gestión del superadministrador

## Buscar usuarios, hoteles y conductores

Cada directorio tiene un buscador que se combina con sus filtros existentes.
La búsqueda acepta varias palabras e ignora diferencias de mayúsculas y tildes.
Se conserva al volver de una ficha o girar el dispositivo y se limpia al cambiar de cuenta.

- Usuarios: nombres, apellidos, correo, teléfono e identificador, junto al filtro de rol.
- Hoteles: nombre, ciudad, distrito, dirección, administrador e identificador, junto al filtro de publicación.
- Conductores: nombre, correo, teléfono, placa e identificador, junto al filtro de aprobación.

Si no hay coincidencias, el buscador sigue disponible para corregir o borrar la consulta.
La búsqueda se aplica a los datos ya consultados; escribir no envía una solicitud por cada letra.

## Registrar un administrador de hotel

En **Inicio → Registrar administrador de hotel**, completar nombres, apellidos, correo,
contraseña y confirmación. El teléfono es opcional. La contraseña admite entre 8 y 128
caracteres y no puede estar compuesta solo por espacios.

Android llama a `POST /api/admin/administradores-hoteles` con el ID token Firebase de la
sesión del superadministrador. El servidor crea la cuenta en Firebase Authentication
y el perfil `usuarios/{uid}` con rol `ADMIN_HOTEL`, sin cambiar la sesión del teléfono.
Después se asigna la cuenta desde **Hoteles → ficha del hotel → Asignar administrador**.

Un correo que ya pertenece a otra cuenta no se convierte automáticamente en administrador.
Un reintento con los mismos datos conserva el identificador de la solicitud y completa el
alta anterior sin duplicarla. Las contraseñas no se guardan en Firestore, preferencias ni
estado de la pantalla. La configuración del servidor se describe en
[Firebase Admin](../web/FIREBASE_ADMIN.md).

## Reporte por hotel

Cada ficha consulta únicamente las reservas de su `hotelId` y muestra cantidades totales
y por estado. La agrupación por día, mes o año usa la fecha de entrada.

Los importes suman las reservas confirmadas, activas y finalizadas, con sus servicios y
cargos contratados. Las pendientes y canceladas cuentan en el resumen, pero no suman ventas.
El importe representa lo contratado; no equivale a cobros registrados. **Actualizar reporte**
vuelve a consultar Firestore; sus errores no impiden asignar un administrador o publicar el hotel.

## Información del conductor

Al tocar la tarjeta del conductor se abre una ficha consultada en la API administrativa:
foto, nombre, correo, teléfono, documento enmascarado, placa, foto del vehículo, valoración
y estados de aprobación y cuenta. Los botones para aprobar o activar/desactivar conservan
sus acciones independientes. La navegación solo transporta el ID del conductor.
