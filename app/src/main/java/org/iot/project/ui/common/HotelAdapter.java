package org.iot.project.ui.common;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import org.iot.project.databinding.ItemHotelCardBinding;
import org.iot.project.models.Hotel;
import org.iot.project.ui.components.HotelCardView;

import java.util.Collections;
import java.util.Set;

/**
 * Lista de hoteles, compartida por Inicio, Buscar, Recomendados y Favoritos.
 *
 * <p>Es la otra mitad de la reutilización de §58: la tarjeta se escribe una vez
 * y la lista que la contiene también. Las pantallas solo cambian lo que
 * necesitan —el precio, el corazón, si se muestra la disponibilidad—, no la
 * forma de la lista.
 *
 * <p>Usa {@link ListAdapter} con {@link DiffUtil} en vez de
 * {@code notifyDataSetChanged}: así la lista no parpadea al recargarse y las
 * tarjetas recicladas no arrastran los datos del hotel anterior.
 */
public class HotelAdapter extends ListAdapter<Hotel, HotelAdapter.HotelViewHolder> {

    /** Qué hace la pantalla cuando el usuario toca una tarjeta. */
    public interface OnHotelClickListener {
        void onHotelSeleccionado(@NonNull Hotel hotel);
    }

    private final OnHotelClickListener oyenteSeleccion;
    private HotelCardView.OnFavoriteClickListener oyenteFavorito;
    private boolean mostrarPrecio = true;
    private boolean mostrarServicios = true;
    /** IDs de hotel favoritos; se consulta al pintar cada tarjeta, no al tocar el corazón. */
    private Set<String> favoritos = Collections.emptySet();

    private static final DiffUtil.ItemCallback<Hotel> COMPARADOR =
            new DiffUtil.ItemCallback<Hotel>() {
                @Override
                public boolean areItemsTheSame(@NonNull Hotel anterior, @NonNull Hotel nuevo) {
                    return anterior.getId().equals(nuevo.getId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Hotel anterior, @NonNull Hotel nuevo) {
                    return anterior.getNombre().equals(nuevo.getNombre())
                            && anterior.getRating() == nuevo.getRating()
                            && anterior.getPrecioDesde() == nuevo.getPrecioDesde()
                            && anterior.getServicios().size() == nuevo.getServicios().size();
                }
            };

    public HotelAdapter(@NonNull OnHotelClickListener oyenteSeleccion) {
        super(COMPARADOR);
        this.oyenteSeleccion = oyenteSeleccion;
    }

    public void setOnFavoriteClickListener(HotelCardView.OnFavoriteClickListener oyente) {
        this.oyenteFavorito = oyente;
    }

    public void setMostrarPrecio(boolean mostrarPrecio) {
        this.mostrarPrecio = mostrarPrecio;
    }

    /** La portada oculta los servicios para dejar la tarjeta más editorial. */
    public void setMostrarServicios(boolean mostrarServicios) {
        this.mostrarServicios = mostrarServicios;
    }

    /**
     * Actualiza qué tarjetas se ven como favoritas, sin reordenar ni volver a
     * pedir la lista: solo repinta el corazón de las que ya están en pantalla.
     */
    public void setFavoritos(@NonNull Set<String> favoritos) {
        if (this.favoritos.equals(favoritos)) return;
        this.favoritos = favoritos;
        notifyItemRangeChanged(0, getItemCount());
    }

    @NonNull
    @Override
    public HotelViewHolder onCreateViewHolder(@NonNull ViewGroup padre, int viewType) {
        return new HotelViewHolder(ItemHotelCardBinding.inflate(
                LayoutInflater.from(padre.getContext()), padre, false));
    }

    @Override
    public void onBindViewHolder(@NonNull HotelViewHolder holder, int posicion) {
        holder.bind(getItem(posicion));
    }

    class HotelViewHolder extends RecyclerView.ViewHolder {

        private final ItemHotelCardBinding binding;

        HotelViewHolder(@NonNull ItemHotelCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.hotelCard.setOnClickListener(v -> {
                int posicion = getBindingAdapterPosition();
                if (posicion != RecyclerView.NO_POSITION) {
                    oyenteSeleccion.onHotelSeleccionado(getItem(posicion));
                }
            });
        }

        void bind(@NonNull Hotel hotel) {
            binding.hotelCard.bind(hotel);
            binding.hotelCard.setMostrarPrecio(mostrarPrecio);
            binding.hotelCard.setMostrarServicios(mostrarServicios);
            binding.hotelCard.setEsFavorito(favoritos.contains(hotel.getId()));
            binding.hotelCard.setOnFavoriteClickListener(oyenteFavorito);
        }
    }
}
