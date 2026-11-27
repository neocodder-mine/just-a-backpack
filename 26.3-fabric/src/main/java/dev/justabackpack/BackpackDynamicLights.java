package dev.justabackpack;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.entity.luminance.EntityLuminance;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;
import eu.pb4.trinkets.api.TrinketsApi;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class BackpackDynamicLights implements DynamicLightsInitializer, EntityLuminance {
    private Type type;

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context) {
        type = Type.registerSimple(Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "carried_backpack"), this);
    }

    @Override
    public Type type() {
        return type;
    }

    @Override
    public int getLuminance(ItemLightSourceManager items, Entity entity) {
        if (!(entity instanceof Player player) || player.isSpectator()) {
            return 0;
        }
        if (isStandard(player.getMainHandItem()) || isStandard(player.getOffhandItem()) || hasStandardOnBack(player)) {
            return PlacedBackpackBlock.STANDARD_LIGHT_LEVEL;
        }
        return 0;
    }

    private static boolean hasStandardOnBack(Player player) {
        var back = TrinketsApi.getAttachment(player).getInventory(OpenBackpackPayload.BACK_SLOT);
        if (back == null) {
            return false;
        }
        for (int slot = 0; slot < back.getContainerSize(); slot++) {
            if (isStandard(back.getItem(slot))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStandard(ItemStack stack) {
        return stack.is(JustABackpack.BACKPACK) && BackpackStyle.idOf(stack) == 0;
    }
}
