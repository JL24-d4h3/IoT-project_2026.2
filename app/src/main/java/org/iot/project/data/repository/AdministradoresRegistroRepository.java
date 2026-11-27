package org.iot.project.data.repository;

import org.iot.project.core.ResultCallback;
import org.iot.project.models.NuevoAdministrador;
import org.iot.project.models.User;

public interface AdministradoresRegistroRepository {
    void registrar(String solicitudId, NuevoAdministrador datos, ResultCallback<User> callback);
}
