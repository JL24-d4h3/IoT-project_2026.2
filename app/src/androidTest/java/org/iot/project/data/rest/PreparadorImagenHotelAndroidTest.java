package org.iot.project.data.rest;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.UUID;
import static org.junit.Assert.*;

/** Solo crea imágenes sintéticas propias en MediaStore y elimina sus URI exactas al terminar. */
@RunWith(AndroidJUnit4.class)
public final class PreparadorImagenHotelAndroidTest {
    @Test public void conviertePngTransparenteAJpegConFondoBlanco() throws Exception {
        Bitmap imagen = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888);
        imagen.eraseColor(Color.TRANSPARENT);
        Paint pintura = new Paint(); pintura.setColor(Color.RED);
        new Canvas(imagen).drawRect(35, 25, 65, 55, pintura);
        Uri uri = insertar(bytes(imagen, Bitmap.CompressFormat.PNG), "image/png");
        imagen.recycle();
        try {
            byte[] preparada = PreparadorImagenHotel.preparar(contexto(), uri);
            assertJpeg(preparada);
            Bitmap resultado = BitmapFactory.decodeByteArray(preparada, 0, preparada.length);
            assertNotNull(resultado);
            try {
                assertEquals(100, resultado.getWidth()); assertEquals(80, resultado.getHeight());
                int esquina = resultado.getPixel(3, 3);
                assertTrue(Color.red(esquina) > 245 && Color.green(esquina) > 245 && Color.blue(esquina) > 245);
                int centro = resultado.getPixel(50, 40);
                assertTrue(Color.red(centro) > Color.blue(centro) + 150);
            } finally { resultado.recycle(); }
        } finally { borrar(uri); }
    }

    @Test public void reduceImagenGrandeAntesDePrepararElJpeg() throws Exception {
        Bitmap imagen = Bitmap.createBitmap(3072, 1536, Bitmap.Config.ARGB_8888);
        imagen.eraseColor(Color.BLUE);
        Uri uri = insertar(bytes(imagen, Bitmap.CompressFormat.PNG), "image/png");
        imagen.recycle();
        try {
            byte[] preparada = PreparadorImagenHotel.preparar(contexto(), uri);
            assertJpeg(preparada);
            BitmapFactory.Options informacion = new BitmapFactory.Options();
            informacion.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(preparada, 0, preparada.length, informacion);
            assertEquals(2048, informacion.outWidth); assertEquals(1024, informacion.outHeight);
        } finally { borrar(uri); }
    }

    @Test public void aplicaOrientacionExifAntesDeRecomprimir() throws Exception {
        Bitmap imagen = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888);
        imagen.eraseColor(Color.RED);
        Paint pintura = new Paint(); pintura.setColor(Color.BLUE);
        new Canvas(imagen).drawRect(0, 40, 160, 80, pintura);
        byte[] original = bytes(imagen, Bitmap.CompressFormat.JPEG);
        imagen.recycle();
        byte[] orientacion = new byte[]{(byte) 0xFF, (byte) 0xE1, 0, 34,
                'E', 'x', 'i', 'f', 0, 0, 'I', 'I', 42, 0, 8, 0, 0, 0,
                1, 0, 18, 1, 3, 0, 1, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0, 0};
        ByteArrayOutputStream conExif = new ByteArrayOutputStream();
        conExif.write(original, 0, 2); conExif.write(orientacion); conExif.write(original, 2, original.length - 2);
        Uri uri = insertar(conExif.toByteArray(), "image/jpeg");
        try {
            byte[] preparada = PreparadorImagenHotel.preparar(contexto(), uri);
            assertJpeg(preparada);
            Bitmap resultado = BitmapFactory.decodeByteArray(preparada, 0, preparada.length);
            assertNotNull(resultado);
            try {
                assertEquals(80, resultado.getWidth()); assertEquals(160, resultado.getHeight());
                int izquierda = resultado.getPixel(15, 80), derecha = resultado.getPixel(65, 80);
                assertTrue(Color.blue(izquierda) > Color.red(izquierda) + 80);
                assertTrue(Color.red(derecha) > Color.blue(derecha) + 80);
            } finally { resultado.recycle(); }
        } finally { borrar(uri); }
    }

    @Test public void rechazaContenidoInvalidoYUriDeArchivoSinExponerSuRuta() throws Exception {
        Uri uri = insertar(new byte[]{1, 2, 3, 4, 5}, "image/jpeg");
        try {
            IllegalArgumentException fallo = assertThrows(IllegalArgumentException.class,
                    () -> PreparadorImagenHotel.preparar(contexto(), uri));
            assertFalse(fallo.getMessage().contains(uri.toString()));
            assertNull(fallo.getCause());
        } finally { borrar(uri); }
        Uri privada = Uri.parse("file:///data/user/0/fixture/private-image.jpg");
        IllegalArgumentException fallo = assertThrows(IllegalArgumentException.class,
                () -> PreparadorImagenHotel.preparar(contexto(), privada));
        assertFalse(fallo.getMessage().contains("private-image"));
    }

    private static Context contexto() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    private static byte[] bytes(Bitmap imagen, Bitmap.CompressFormat formato) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        assertTrue(imagen.compress(formato, 95, salida));
        return salida.toByteArray();
    }
    private static Uri insertar(byte[] datos, String mime) throws Exception {
        ContentResolver contenido = contexto().getContentResolver();
        ContentValues valores = new ContentValues();
        valores.put(MediaStore.Images.Media.DISPLAY_NAME, "iot-preparador-" + UUID.randomUUID()
                + ("image/png".equals(mime) ? ".png" : ".jpg"));
        valores.put(MediaStore.Images.Media.MIME_TYPE, mime);
        valores.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/IotPreparadorTests");
        valores.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri creada = contenido.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores);
        assertNotNull(creada);
        boolean lista = false;
        try {
            try (OutputStream salida = contenido.openOutputStream(creada)) {
                assertNotNull(salida); salida.write(datos);
            }
            ContentValues publicada = new ContentValues(); publicada.put(MediaStore.Images.Media.IS_PENDING, 0);
            contenido.update(creada, publicada, null, null);
            lista = true;
            return creada;
        } finally { if (!lista) contenido.delete(creada, null, null); }
    }
    private static void borrar(Uri creada) { contexto().getContentResolver().delete(creada, null, null); }
    private static void assertJpeg(byte[] datos) {
        assertTrue(datos.length > 3 && datos.length <= 5 * 1024 * 1024);
        assertEquals(255, datos[0] & 255); assertEquals(216, datos[1] & 255); assertEquals(255, datos[2] & 255);
    }
}
