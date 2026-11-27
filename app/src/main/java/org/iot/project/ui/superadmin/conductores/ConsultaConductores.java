package org.iot.project.ui.superadmin.conductores;

import org.iot.project.models.Driver;
import org.iot.project.models.TaxistaAdministrado;
import org.iot.project.models.Vehicle;
import org.iot.project.utils.BusquedaTexto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Consulta local sobre el directorio administrativo ya confirmado por la API. */
public final class ConsultaConductores {
    private ConsultaConductores() { }

    public static List<TaxistaAdministrado> filtrar(List<TaxistaAdministrado> todos,
                                                   String busqueda, boolean soloPendientes) {
        List<TaxistaAdministrado> visibles = new ArrayList<>();
        for (TaxistaAdministrado taxista : todos) {
            if (soloPendientes && taxista.isHabilitado()) continue;
            Driver perfil = taxista.getPerfil();
            Vehicle vehiculo = perfil.getVehiculo();
            if (BusquedaTexto.coincide(busqueda, taxista.getId(), perfil.getNombreCompleto(),
                    perfil.getEmail(), perfil.getTelefono(), perfil.getNumeroDocumento(),
                    vehiculo == null ? null : vehiculo.getPlaca(),
                    vehiculo == null ? null : vehiculo.getDescripcion())) visibles.add(taxista);
        }
        visibles.sort(Comparator.comparing(TaxistaAdministrado::isHabilitado)
                .thenComparing(t -> t.getPerfil().getNombreCompleto(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(TaxistaAdministrado::getId));
        return visibles;
    }
}
