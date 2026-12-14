# Estadía · Sistema visual Sereno

Este documento resume los tokens y reglas del rediseño visual. La app sigue
siendo Android nativo con Java, XML y Fragments; no se migró a Compose.

## Dónde se cambia cada cosa

| Qué | Archivo |
|---|---|
| Colores | `app/src/main/res/values/colors.xml` |
| Tipografía y escala | `app/src/main/res/values/type.xml` |
| Formas, botones, cards, chips, inputs | `app/src/main/res/values/styles.xml` |
| Espaciados, radios y tamaños | `app/src/main/res/values/dimens.xml` |
| Tema y roles Material 3 | `app/src/main/res/values/themes.xml` |
| Fuentes | `app/src/main/res/font/` |

## Paleta

| Rol | Hex |
|---|---|
| Petróleo (marca) | `#0B3B44` |
| Petróleo profundo | `#072B32` |
| Niebla (contenedor) | `#E8F1EF` |
| Arena | `#D9C7A7` |
| Latón (rating/acento) | `#B08A57` |
| Papel (fondo) | `#F7F8F6` |
| Tinta | `#14211F` |
| Texto secundario | `#5C6B68` |
| Borde | `#DDE5E2` |

El latón nunca se usa como texto sobre blanco: va como fondo de la píldora de
rating con `colorOnAccentContainer`.

### Modo oscuro

`values-night/colors.xml` conserva la misma jerarquía con superficies profundas,
petróleo más luminoso y latón elevado. El tema es `DayNight` y los iconos de
sistema siguen al modo con el booleano `barras_sistema_claras`.

Regla: ningún texto o icono sobre fotografía usa un color de tema. Para eso está
`colorOnPhoto` (blanco en ambos modos), porque `colorOnPrimary` se oscurece de
noche y desaparecería sobre la foto del acceso.

## Tipografía

- **Fraunces** (serif) para titulares, nombres de hotel y la marca. Pesos 500–700.
- **Manrope** (sans) para cuerpo, navegación, formularios, precios y etiquetas.
- Cuerpo base: **16sp** con interlineado 1.35.
- Secundario: 14sp; caption: 13sp; etiquetas: 13sp en sentence case.
- No usar `textAllCaps` en etiquetas de interfaz.

Estilos principales: `TextAppearance.App.Display`, `.H1`, `.H2`, `.H3`,
`.HotelName`, `.HotelNameSmall`, `.Body`, `.BodySecondary`, `.Caption`,
`.Label`, `.Button`, `.Price`.

## Formas y componentes

- Card normal: radio 20dp, fondo blanco, borde 1dp y elevación 2dp.
- Card interactiva: `Widget.App.Card.Interactive`.
- Botón primario: 52dp de alto, radio 14dp, petróleo.
- Botón secundario: borde suave y texto petróleo.
- Botón destructivo: variante del secundario en `colorError`.
- Input: `Widget.App.TextInput` (outlined, radio 14dp).
- Chip: radio 10dp; filtros en niebla.
- Bottom sheet: radio superior 28dp.
- Header: `AppHeaderView` con título serif de 20sp y subtítulo 14sp, sobre papel.
- Barra de estado: papel con iconos oscuros en todas las pantallas. El acceso la
  pinta de petróleo con iconos claros mientras está visible, porque la fotografía
  ocupa la parte superior.

## Movimiento

- **Acceso:** zoom lento y reversible de la fotografía (16 s). Se detiene al
  salir y no arranca si el sistema desactiva animaciones.
- **Ficha del hotel:** la galería entra con un aumento breve (480 ms) la primera
  vez que llegan los datos, para que la foto no aparezca de golpe.
- **Estados vacíos:** pin animado con Lottie (`res/raw/lottie_empty_pin.json`).
  Si el archivo falla o las animaciones están desactivadas, queda el icono
  estático; el estado nunca depende del movimiento.
- **Mapas:** en modo oscuro se aplica `res/raw/map_style_night.json` desde
  `MapaEstilo`; en claro se conserva el estilo normal de Google Maps.
- No se añadieron entradas escalonadas a cada tarjeta ni animaciones de hover:
  el movimiento acompaña acciones concretas, no decora la carga.

## Pantallas ya rediseñadas en esta pasada

- Login: hero fotográfico a sangre de 300dp, marca “estadía.”, tagline, hoja de
  papel superpuesta y campos con etiqueta. El acceso de taxistas ya no usa un
  selector visible: se entra por un enlace al final, porque usa otro proveedor de
  autenticación (JWT del sistema web, no Firebase).
- Inicio: saludo pequeño, titular editorial de 34sp, buscador en tarjeta con
  acción propia, sección “Elegidos para ti” y cards sin la fila de servicios.
- Ficha del hotel: galería de 300dp, hoja de contenido superpuesta y habitaciones
  con nombre serif.
- Todas las cabeceras: fondo papel, título serif de 20sp y misma separación.
- Modo claro y oscuro verificados en Acceso, Inicio y estado vacío.

El resto de pantallas hereda los tokens globales. Para cambiar el aspecto de
toda la app, se editan los archivos de la tabla superior; no hace falta tocar
cada layout.

## Siguiente pasada recomendada

1. Revisión en dispositivo de las pantallas de administración y del conductor
   con datos reales (hoy comparten tokens y cabecera, pero no se capturaron una
   por una).
2. Sustituir el pin de los estados vacíos por ilustraciones específicas cuando
   exista arte final (reservas, búsqueda, notificaciones).
3. Moderación de fotos de hotel subidas por administradores.
