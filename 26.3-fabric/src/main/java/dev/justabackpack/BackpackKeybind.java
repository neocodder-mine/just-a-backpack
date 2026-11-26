package dev.justabackpack;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

final class BackpackKeybind {
    static void register() {
        var key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.justabackpack.open_backpack", InputConstants.Type.KEYBOARD, InputConstants.KEY_B,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "backpack"))));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            while (key.consumeClick()) {
                if (minecraft.player != null && minecraft.gui.screen() == null && !minecraft.player.isSpectator()
                        && ClientPlayNetworking.canSend(OpenBackpackPayload.INSTANCE.type())) {
                    ClientPlayNetworking.send(OpenBackpackPayload.INSTANCE);
                }
            }
        });
    }
}
