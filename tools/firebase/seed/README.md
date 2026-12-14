# Datos iniciales de hoteles

`hoteles.json` contiene ocho hoteles con descripción, coordenadas, fotos,
habitaciones, servicios y lugares cercanos. **No está hardcodeado en la app**:
la aplicación sigue leyendo Firestore. Este paquete solo carga el contenido en
el proyecto de Firebase para que la demo tenga datos e imágenes reales.

## Requisitos

- Node.js 18 o superior.
- Una cuenta de servicio de Firebase con permiso para escribir en Firestore.
- El mismo proyecto de Firebase que usa `app/google-services.json`.

## Carga en producción

1. En Firebase Console: **Configuración del proyecto → Cuentas de servicio →
   Generar nueva clave privada**. Guarda el JSON fuera del repositorio.
2. Instala la dependencia y valida el archivo:

   ```bash
   cd tools/firebase/seed
   npm install
   npm run seed:dry
   ```

3. Carga los hoteles:

   ```bash
   export GOOGLE_APPLICATION_CREDENTIALS=/ruta/absoluta/cuenta-servicio.json
   export FIREBASE_PROJECT_ID=tu-proyecto
   npm run seed
   ```

   En PowerShell:

   ```powershell
   $env:GOOGLE_APPLICATION_CREDENTIALS = "C:\ruta\cuenta-servicio.json"
   $env:FIREBASE_PROJECT_ID = "tu-proyecto"
   npm run seed
   ```

## Carga contra el emulador

Con `firebase emulators:start --only firestore` en otra terminal:

```bash
export FIRESTORE_EMULATOR_HOST=127.0.0.1:8080
export FIREBASE_PROJECT_ID=demo-estadia
npm run seed
```

## Qué hace

- Usa `set(..., { merge: true })`: actualiza los documentos con ID `H1`…`H8`
  sin borrar campos que se hayan agregado desde el panel de administración.
- Añade `creadoEn` y `actualizadoEn` con la hora del servidor, y deja
  `administradorId` vacío. Los hoteles quedan publicados y visibles para los
  clientes; para que un administrador pueda editarlos, asígnalo desde la cuenta
  de superadministrador.
- Las fotos son URLs públicas de Unsplash. Si se cambia el contenido, se puede
  reemplazar el arreglo `fotos` sin tocar la aplicación.
