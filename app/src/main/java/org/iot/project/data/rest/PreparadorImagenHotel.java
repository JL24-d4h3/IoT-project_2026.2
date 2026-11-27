package org.iot.project.data.rest;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Lee una imagen elegida por Photo Picker y prepara un JPEG. Ejecutar fuera del hilo principal. */
public final class PreparadorImagenHotel {
    private static final int LADO_MAXIMO = 2048;
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_ORIGINAL_BYTES = 30L * 1024 * 1024;

    private PreparadorImagenHotel() { }

    public static byte[] preparar(Context contexto, Uri imagen) {
        if (contexto == null || imagen == null || !"content".equalsIgnoreCase(imagen.getScheme())
                || imagen.getAuthority() == null || imagen.getAuthority().isEmpty()) {
            throw new IllegalArgumentException("Selecciona una imagen desde el dispositivo.");
        }
        Bitmap original = null;
        Bitmap preparada = null;
        try {
            ContentResolver contenido = contexto.getContentResolver();
            // Abrir mediante el proveedor comprueba el acceso efectivo a la URI seleccionada.
            // No se exige un permiso general de lectura de la biblioteca.
            try (AssetFileDescriptor descriptor = contenido.openAssetFileDescriptor(imagen, "r")) {
                if (descriptor == null) throw new FalloImagen("No pudimos abrir la imagen seleccionada.");
                long longitud = descriptor.getLength();
                if (longitud > MAX_ORIGINAL_BYTES)
                    throw new FalloImagen("La imagen original supera 30 MB. Elige una versión más pequeña.");
                if (longitud == 0) throw new FalloImagen("La imagen seleccionada está vacía.");
            }

            ImageDecoder.Source fuente = ImageDecoder.createSource(contenido, imagen);
            original = ImageDecoder.decodeBitmap(fuente, (decodificador, informacion, source) -> {
                int[] destino = tamanos(informacion.getSize().getWidth(), informacion.getSize().getHeight());
                decodificador.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decodificador.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                decodificador.setTargetSize(destino[0], destino[1]);
                // ImageDecoder aplica la orientación de la imagen, incluida EXIF, antes de entregarla.
            });
            preparada = original;
            if (original.hasAlpha()) {
                preparada = Bitmap.createBitmap(original.getWidth(), original.getHeight(), Bitmap.Config.ARGB_8888);
                Canvas lienzo = new Canvas(preparada);
                lienzo.drawColor(Color.WHITE);
                lienzo.drawBitmap(original, null, new Rect(0, 0, original.getWidth(), original.getHeight()), null);
            }
            for (int calidad : new int[]{90, 80, 65}) {
                try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
                    if (!preparada.compress(Bitmap.CompressFormat.JPEG, calidad, salida))
                        throw new FalloImagen("No pudimos preparar la imagen. Selecciona otra fotografía.");
                    if (salida.size() > 0 && salida.size() <= MAX_BYTES) return salida.toByteArray();
                }
            }
            throw new FalloImagen("No pudimos reducir la imagen a 5 MB. Elige una versión más pequeña.");
        } catch (FalloImagen fallo) {
            throw fallo;
        } catch (OutOfMemoryError fallo) {
            throw new IllegalArgumentException("La imagen necesita demasiada memoria. Elige una versión más pequeña.");
        } catch (IOException | RuntimeException fallo) {
            // El proveedor y el decodificador pueden incluir la URI en sus mensajes: no se propagan.
            throw new IllegalArgumentException("No pudimos leer esa imagen. Vuelve a seleccionarla o elige otra fotografía.");
        } finally {
            if (preparada != null && preparada != original) preparada.recycle();
            if (original != null) original.recycle();
        }
    }

    /** Escala proporcional y acotada sin multiplicaciones enteras que puedan desbordarse. */
    static int[] tamanos(int ancho, int alto) {
        if (ancho <= 0 || alto <= 0)
            throw new IllegalArgumentException("La imagen no tiene dimensiones válidas.");
        int mayor = Math.max(ancho, alto);
        if (mayor <= LADO_MAXIMO) return new int[]{ancho, alto};
        return new int[]{Math.max(1, (int) ((long) ancho * LADO_MAXIMO / mayor)),
                Math.max(1, (int) ((long) alto * LADO_MAXIMO / mayor))};
    }

    private static final class FalloImagen extends IllegalArgumentException {
        FalloImagen(String mensaje) { super(mensaje); }
    }
}
