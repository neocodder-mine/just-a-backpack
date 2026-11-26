package dev.justabackpack;

import com.google.common.primitives.Ints;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

final class BackpackStyle {
    static final int JO_39_ID = 2;
    static final int STRAWBERRY_ID = 3;
    static final int FIRST_CUSTOM_ID = 65536;
    // Keep file-based IDs identical to the 1.21.1 version.
    static final int MAX_ID = (1 << 24) - 1;

    private BackpackStyle() {}

    static int idOf(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        String style = data.getString(0);
        if (style != null) {
            Integer id = Ints.tryParse(style);
            return id == null || id == 1 ? 0 : id;
        }

        // Older versions stored the model ID as a number.
        Float oldStyle = data.getFloat(0);
        int id = oldStyle == null ? 0 : oldStyle.intValue();
        return id == 1 ? 0 : id;
    }

    static void apply(ItemStack stack, int id) {
        if (id == 0) {
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(Integer.toString(id)), List.of()));
        }
    }
}
