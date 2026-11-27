# Subir fotografías del hotel desde el dispositivo

En **Administrador de hotel → Datos del hotel → Fotografías**, pulsar
**Seleccionar fotos del dispositivo**. El selector Android concede acceso únicamente
a las imágenes elegidas; no se pide permiso para toda la biblioteca ni se exige pegar URLs.
Se pueden agregar hasta completar el máximo de 12 fotografías del hotel.

La subida comienza al confirmar la selección y muestra el progreso de cada imagen.
Android prepara un JPEG de hasta 2048 píxeles por lado y 5 MiB, corrige la orientación
y convierte transparencias a fondo blanco. Los originales declarados de más de 30 MiB
se rechazan. La preparación y la red se ejecutan fuera del hilo de la interfaz.

El backend valida la sesión Firebase, el perfil activo y la asignación del hotel.
Sube a Cloudinary con las credenciales del servidor y guarda la URL HTTPS en
`hoteles/{hotelId}.fotos`. El cliente vuelve a leer el hotel del servidor y comprueba
la asociación antes de mostrar éxito. Las fotos quedan disponibles en la galería
del hotel y en su ficha pública cuando el hotel está publicado.

## Resultados parciales y reintentos

Las imágenes se envían de una en una. Si falla una, se conservan las ya confirmadas
y se muestran las pendientes. **Reintentar fotos pendientes** conserva el UUID y los
mismos bytes de cada imagen; no vuelve a crear las fotos ya confirmadas.

**Actualizar fotos del hotel** permite comprobar un resultado incierto. **Descartar
pendientes y actualizar** elimina la cola local pendiente, pero no elimina fotos
que el servidor ya haya asociado. La cola conserva sus datos al recrear la pantalla
y no continúa enviándose automáticamente tras restaurar un proceso interrumpido.
Cambiar de cuenta o de asignación invalida las respuestas anteriores.

El JPEG preparado se mantiene temporalmente en la caché privada para poder reintentar
con los mismos bytes. Se elimina al confirmar la foto y se libera el permiso persistido
cuando existe. Android puede eliminar archivos de caché; si ya no se puede leer la
imagen pendiente, será necesario seleccionarla otra vez. También se limpian archivos
de preparación antiguos al realizar una nueva subida.

La acción anterior de quitar una foto conserva el mínimo de cuatro y quita su asociación
al hotel; no elimina automáticamente el recurso de Cloudinary. Las claves de Cloudinary
no se incluyen en Android. El endpoint y sus pruebas se describen en
[web/FOTOS_HOTEL.md](../web/FOTOS_HOTEL.md).
