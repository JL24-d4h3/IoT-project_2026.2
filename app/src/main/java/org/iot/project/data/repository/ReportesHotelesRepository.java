package org.iot.project.data.repository;

import androidx.annotation.NonNull;

import org.iot.project.core.ResultCallback;
import org.iot.project.models.Booking;

import java.util.List;

/** Lectura administrativa de las reservas de un hotel concreto. */
public interface ReportesHotelesRepository {
    void reservas(@NonNull String hotelId, @NonNull ResultCallback<List<Booking>> callback);
}
