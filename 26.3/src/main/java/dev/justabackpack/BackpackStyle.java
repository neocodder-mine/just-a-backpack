package dev.justabackpack;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

final class BackpackStyle {
    static final int JO_39_ID = 2;
    static final int STRAWBERRY_ID = 3;
    static final int FIRST_CUSTOM_ID = 65536;
    // Built-in and file-based IDs must be represented exactly by vanilla's float predicate.
    static final int MAX_ID = (1 << 24) - 1;

    private BackpackStyle() {}

    static int idOf(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        int id = data.strings().isEmpty() ? (data.floats().isEmpty() ? 0 : data.floats().getFirst().intValue())
                : java.util.Objects.requireNonNullElse(com.google.common.primitives.Ints.tryParse(data.strings().getFirst()), 0);
        // ID 1 was the retired Field Pack style.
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
