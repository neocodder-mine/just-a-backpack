package dev.justabackpack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackClient {
    @SubscribeEvent
    public static void registerItemModel(RegisterItemModelsEvent event) {
        event.register(BackpackItemModel.TYPE, BackpackItemModel.Unbaked.CODEC);
    }

    @SubscribeEvent
    public static void registerPlacedBackpackRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(JustABackpack.BACKPACK_BLOCK_ENTITY.get(), PlacedBackpackRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(JustABackpack.BACKPACK_MENU.get(), BackpackScreen::new);
    }
}
