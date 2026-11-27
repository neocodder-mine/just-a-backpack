package dev.justabackpack;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.entity.luminance.EntityLuminance;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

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
        var curios = CuriosApi.getCuriosInventory(player).orElse(null);
        if (curios == null) {
            return false;
        }
        for (var equipped : curios.findCurios(OpenBackpackPayload.BACK_SLOT)) {
            if (isStandard(equipped.stack())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStandard(ItemStack stack) {
        return stack.is(JustABackpack.BACKPACK.get()) && BackpackStyle.idOf(stack) == 0;
    }
}
