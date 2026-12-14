#!/usr/bin/env node
/**
 * Carga los hoteles de hoteles.json en Firestore.
 *
 * No forma parte de la app: el APK solo lee Firestore, no contiene estos datos.
 * Usa el Admin SDK, por lo que las reglas de seguridad no se saltan desde el
 * cliente. En producción requiere una cuenta de servicio fuera del repositorio.
 */
import { readFile } from 'node:fs/promises';
import process from 'node:process';

const seco = process.argv.includes('--dry-run');
const archivo = new URL('./hoteles.json', import.meta.url);
const hoteles = JSON.parse(await readFile(archivo, 'utf8'));

function validar() {
  if (!Array.isArray(hoteles) || hoteles.length === 0) {
    throw new Error('hoteles.json no contiene una lista de hoteles.');
  }
  const ids = new Set();
  for (const hotel of hoteles) {
    for (const campo of ['id', 'nombre', 'ciudad', 'distrito', 'direccion',
      'descripcion', 'latitud', 'longitud', 'fotos', 'habitaciones', 'servicios']) {
      if (hotel[campo] === undefined || hotel[campo] === null) {
        throw new Error(`El hotel ${hotel.id || '(sin id)'} no tiene ${campo}.`);
      }
    }
    if (ids.has(hotel.id)) throw new Error(`Hotel duplicado: ${hotel.id}`);
    ids.add(hotel.id);

    const habitaciones = new Set();
    for (const habitacion of hotel.habitaciones) {
      if (habitacion.hotelId !== hotel.id) {
        throw new Error(`La habitación ${habitacion.id} no pertenece a ${hotel.id}.`);
      }
      if (!(habitacion.precioNoche > 0) || !(habitacion.areaM2 > 0)) {
        throw new Error(`La habitación ${habitacion.id} tiene precio o área inválidos.`);
      }
      if (habitaciones.has(habitacion.id)) {
        throw new Error(`Habitación duplicada en ${hotel.id}: ${habitacion.id}`);
      }
      habitaciones.add(habitacion.id);
    }

    for (const servicio of hotel.servicios) {
      if (servicio.included ? servicio.price !== 0 : !(servicio.price > 0)) {
        throw new Error(`Servicio inválido en ${hotel.id}: ${servicio.serviceId}`);
      }
    }
  }
  return ids.size;
}

const total = validar();
if (seco) {
  console.log(`Válidos ${total} hoteles en ${archivo.pathname}. No se escribió nada.`);
  process.exit(0);
}

const admin = (await import('firebase-admin')).default;
const credenciales = process.env.GOOGLE_APPLICATION_CREDENTIALS;
const proyecto = process.env.FIREBASE_PROJECT_ID;

if (process.env.FIRESTORE_EMULATOR_HOST) {
  admin.initializeApp({
    projectId: proyecto || process.env.GCLOUD_PROJECT || 'demo-estadia',
  });
  console.log(`Usando el emulador en ${process.env.FIRESTORE_EMULATOR_HOST}.`);
} else {
  if (!credenciales) {
    console.error('Falta GOOGLE_APPLICATION_CREDENTIALS (cuenta de servicio).');
    process.exit(1);
  }
  const cuenta = JSON.parse(await readFile(credenciales, 'utf8'));
  admin.initializeApp({
    credential: admin.credential.cert(cuenta),
    projectId: proyecto || cuenta.project_id,
  });
}

const db = admin.firestore();
const lote = db.batch();
for (const hotel of hoteles) {
  const { id, ...datos } = hotel;
  lote.set(db.collection('hoteles').doc(id), {
    ...datos,
    creadoPor: datos.creadoPor || 'seed',
    ultimoEventoId: datos.ultimoEventoId || `seed-${id}`,
    creadoEn: admin.firestore.FieldValue.serverTimestamp(),
    actualizadoEn: admin.firestore.FieldValue.serverTimestamp(),
  }, { merge: true });
}
await lote.commit();
console.log(`Cargados ${total} hoteles en Firestore.`);
