# Fotografías de habitaciones

En **Administrador de hotel → Habitaciones**, abre una habitación o crea una.
En una habitación nueva, completa sus datos y pulsa **Crear habitación**. La
misma hoja permanece abierta y habilita el selector de imágenes del dispositivo.
Selecciona hasta completar **4 fotos por habitación**. No hace falta escribir URLs.

Las imágenes se preparan en el dispositivo (orientación, tamaño y compresión),
se envían de una en una al backend y se guardan en Cloudinary. El backend asocia
las URLs a `hoteles/{hotelId}.habitaciones[].fotos` mediante una transacción que
conserva los demás campos y habitaciones. Android vuelve a leer Firestore desde
el servidor antes de confirmar el resultado.

La hoja muestra el progreso y permite reintentar una subida parcial conservando
su identificador y los mismos bytes. Descartar pendientes no elimina fotos ya
guardadas. Guardar datos de una habitación conserva sus fotos actuales. El
selector usa acceso a las imágenes elegidas, sin pedir acceso general a la galería.

El cliente puede recorrer las fotos en la tarjeta de cada habitación. La ficha
del hotel utiliza una galería independiente para sus propias fotografías.

El endpoint requiere un ID token Firebase, un administrador activo asignado al
hotel y una habitación que ya exista. El límite de cuatro se comprueba también
en el servidor al confirmar la escritura. El secreto de Cloudinary permanece en
el backend. No se modifican ni publican reglas de Firestore.

Contrato del servidor: [`web/FOTOS_HABITACION.md`](../web/FOTOS_HABITACION.md).

Pruebas: `FotosHabitacionJsonTest`, `ColaFotosHabitacionTest`,
`FotosHabitacionViewModelAndroidTest`, `FotosHabitacionFormularioAndroidTest` y
`HabitacionGaleriaAndroidTest`. Las pruebas usan respuestas simuladas y recursos
locales; no suben fotografías de usuarios reales.
