package org.iot.project.test;

import static org.junit.Assert.*;

import androidx.annotation.NonNull;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.firebase.BookingFirebase;
import org.iot.project.data.firebase.FirebaseBookingRepository;
import org.iot.project.data.firebase.FirebaseHotelRepository;
import org.iot.project.data.firebase.ResenaHotelFirebase;
import org.iot.project.models.Booking;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Hotel;
import org.iot.project.models.Review;
import org.iot.project.models.Role;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Integración con Auth y Firestore locales: jamás usa el proyecto real. */
@RunWith(AndroidJUnit4.class)
public final class ResenasHotelesFirestoreAndroidTest {
    private FirebaseFirestore db;
    private FirebaseBookingRepository reservas;
    private FirebaseHotelRepository hoteles;
    private EmulatorRest.CuentaPrueba cliente;
    private String hotelId;

    @Before public void preparar() throws Exception {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        db = FirebaseFirestore.getInstance();
        Tasks.await(db.enableNetwork(), 15, TimeUnit.SECONDS);
        principal(SessionManager::cerrarSesion);
        cliente = EmulatorRest.crearCuenta("resenas", "CLIENTE");
        Tasks.await(FirebaseAuth.getInstance().signInWithEmailAndPassword(cliente.email, EmulatorRest.PASSWORD),
                15, TimeUnit.SECONDS);
        principal(() -> SessionManager.iniciarSesion(new Cuenta(Role.CLIENTE, cliente.uid,
                cliente.nombreCompleto, cliente.email)));
        hotelId = "resenas-" + UUID.randomUUID();
        Map<String, Object> hotel = new HashMap<>();
        hotel.put("nombre", "Hotel de reseñas local");
        hotel.put("ciudad", "Lima");
        hotel.put("distrito", "Miraflores");
        hotel.put("direccion", "Av. Emulador 123");
        hotel.put("latitud", -12.12);
        hotel.put("longitud", -77.03);
        hotel.put("publicado", true);
        guardar(ficha(), hotel);
        reservas = new FirebaseBookingRepository();
        hoteles = new FirebaseHotelRepository();
    }

    @After public void cerrar() throws Exception {
        if (db != null) Tasks.await(db.enableNetwork(), 15, TimeUnit.SECONDS);
        principal(SessionManager::cerrarSesion);
        // Las fixtures tienen un UUID por prueba y sólo viven en demo-iot-hoteles.
        // No se vacía Firestore, para no borrar fixtures de otras clases.
    }

    @Test public void clienteFinalizadoPublicaYFichaMuestraSuResena() throws Exception {
        String id = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        Review creada = exito(cb -> reservas.valorar(id, 9, " Muy buena atención ", cb));
        assertEquals(hotelId, creada.getEntidadId());
        DocumentSnapshot documento = leer(ficha().collection("resenas").document(id));
        assertEquals(cliente.uid, documento.getString("clienteId"));
        assertEquals(id, documento.getString("bookingId"));
        assertEquals(hotelId, documento.getString("hotelId"));
        assertEquals("Muy buena atención", documento.getString("comentario"));
        assertNotNull(leer(db.collection("reservas").document(id)).get("valoracion"));
        List<Review> lista = exito(cb -> hoteles.resenas(hotelId, cb));
        assertEquals(1, lista.size());
        assertEquals(id, lista.get(0).getId());
        Hotel hotel = exito(cb -> hoteles.obtener(hotelId, cb));
        assertEquals(1, hotel.getNumReviews());
        assertEquals(9f, hotel.getRating(), 0);
    }

    @Test public void reintentoNoDuplicaYNoPermiteCambiarLaValoracion() throws Exception {
        String id = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        ResenasHotelesFirestoreAndroidTest.<Review>exito(cb -> reservas.valorar(id, 8, "Buen hotel", cb));
        ResenasHotelesFirestoreAndroidTest.<Review>exito(cb -> reservas.valorar(id, 8, "  Buen hotel  ", cb));
        String mensaje = error(cb -> reservas.valorar(id, 10, "Otro comentario", cb));
        assertTrue(mensaje.contains("ya tiene una valoración"));
        assertResumen(1, 8);
        assertEquals(1, Tasks.await(ficha().collection("resenas").get(Source.SERVER), 15, TimeUnit.SECONDS).size());
    }

    @Test public void rechazaOtraCuentaYReservasSinFinalizar() throws Exception {
        String activa = crearReserva(BookingStatus.ACTIVA, cliente.uid);
        assertTrue(error(cb -> reservas.valorar(activa, 8, "Comentario", cb)).contains("finalizada"));
        String ajena = crearReserva(BookingStatus.FINALIZADA, "cliente-ajeno-local");
        assertTrue(error(cb -> reservas.valorar(ajena, 8, "Comentario", cb)).contains("no pertenece"));
        assertFalse(leer(ficha().collection("resenas").document(activa)).exists());
        assertFalse(leer(ficha().collection("resenas").document(ajena)).exists());
        assertNull(leer(ficha()).get("numReviews"));
    }

