# Fotos del hotel desde Android

`POST /api/hoteles/{hotelId}/fotos` recibe multipart con `archivo` (JPEG o PNG real,
hasta 5 MiB y 25 megapíxeles) y `solicitudId` (UUID). Android debe conservar el UUID
y los mismos bytes al reintentar una imagen cuyo resultado no pudo confirmar.

La petición lleva el ID token Firebase en `Authorization: Bearer ...`. No utiliza
el JWT del taxista ni la sesión del panel web. El servidor verifica el token,
incluidos revocación y usuario deshabilitado; comprueba que `usuarios/{uid}` tenga
`rol: ADMIN_HOTEL`, `activo: true`, el `hotelId` solicitado y que el hotel tenga ese
UID como `administradorId`. Repite esa comprobación dentro de la transacción final.

La imagen se sube desde el servidor con las variables Cloudinary existentes:
`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY` y `CLOUDINARY_API_SECRET`. La clave
privada no se envía a Android, no se devuelve un preset sin firma y el cliente no
elige el `public_id`. Este endpoint usa Cloudinary aun cuando el almacenamiento
de fotos del sistema web de taxistas se configure como local.

El identificador del recurso incorpora el hotel, el UUID y SHA-256 de la imagen.
Se utiliza `overwrite=false`; repetir la petición conserva el mismo recurso. El
servidor valida el ID, tipo, dimensiones y URL HTTPS devueltos por Cloudinary.
La operación técnica en `subidasFotosHotel` lleva una firma HMAC del servidor;
no se confía en que las reglas de Firestore impidan cambiar sus campos.

Solo después de confirmar Cloudinary se añade la URL a `hoteles/{hotelId}.fotos`
en una transacción, sin duplicados y con un máximo de 12 fotos. La respuesta es:

```json
{
  "hotelId": "ID_DEL_HOTEL",
  "solicitudId": "123e4567-e89b-12d3-a456-426614174000",
  "url": "https://res.cloudinary.com/CLOUD/image/upload/RECURSO.jpg",
  "fotos": ["https://res.cloudinary.com/CLOUD/image/upload/RECURSO.jpg"]
}
```

Los códigos principales son `400` para una imagen/UUID inválidos, `401` para un
token inválido o ausente, `403` para rol/asignación incompatibles, `409` para el
límite de fotos o un UUID reutilizado con otra imagen y `503` si el resultado del
proveedor no pudo confirmarse. No repetir automáticamente una escritura incierta
con un UUID nuevo: conservar la solicitud permite recuperar el resultado.

Quitar una foto del hotel mantiene el comportamiento anterior de asociación y
mínimo de fotos; no borra automáticamente recursos de Cloudinary. Tampoco se borra
un recurso cuando una respuesta se pierde o cambia la asignación. Un reintento de
una subida ya completada y retirada después responde `409`, sin restaurarla.

Las cuentas existentes y sus fotos no se modifican al iniciar el servidor. No se
necesitan cambios de esquema MySQL ni nuevas reglas Firestore para esta función.

## Fotos de cada habitación

Contrato y ejemplo completo: [FOTOS_HABITACION.md](FOTOS_HABITACION.md).

`POST /api/hoteles/{hotelId}/habitaciones/{habitacionId}/fotos` usa el mismo token
Firebase y los campos multipart `archivo` y `solicitudId`. La habitación debe
estar guardada en el arreglo `hoteles/{hotelId}.habitaciones`. Se admiten como
máximo **4 fotos por habitación**, independientemente de las 12 del hotel.

La respuesta contiene `hotelId`, `habitacionId`, `solicitudId`, `url` y `fotos`.
La transacción final vuelve a comprobar la asignación, que la habitación siga
existiendo y el límite actual. Solo modifica sus fotos; conserva las demás
habitaciones y sus campos. La operación firmada se guarda en
`subidasFotosHabitacion`, ligada al administrador, hotel, habitación, UUID y bytes.
Los recursos tienen un identificador diferente para cada habitación. Reintentar
con los mismos datos recupera el resultado sin duplicar fotos; cambiar la imagen
o retirar posteriormente la foto provoca `409`. Las condiciones de tamaño,
Cloudinary, reintento y eliminación son las mismas que para las fotos del hotel.
