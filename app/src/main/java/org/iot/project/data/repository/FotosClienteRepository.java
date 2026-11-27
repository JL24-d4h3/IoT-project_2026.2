package org.iot.project.data.repository;

import android.net.Uri;
import org.iot.project.core.ResultCallback;

/** Usa la identidad Firebase temporal del registro, todavía sin SessionManager. */
public interface FotosClienteRepository {
    void subir(String usuarioId, String solicitudId, Uri imagen, ResultCallback<String> callback);
}
