package com.taxi.gestion.service;

import com.taxi.gestion.domain.ServicioTaxi;
import com.taxi.gestion.domain.Taxista;
import com.taxi.gestion.domain.Valoracion;
import com.taxi.gestion.domain.enums.EstadoServicio;
import com.taxi.gestion.dto.request.ValoracionRequest;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.ReglaNegocioException;
import com.taxi.gestion.repository.ServicioTaxiRepository;
import com.taxi.gestion.repository.TaxistaRepository;
import com.taxi.gestion.repository.ValoracionRepository;
import com.taxi.gestion.storage.AlmacenamientoFotos;
import com.taxi.gestion.storage.ValidadorImagen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ValoracionIdempotenciaTest {

    private final TaxistaRepository taxistas = mock(TaxistaRepository.class);
    private final ServicioTaxiRepository servicios = mock(ServicioTaxiRepository.class);
    private final ValoracionRepository valoraciones = mock(ValoracionRepository.class);
    private final TaxistaService servicio = new TaxistaService(taxistas, servicios, valoraciones,
            mock(PasswordEncoder.class), mock(AlmacenamientoFotos.class), mock(ValidadorImagen.class));
    private Taxista taxista;
    private ServicioTaxi viaje;

    @BeforeEach
    void preparar() {
        taxista = Taxista.builder().id(7L).valoracionPromedio(new BigDecimal("4.50"))
                .totalValoraciones(2).build();
        viaje = ServicioTaxi.builder().id(12L).taxista(taxista).estado(EstadoServicio.FINALIZADO).build();
        when(taxistas.findByIdParaActualizar(7L)).thenReturn(Optional.of(taxista));
        when(servicios.findById(12L)).thenReturn(Optional.of(viaje));
    }

    @Test
    void reintentoDeLaMismaNotaDevuelveIdOriginalSinRecalcularNiGuardar() {
        Valoracion existente = Valoracion.builder().id(45L).servicio(viaje).taxista(taxista)
                .puntuacion(5).comentario("Original").build();
        when(valoraciones.findByServicioId(12L)).thenReturn(Optional.of(existente));
        var resultado = servicio.registrarValoracion(7L, solicitud(5));
        assertEquals(45L, resultado.valoracionId());
        assertEquals(5, resultado.puntuacionRegistrada());
        assertEquals(2, taxista.getTotalValoraciones());
        assertEquals(new BigDecimal("4.50"), taxista.getValoracionPromedio());
        assertEquals("Original", existente.getComentario());
        verify(valoraciones, never()).save(any());
    }

    @Test
    void otraPuntuacionNoSobrescribeLaExistente() {
        when(valoraciones.findByServicioId(12L)).thenReturn(Optional.of(Valoracion.builder()
                .id(45L).servicio(viaje).taxista(taxista).puntuacion(5).build()));
        assertThrows(ConflictoEstadoException.class,
                () -> servicio.registrarValoracion(7L, solicitud(4)));
        assertEquals(2, taxista.getTotalValoraciones());
        verify(valoraciones, never()).save(any());
    }

    @Test
    void primeraValoracionActualizaUnaSolaVezYSePuedeRecuperarLuego() {
        when(valoraciones.findByServicioId(12L)).thenReturn(Optional.empty());
        when(valoraciones.save(any())).thenAnswer(invocacion -> {
            Valoracion nueva = invocacion.getArgument(0);
            nueva.setId(45L);
            when(valoraciones.findByServicioId(12L)).thenReturn(Optional.of(nueva));
            return nueva;
        });
        assertEquals(45L, servicio.registrarValoracion(7L, solicitud(5)).valoracionId());
        assertEquals(45L, servicio.registrarValoracion(7L, solicitud(5)).valoracionId());
        assertEquals(3, taxista.getTotalValoraciones());
        assertEquals(new BigDecimal("4.67"), taxista.getValoracionPromedio());
        verify(valoraciones, times(1)).save(any());
    }

    @Test
    void noRecuperaValoracionesDeViajesNoFinalizadosODelTaxistaAjeno() {
        viaje.setEstado(EstadoServicio.CANCELADO);
        assertThrows(ConflictoEstadoException.class,
                () -> servicio.registrarValoracion(7L, solicitud(5)));
        viaje.setEstado(EstadoServicio.FINALIZADO);
        viaje.setTaxista(Taxista.builder().id(9L).build());
        assertThrows(ReglaNegocioException.class,
                () -> servicio.registrarValoracion(7L, solicitud(5)));
        verifyNoInteractions(valoraciones);
    }

    private ValoracionRequest solicitud(int puntuacion) {
        var solicitud = new ValoracionRequest();
        solicitud.setServicioId(12L);
        solicitud.setPuntuacion(puntuacion);
        solicitud.setComentario("Reintento");
        return solicitud;
    }
}
