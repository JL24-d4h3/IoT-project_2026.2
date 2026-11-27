package org.iot.project.test;

import android.os.Bundle;
import android.widget.FrameLayout;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import org.iot.project.ui.common.ubicacion.UbicacionHotelSheet;

/** Host de pruebas de diálogo: no inicia sesión, repositorios ni navegación del producto. */
public final class UbicacionPruebaActivity extends FragmentActivity {
    @Nullable private Bundle ultimoResultado;

    @Override protected void onCreate(@Nullable Bundle estado) {
        super.onCreate(estado);
        setContentView(new FrameLayout(this));
        getSupportFragmentManager().setFragmentResultListener(UbicacionHotelSheet.RESULTADO, this,
                (clave, resultado) -> ultimoResultado = new Bundle(resultado));
    }

    @Nullable public Bundle getUltimoResultado() {
        return ultimoResultado == null ? null : new Bundle(ultimoResultado);
    }
}
