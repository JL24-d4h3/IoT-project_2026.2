import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { after, before, beforeEach, test } from 'node:test';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { deleteDoc, doc, getDoc, serverTimestamp, setDoc, updateDoc } from 'firebase/firestore';

const projectId = 'demo-iot-hoteles';
const endpoint = process.env.FIRESTORE_EMULATOR_HOST;
if (!['127.0.0.1:18080', 'localhost:18080'].includes(endpoint)) {
  throw new Error('Estas pruebas requieren exclusivamente el emulador local en 18080. Ejecuta npm test.');
}
const [host, port] = endpoint.split(':');
let entorno;

const dbPara = uid => entorno.authenticatedContext(uid, { email: `${uid}@correo.com` }).firestore();
const ref = (db, path) => doc(db, path);

function perfil(uid, rol, extra = {}) {
  return {
    nombres: uid, apellidos: 'Prueba', email: `${uid}@correo.com`, rol, activo: true,
    hotelId: null, creadoEn: serverTimestamp(), actualizadoEn: serverTimestamp(), ...extra,
  };
}

function tarjeta(extra = {}) {
  return {
    marca: 'Visa', ultimos4: '4242', titular: 'Cliente Prueba',
    expiracion: '12/28', creadoEn: serverTimestamp(), ...extra,
  };
}

function taxi(clienteId, extra = {}) {
  return {
    codigo: 'TAX-b1', bookingId: 'b1', clienteId, hotelId: 'h1',
    origen: 'Hotel', destino: 'Aeropuerto', latRecojo: -12.1, lngRecojo: -77.0,
    fecha: '2026-12-20', hora: '10:00', numPasajeros: 1, idaYVuelta: false,
    precio: 0, estado: 'SOLICITADO', ratingCliente: 0,
    conductor: null, ubicacionConductor: null, ...extra,
  };
}

before(async () => {
  entorno = await initializeTestEnvironment({
    projectId,
    firestore: {
      host, port: Number(port),
      rules: await readFile(new URL('../../../firestore.rules', import.meta.url), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await entorno.clearFirestore();
  await entorno.withSecurityRulesDisabled(async contexto => {
    const db = contexto.firestore();
    await setDoc(ref(db, 'usuarios/cliente'), perfil('cliente', 'CLIENTE'));
    await setDoc(ref(db, 'usuarios/otro'), perfil('otro', 'CLIENTE'));
    await setDoc(ref(db, 'usuarios/admin1'), perfil('admin1', 'ADMIN_HOTEL', { hotelId: 'h1' }));
    await setDoc(ref(db, 'usuarios/sa'), perfil('sa', 'SUPERADMIN'));
    await setDoc(ref(db, 'hoteles/h1'), {
      nombre: 'Hotel', ciudad: 'Lima', distrito: 'Miraflores', direccion: 'Av. 1',
      latitud: -12.1, longitud: -77.0, publicado: false, administradorId: 'admin1',
      creadoPor: 'sa', creadoEn: serverTimestamp(), actualizadoEn: serverTimestamp(),
      ultimoEventoId: 'semilla',
    });
  });
});

after(async () => { if (entorno) await entorno.cleanup(); });

test('el cliente solo gestiona sus propias tarjetas', async () => {
  const cliente = dbPara('cliente');
  await assertSucceeds(setDoc(ref(cliente, 'usuarios/cliente/tarjetas/t1'), tarjeta()));
  await assertSucceeds(getDoc(ref(cliente, 'usuarios/cliente/tarjetas/t1')));
  await assertFails(setDoc(ref(dbPara('otro'), 'usuarios/cliente/tarjetas/t2'), tarjeta()));
  await assertFails(getDoc(ref(dbPara('otro'), 'usuarios/cliente/tarjetas/t1')));
  await assertSucceeds(deleteDoc(ref(cliente, 'usuarios/cliente/tarjetas/t1')));
  await assertFails(deleteDoc(ref(dbPara('otro'), 'usuarios/cliente/tarjetas/no-existe')));
});

test('la tarjeta no admite numeros completos ni campos fuera del contrato', async () => {
  const cliente = dbPara('cliente');
  await assertFails(setDoc(ref(cliente, 'usuarios/cliente/tarjetas/t1'),
          tarjeta({ numero: '4111111111111111' })));
  await assertFails(setDoc(ref(cliente, 'usuarios/cliente/tarjetas/t2'),
          tarjeta({ ultimos4: '12345' })));
  await assertFails(setDoc(ref(cliente, 'usuarios/cliente/tarjetas/t3'),
          tarjeta({ titular: 'x'.repeat(81) })));
});

test('el cliente crea y descarta solo su solicitud local de taxi', async () => {
  const cliente = dbPara('cliente');
  await assertSucceeds(setDoc(ref(cliente, 'taxis/b1'), taxi('cliente')));
  await assertFails(setDoc(ref(dbPara('otro'), 'taxis/b1'), taxi('otro')));
  await assertFails(setDoc(ref(dbPara('otro'), 'taxis/b2'), taxi('cliente')));
  await assertSucceeds(updateDoc(ref(cliente, 'taxis/b1'), { estado: 'CANCELADO' }));
  await assertFails(deleteDoc(ref(dbPara('otro'), 'taxis/b1')));
  await assertSucceeds(deleteDoc(ref(cliente, 'taxis/b1')));
});

test('una solicitud confirmada en el servidor no se puede descartar', async () => {
  const cliente = dbPara('cliente');
  await assertSucceeds(setDoc(ref(cliente, 'taxis/b1'), taxi('cliente', { apiId: '42' })));
  await assertFails(deleteDoc(ref(cliente, 'taxis/b1')));
});

test('el administrador del hotel lee sus traslados, no los de otro hotel', async () => {
  await entorno.withSecurityRulesDisabled(async contexto =>
    setDoc(ref(contexto.firestore(), 'taxis/b1'), taxi('cliente')));
  await assertSucceeds(getDoc(ref(dbPara('admin1'), 'taxis/b1')));
  await assertFails(getDoc(ref(dbPara('otro'), 'taxis/b1')));
});
