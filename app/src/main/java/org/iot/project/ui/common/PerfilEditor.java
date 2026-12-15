package org.iot.project.ui.common;

import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.iot.project.R;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.models.User;

import java.util.regex.Pattern;

/** Diálogo compartido para editar los datos personales del cliente o administrador. */
public final class PerfilEditor {

    private static final Pattern TELEFONO = Pattern.compile("^[0-9+\\- ]{6,20}$");

    public interface AlGuardar {
        void onGuardado(@NonNull User usuario);
    }

    private PerfilEditor() {
    }

    public static void mostrar(@NonNull Fragment fragmento, @NonNull User usuario,
                               @NonNull AlGuardar alGuardar) {
        View vista = fragmento.getLayoutInflater().inflate(R.layout.dialog_editar_perfil, null);
        TextInputLayout nombresCampo = vista.findViewById(R.id.editar_perfil_nombres_campo);
        TextInputLayout apellidosCampo = vista.findViewById(R.id.editar_perfil_apellidos_campo);
        TextInputLayout telefonoCampo = vista.findViewById(R.id.editar_perfil_telefono_campo);
        TextInputLayout direccionCampo = vista.findViewById(R.id.editar_perfil_direccion_campo);
        EditText nombres = vista.findViewById(R.id.editar_perfil_nombres);
        EditText apellidos = vista.findViewById(R.id.editar_perfil_apellidos);
        EditText telefono = vista.findViewById(R.id.editar_perfil_telefono);
        EditText direccion = vista.findViewById(R.id.editar_perfil_direccion);

        nombres.setText(usuario.getNombres());
        apellidos.setText(usuario.getApellidos());
        telefono.setText(usuario.getTelefono());
        direccion.setText(usuario.getDireccion());

        AlertDialog dialogo = new MaterialAlertDialogBuilder(fragmento.requireContext())
                .setTitle(R.string.perfil_editar_titulo)
                .setView(vista)
                .setNegativeButton(R.string.accion_cancelar, null)
                .setPositiveButton(R.string.accion_guardar, null)
                .create();

        dialogo.setOnShowListener(ignorado -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String textoNombres = texto(nombres).trim();
                    String textoApellidos = texto(apellidos).trim();
                    String textoTelefono = texto(telefono).trim();
                    String textoDireccion = texto(direccion).trim();

                    boolean nombresOk = !textoNombres.isEmpty() && textoNombres.length() <= 80;
                    boolean apellidosOk = !textoApellidos.isEmpty() && textoApellidos.length() <= 80;
                    boolean telefonoOk = textoTelefono.isEmpty()
                            || TELEFONO.matcher(textoTelefono).matches();
                    boolean direccionOk = textoDireccion.length() <= 200;

                    nombresCampo.setError(nombresOk
                            ? null : fragmento.getString(R.string.perfil_error_nombres));
                    apellidosCampo.setError(apellidosOk
                            ? null : fragmento.getString(R.string.perfil_error_apellidos));
                    telefonoCampo.setError(telefonoOk
                            ? null : fragmento.getString(R.string.perfil_error_telefono));
                    direccionCampo.setError(direccionOk
                            ? null : fragmento.getString(R.string.perfil_error_direccion));
                    if (!nombresOk || !apellidosOk || !telefonoOk || !direccionOk) return;

                    User cambios = new User(usuario.getId(), textoNombres, textoApellidos,
                            usuario.getRol());
                    cambios.setEmail(usuario.getEmail());
                    cambios.setTelefono(textoTelefono);
                    cambios.setDireccion(textoDireccion);
                    cambios.withFoto(usuario.getFotoUrl());

                    dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                            .setText(R.string.perfil_guardando);
                    ServiceLocator.usuarios().actualizar(cambios, new ResultCallback<User>() {
                        @Override public void onExito(@NonNull User actualizado) {
                            if (dialogo.isShowing()) dialogo.dismiss();
                            if (!fragmento.isAdded()) return;
                            Toast.makeText(fragmento.requireContext(),
                                    R.string.perfil_actualizado, Toast.LENGTH_SHORT).show();
                            alGuardar.onGuardado(actualizado);
                        }

                        @Override public void onError(@NonNull String mensaje) {
                            if (!fragmento.isAdded()) return;
                            dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
                                    .setText(R.string.accion_guardar);
                            Toast.makeText(fragmento.requireContext(), mensaje,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }));
        dialogo.show();
    }

    @NonNull
    private static String texto(@Nullable EditText campo) {
        return campo == null || campo.getText() == null ? "" : campo.getText().toString();
    }
}
