# Elegir la ubicación del hotel

El mismo selector se abre desde **Superadministrador → Crear hotel → Elegir ubicación en el mapa**
y desde **Administrador de hotel → Datos del hotel → Editar → Elegir ubicación en el mapa**.

1. Escribir una ciudad o dirección y pulsar **Buscar** o la acción de búsqueda del teclado.
2. Elegir uno de los resultados, tocar el mapa o arrastrar el marcador hasta la entrada del hotel.
3. Pulsar **Usar esta ubicación**, revisar ciudad, distrito y dirección, y guardar el formulario.

Las coordenadas del formulario son de solo lectura. Se conservan los valores completos, aunque
la pantalla muestre un número limitado de decimales. El centro inicial del mapa no representa
una selección: un hotel nuevo exige elegir un punto. Cancelar el selector no cambia el formulario;
confirmarlo todavía no escribe en Firestore. La escritura ocurre al guardar el hotel.

El alta guarda la ubicación con los demás datos del hotel. La edición del administrador actualiza
ciudad, distrito, dirección y coordenadas en una sola operación, con la validación de asignación
existente. El punto y la consulta se conservan al recrear la pantalla.

## Búsqueda y disponibilidad

Se usa `android.location.Geocoder`, disponible en la plataforma, con peticiones asíncronas,
un máximo de cinco resultados y consultas al pulsar Buscar. No se hacen peticiones por cada letra.
Los resultados anteriores se descartan si cambia la consulta o el punto. Las consultas tienen
un timeout de 12 segundos y los callbacks se entregan una sola vez.

Este servicio no recibe la clave de Maps ni necesita Places SDK o Geocoding REST. Su disponibilidad
y precisión dependen del dispositivo, su servicio de geocodificación y la red. Si no se obtiene
una dirección, se mantiene el punto y se pide revisar los campos de texto; no se inventa una
dirección ni se usa la ubicación GPS del teléfono. No se solicitan permisos GPS para este selector.
[Documentación de Geocoder](https://developer.android.com/reference/android/location/Geocoder).

## Clave, APIs y cuota gratuita

El mapa reutiliza la dependencia y la clave de **Maps SDK for Android** ya configuradas en el
proyecto. No se habilitan servicios adicionales ni se cambia la API REST de AWS. La clave local
sigue en `secrets.properties` o `local.properties`, excluidos de Git; mantener las restricciones
de paquete, firma y Maps SDK for Android descritas en [MAPAS_UBICACION.md](MAPAS_UBICACION.md).

Esta implementación usa el mapa nativo sin `mapId`, Street View ni marcadores avanzados. Google
publica uso gratuito ilimitado para el SKU Maps SDK, pero exige una cuenta de facturación activa
y una clave válida. Otros servicios, como Places, Geocoding REST o mapas con `mapId`, tienen
sus propias condiciones y cuotas. El buscador de plataforma no tiene un SLA ni una cuota
ilimitada garantizada. Revisar la consola si vence la prueba o cambia el estado de facturación.
[Precios oficiales](https://developers.google.com/maps/billing-and-pricing/pricing),
[uso y facturación de Android](https://developers.google.com/maps/documentation/android-sdk/usage-and-billing),
[disparadores de SKU](https://developers.google.com/maps/billing-and-pricing/sku-details/maps).
