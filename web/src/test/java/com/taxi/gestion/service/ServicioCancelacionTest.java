package com.taxi.gestion.service;

import com.taxi.gestion.domain.ServicioTaxi;
import com.taxi.gestion.domain.Taxista;
import com.taxi.gestion.domain.enums.Disponibilidad;
import com.taxi.gestion.domain.enums.EstadoHabilitacion;
import com.taxi.gestion.domain.enums.EstadoServicio;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.repository.ServicioTaxiRepository;
import com.taxi.gestion.repository.TaxistaRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServicioCancelacionTest {

    private final ServicioTaxiRepository repositorio = mock(ServicioTaxiRepository.class);
    private final TaxistaRepository taxistas = mock(TaxistaRepository.class);
    private final ServicioTaxiService servicio = new ServicioTaxiService(repositorio, taxistas);

    @Test
    void clienteCancelaSoloSuSolicitudYRepetirNoCambiaLaFechaDeCierre() {
        ServicioTaxi solicitud = solicitud(EstadoServicio.SOLICITADO);
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
        assertSame(solicitud, servicio.cancelar(12L, "cliente-1"));
        assertEquals(EstadoServicio.CANCELADO, solicitud.getEstado());
        assertNotNull(solicitud.getFechaFinalizacion());
        var fecha = solicitud.getFechaFinalizacion();
        assertSame(solicitud, servicio.cancelar(12L, "cliente-1"));
        assertEquals(fecha, solicitud.getFechaFinalizacion());
        verifyNoInteractions(taxistas);
        verify(repositorio, times(2)).findByIdParaActualizar(12L);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void otroClienteNoPuedeCancelarNiRepetirCancelacion() {
        for (EstadoServicio estado : new EstadoServicio[]{EstadoServicio.SOLICITADO, EstadoServicio.CANCELADO}) {
            ServicioTaxi solicitud = solicitud(estado);
            when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
            assertThrows(AccesoNoAutorizadoException.class, () -> servicio.cancelar(12L, "otro"));
            assertEquals(estado, solicitud.getEstado());
        }
    }

    @Test
    void clientePuedeCancelarUnServicioYaAsignadoYLiberaAlTaxista() {
        ServicioTaxi solicitud = solicitud(EstadoServicio.SOLICITADO);
        Taxista conductor = Taxista.builder().id(8L).cuentaActiva(true)
                .estadoHabilitacion(EstadoHabilitacion.HABILITADO)
                .disponibilidad(Disponibilidad.DISPONIBLE).build();
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
        when(taxistas.findByIdParaActualizar(8L)).thenReturn(Optional.of(conductor));
        servicio.aceptar(12L, 8L);
        assertSame(solicitud, servicio.cancelar(12L, "cliente-1"));
        assertEquals(EstadoServicio.CANCELADO, solicitud.getEstado());
        assertEquals(Disponibilidad.DISPONIBLE, conductor.getDisponibilidad());
    }

    @Test
    void elConductorAsignadoPuedeLiberarElViajeAntesDeIniciarlo() {
        ServicioTaxi solicitud = solicitud(EstadoServicio.SOLICITADO);
        Taxista conductor = Taxista.builder().id(8L).cuentaActiva(true)
                .estadoHabilitacion(EstadoHabilitacion.HABILITADO)
                .disponibilidad(Disponibilidad.DISPONIBLE).build();
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
        when(taxistas.findByIdParaActualizar(8L)).thenReturn(Optional.of(conductor));
        servicio.aceptar(12L, 8L);
        ServicioTaxi cancelado = servicio.cancelarPorConductor(12L, 8L);
        assertEquals(EstadoServicio.CANCELADO, cancelado.getEstado());
        assertEquals(Disponibilidad.DISPONIBLE, conductor.getDisponibilidad());
        assertThrows(ConflictoEstadoException.class,
                () -> servicio.cancelarPorConductor(12L, 8L));
    }

    @Test
    void cancelarPrimeroImpideQueConductorAcepteDespues() {
        ServicioTaxi solicitud = solicitud(EstadoServicio.SOLICITADO);
        Taxista conductor = Taxista.builder().id(8L).cuentaActiva(true)
                .estadoHabilitacion(EstadoHabilitacion.HABILITADO)
                .disponibilidad(Disponibilidad.DISPONIBLE).build();
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
        when(taxistas.findByIdParaActualizar(8L)).thenReturn(Optional.of(conductor));
        servicio.cancelar(12L, "cliente-1");
        assertThrows(ConflictoEstadoException.class, () -> servicio.aceptar(12L, 8L));
        assertEquals(EstadoServicio.CANCELADO, solicitud.getEstado());
        assertEquals(Disponibilidad.DISPONIBLE, conductor.getDisponibilidad());
        assertNull(solicitud.getTaxista());
    }

    @Test
    void clienteYConductorPuedenCancelarMientrasElTaxiVaEnCamino() {
        ServicioTaxi solicitud = solicitud(EstadoServicio.SOLICITADO);
        Taxista conductor = Taxista.builder().id(8L).cuentaActiva(true)
                .estadoHabilitacion(EstadoHabilitacion.HABILITADO)
                .disponibilidad(Disponibilidad.DISPONIBLE).build();
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
        when(taxistas.findByIdParaActualizar(8L)).thenReturn(Optional.of(conductor));
        servicio.aceptar(12L, 8L);
        servicio.cambiarEstado(12L, EstadoServicio.EN_CAMINO, 8L);
        assertEquals(EstadoServicio.CANCELADO,
                servicio.cancelarPorConductor(12L, 8L).getEstado());
        assertEquals(Disponibilidad.DISPONIBLE, conductor.getDisponibilidad());
    }

    @Test
    void clienteTambienPuedeCancelarEnCaminoYDespuesDelTrasladoNo() {
        ServicioTaxi enCamino = solicitud(EstadoServicio.EN_CAMINO);
        Taxista conductor = Taxista.builder().id(8L).cuentaActiva(true)
                .estadoHabilitacion(EstadoHabilitacion.HABILITADO)
                .disponibilidad(Disponibilidad.OCUPADO).build();
        enCamino.setTaxista(conductor);
        when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(enCamino));
        assertEquals(EstadoServicio.CANCELADO,
                servicio.cancelar(12L, "cliente-1").getEstado());
        assertEquals(Disponibilidad.DISPONIBLE, conductor.getDisponibilidad());

        for (EstadoServicio estado : new EstadoServicio[]{
                EstadoServicio.EN_TRASLADO, EstadoServicio.FINALIZADO}) {
            ServicioTaxi solicitud = solicitud(estado);
            when(repositorio.findByIdParaActualizar(12L)).thenReturn(Optional.of(solicitud));
            assertThrows(ConflictoEstadoException.class, () -> servicio.cancelar(12L, "cliente-1"));
            assertEquals(estado, solicitud.getEstado());
        }
    }

    private ServicioTaxi solicitud(EstadoServicio estado) {
        return ServicioTaxi.builder().id(12L).clienteId("cliente-1").estado(estado).build();
    }
}
