package com.taxi.gestion.repository;

import com.taxi.gestion.domain.Valoracion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ValoracionRepository extends JpaRepository<Valoracion, Long> {

    List<Valoracion> findByTaxistaIdOrderByFechaRegistroDesc(Long taxistaId);

    Optional<Valoracion> findByServicioId(Long servicioId);
}
