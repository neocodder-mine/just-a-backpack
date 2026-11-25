package dev.justabackpack;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.minecraft.resources.Identifier;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackKeybind {
    private static final KeyMapping OPEN_BACKPACK = new KeyMapping(
            "key.justabackpack.open_backpack", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KeyMapping.Category.register(Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "backpack")));

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_BACKPACK);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        while (OPEN_BACKPACK.consumeClick()) {
            if (minecraft.player != null && minecraft.gui.screen() == null && !minecraft.player.isSpectator()
                    && connection != null && connection.hasChannel(OpenBackpackPayload.INSTANCE.type())) {
                ClientPacketDistributor.sendToServer(OpenBackpackPayload.INSTANCE);
            }
        }
    }
}