    @Test public void integraResenasAntiguasYReintentoConservaFechaOriginal() throws Exception {
        String antiguaId = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        Review antigua = new Review(antiguaId, hotelId, "Cliente anterior", 6,
                "Una estadía anterior", LocalDate.of(2026, 1, 5));
        Map<String, Object> legado = ResenaHotelFirebase.datos(antigua, cliente.uid);
        legado.remove("hotelId");
        guardar(ficha().collection("resenas").document(antiguaId), legado);
        Tasks.await(db.collection("reservas").document(antiguaId)
                .update("valoracion", BookingFirebase.valoracion(antigua)), 15, TimeUnit.SECONDS);
        List<Review> listaAntigua = exito(cb -> hoteles.resenas(hotelId, cb));
        assertEquals(1, listaAntigua.size());
        String nuevaId = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        ResenasHotelesFirestoreAndroidTest.<Review>exito(cb -> reservas.valorar(nuevaId, 10, "Excelente hotel", cb));
        assertResumen(2, 8);
        Review repetida = exito(cb -> reservas.valorar(antiguaId, 6, "Una estadía anterior", cb));
        assertEquals(antigua.getFecha(), repetida.getFecha());
        assertResumen(2, 8);
        List<Review> lista = exito(cb -> hoteles.resenas(hotelId, cb));
        assertEquals(nuevaId, lista.get(0).getId());
        assertEquals(antiguaId, lista.get(1).getId());
    }

    @Test public void dosResenasConcurrentesNoPierdenElResumen() throws Exception {
        String una = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        String otra = crearReserva(BookingStatus.FINALIZADA, cliente.uid);
        Espera<Review> primera = new Espera<>();
        Espera<Review> segunda = new Espera<>();
        principal(() -> {
            reservas.valorar(una, 10, "Primera estadía", primera);
            reservas.valorar(otra, 4, "Segunda estadía", segunda);
        });
        primera.exito();
        segunda.exito();
        assertResumen(2, 7);
        List<Review> lista = exito(cb -> hoteles.resenas(hotelId, cb));
        assertEquals(2, lista.size());
    }

    @Test public void clienteNoConsultaResenasDeHotelDespublicado() throws Exception {
        Tasks.await(ficha().update("publicado", false), 15, TimeUnit.SECONDS);
        Espera<List<Review>> respuesta = new Espera<>();
        principal(() -> hoteles.resenas(hotelId, respuesta));
        assertTrue(respuesta.error().contains("no está disponible"));
    }

    private String crearReserva(BookingStatus estado, String uid) throws Exception {
        String id = "reserva-" + UUID.randomUUID();
        Booking reserva = new Booking(id, "RES-LOCAL", hotelId, "habitacion-local", uid,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 3), 1, 150, estado)
                .withAlojamiento("Hotel local", "Lima", "Miraflores", "", "Doble", "101");
        guardar(db.collection("reservas").document(id), BookingFirebase.documento(reserva));
        return id;
    }

    private void assertResumen(int cantidad, double promedio) throws Exception {
        DocumentSnapshot hotel = leer(ficha());
        assertEquals(cantidad, hotel.getLong("numReviews").intValue());
        assertEquals(promedio, hotel.getDouble("rating"), 0.0001);
        assertEquals(cantidad * promedio, hotel.getDouble("ratingSuma"), 0.0001);
    }
    private DocumentReference ficha() { return db.collection("hoteles").document(hotelId); }
    private static DocumentSnapshot leer(DocumentReference referencia) throws Exception {
        return Tasks.await(referencia.get(Source.SERVER), 15, TimeUnit.SECONDS);
    }
    private static void guardar(DocumentReference referencia, Map<String, Object> datos) throws Exception {
        Tasks.await(referencia.set(datos), 15, TimeUnit.SECONDS);
    }
    private static void principal(Runnable accion) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(accion);
    }
    private static <T> T exito(Consumer<ResultCallback<T>> operacion) throws Exception {
        Espera<T> espera = new Espera<>();
        principal(() -> operacion.accept(espera));
        return espera.exito();
    }
    private static String error(Consumer<ResultCallback<Review>> operacion) throws Exception {
        Espera<Review> espera = new Espera<>();
        principal(() -> operacion.accept(espera));
        return espera.error();
    }
    private static final class Espera<T> implements ResultCallback<T> {
        final CountDownLatch terminada = new CountDownLatch(1);
        T datos;
        String mensaje;
        @Override public void onExito(@NonNull T resultado) { datos = resultado; terminada.countDown(); }
        @Override public void onError(@NonNull String error) { mensaje = error; terminada.countDown(); }
        T exito() throws Exception {
            assertTrue("La operación local no respondió", terminada.await(35, TimeUnit.SECONDS));
            assertNull(mensaje);
            assertNotNull(datos);
            return datos;
        }
        String error() throws Exception {
            assertTrue("La operación local no respondió", terminada.await(35, TimeUnit.SECONDS));
            assertNull(datos);
            assertNotNull(mensaje);
            return mensaje;
        }
    }
}
