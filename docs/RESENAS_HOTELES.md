# Reseñas de hoteles

El cliente entra en **Mis reservas → reserva finalizada → Valorar**. Envía una
puntuación de 1 a 10 y un comentario obligatorio de hasta 2000 caracteres. Una
reserva finalizada admite una reseña: repetir el mismo envío recupera la existente
y cambiar la puntuación o el comentario se rechaza.

Los datos se guardan juntos en una transacción de Firestore:

- `reservas/{bookingId}.valoracion`: copia que se muestra en la reserva.
- `hoteles/{hotelId}/resenas/{bookingId}`: reseña pública de esa estadía, con
  `clienteId`, `bookingId`, `hotelId`, `entidadId`, nombre/foto del autor,
  `rating`, `comentario`, `fecha` y `creadoEn`.
- `hoteles/{hotelId}`: `rating`, `numReviews`, `ratingSuma`, `resenasRevision` y
  `actualizadoEn`. El promedio se usa en el catálogo y los filtros.

La transacción comprueba que el perfil esté activo y sea cliente, que la reserva
sea suya y esté FINALIZADA, y que el hotel no haya cambiado. La revisión del hotel
coordina valoraciones concurrentes sin perder el conteo. Las reseñas creadas por
versiones anteriores (sin campo `hotelId` ni agregado) se incluyen al reconstruir
el resumen en el siguiente envío. No se recrea ni se cambia una fecha antigua.

La ficha consulta la subcolección real del hotel en el servidor, muestra las
reseñas más recientes primero y calcula también su resumen visible desde esa
lista. El hotel se revalida antes de consultarlas: un cliente no puede consultar
la ficha de un hotel despublicado. Los reintentos no necesitan índices compuestos.

No se modifican ni publican reglas de Firestore. Con las reglas amplias elegidas
para la demostración, estas comprobaciones pertenecen a la aplicación; no impiden
que un cliente externo autenticado escriba directamente datos distintos.

Pruebas:

- `ResenaHotelFirebaseTest`: identidad, escala, fechas, elegibilidad, documentos
  anteriores, resumen y reintentos sin duplicación.
- `ResenasHotelesFirestoreAndroidTest`: Auth y Firestore locales del proyecto
  `demo-iot-hoteles`, incluyendo concurrencia, lectura, reintentos y rechazo de
  reservas de otro usuario o no finalizadas. Nunca usa el Firebase de producción.

Las valoraciones de taxistas siguen usando la API de taxis y son independientes.
