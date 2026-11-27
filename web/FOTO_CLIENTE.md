# Foto del registro del cliente

`POST /api/clientes/me/foto`, multipart `archivo` (JPG/PNG, hasta 5 MiB) y
`solicitudId` (UUID). Requiere `Authorization: Bearer <ID token Firebase>`.
El UID se obtiene exclusivamente del token; no se recibe una ruta ni un UID de
destino del teléfono. No acepta el JWT de taxistas ni la sesión del panel web.

Respuesta confirmada:

```json
{"usuarioId":"uid-del-token","solicitudId":"123e4567-e89b-12d3-a456-426614174000","url":"https://res.cloudinary.com/demo/image/upload/v1/foto.jpg"}
```

El registro Android crea primero el perfil `usuarios/{uid}` como `CLIENTE`
activo, con `registroCompleto:false` y `solicitudRegistroFoto` igual al UUID
persistente de esa imagen. Deben existir nombres, apellidos, tipo/número de
documento, nacimiento ISO, email, teléfono y dirección válidos. Los tipos de
documento son `DNI`, `PASAPORTE` y `CARNET_EXTRANJERIA`. No se exige mayoría de edad.

El servidor valida el perfil antes de subir y dentro de la transacción final.
La imagen se guarda en Cloudinary bajo `clientes/{hash-del-uid}/...`, sin usar
documento, teléfono, correo ni nombre del cliente en el identificador. La misma
transacción asocia `fotoUrl`, marca `registroCompleto:true` y actualiza
`actualizadoEn`, conservando los demás campos del perfil.

`subidasFotosClientes` guarda metadatos de la operación firmados con la clave
privada existente del servidor. El reintento conserva UUID y bytes; no duplica
el recurso ni vuelve a modificar el perfil confirmado. Cambiar la imagen con
el mismo UUID o usar un UUID ajeno al registro se rechaza con 409. Este endpoint
completa el registro; no reemplaza posteriormente la foto de otro usuario ni
ofrece edición de avatar de perfiles ya completados con una solicitud nueva.

Las claves Cloudinary y Firebase Admin permanecen en el entorno privado ya
configurado del backend. No hay cambios de reglas de Firestore ni migración de
MySQL. Las pruebas automatizadas usan imágenes y datos sintéticos.
