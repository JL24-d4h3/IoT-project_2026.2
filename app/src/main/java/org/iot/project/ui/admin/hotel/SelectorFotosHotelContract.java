package org.iot.project.ui.admin.hotel;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.iot.project.data.firebase.HotelFirebase;
import java.util.List;
import java.util.function.IntSupplier;

/** Límite por lanzamiento compatible con la versión de Activity ya instalada. */
public final class SelectorFotosHotelContract extends ActivityResultContract<PickVisualMediaRequest, List<Uri>> {
    private final IntSupplier disponibles;
    public SelectorFotosHotelContract(IntSupplier disponibles) { this.disponibles = disponibles; }
    @NonNull @Override public Intent createIntent(@NonNull Context context, PickVisualMediaRequest request) {
        int limite = Math.max(2, Math.min(HotelFirebase.MAX_FOTOS, disponibles.getAsInt()));
        return new ActivityResultContracts.PickMultipleVisualMedia(limite).createIntent(context, request);
    }
    @Override public List<Uri> parseResult(int resultCode, @Nullable Intent intent) {
        return new ActivityResultContracts.PickMultipleVisualMedia(HotelFirebase.MAX_FOTOS).parseResult(resultCode, intent);
    }
}
