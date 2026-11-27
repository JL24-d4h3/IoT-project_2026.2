# Fotos de habitaciones

`POST /api/hoteles/{hotelId}/habitaciones/{habitacionId}/fotos`

- Cabecera `Authorization: Bearer ID_TOKEN_FIREBASE` del administrador.
- Multipart: `solicitudId` UUID y `archivo`, JPEG/PNG real de hasta 5 MiB y
  25 megapíxeles, con cada lado de hasta 10000 píxeles.
- La habitación debe estar guardada antes de subir las fotos. Su `id` y `hotelId`
  deben coincidir con el destino dentro de `hoteles/{hotelId}.habitaciones`.
- Se admiten hasta **4 fotos por habitación**. Este límite no consume las 12 fotos
  de la galería general del hotel.

```json
{
  "hotelId": "HOTEL_ID",
  "habitacionId": "HABITACION_ID",
  "solicitudId": "123e4567-e89b-12d3-a456-426614174000",
  "url": "https://res.cloudinary.com/CLOUD/image/upload/RECURSO.jpg",
  "fotos": ["https://res.cloudinary.com/CLOUD/image/upload/RECURSO.jpg"]
}
```

El servidor usa las credenciales Cloudinary ya configuradas; Android nunca recibe
su clave privada. Verifica Firebase ID token (con revocación y cuenta habilitada)
y el perfil Firestore `ADMIN_HOTEL`, `activo: true`, `hotelId` asignado y
`hoteles/{hotelId}.administradorId` igual al UID. Repite la comprobación dentro de
la transacción final, junto con la existencia de la habitación y el límite de
fotos. Conserva los demás campos y habitaciones del hotel.

Las operaciones técnicas están en `subidasFotosHabitacion` y llevan firma HMAC de
servidor, incluyendo hotel, habitación, UID, solicitud, hash de imagen y URL. Un
UUID con otros bytes se rechaza. Un mismo UUID en habitaciones diferentes produce
operaciones y recursos diferentes. El recurso Cloudinary es determinista y usa
`overwrite=false`; un reintento mantiene sus bytes y UUID, recuperando el resultado
sin duplicar la foto. Una foto retirada después no vuelve a asociarse al reintentar.

Códigos: `400` datos/imagen inválidos; `401` token ausente o inválido; `403` perfil o
asignación incompatible; `409` habitación ausente, máximo cuatro, solicitud
conflictiva o foto retirada; `503` proveedor o confirmación no disponibles.

No se modifican reglas Firestore ni tablas MySQL. Quitar una asociación no elimina
el recurso Cloudinary automáticamente, igual que en [fotos del hotel](FOTOS_HOTEL.md).
