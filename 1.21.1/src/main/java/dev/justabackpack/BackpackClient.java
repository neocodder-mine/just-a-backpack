package dev.justabackpack;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackClient {
    @SubscribeEvent
    public static void wrapBackpackModel(ModelEvent.ModifyBakingResult event) {
        event.getModels().computeIfPresent(LiveBackpackRenderer.BACKPACK,
                (location, model) -> LiveBackpackRenderer.wrap(model));
    }

    @SubscribeEvent
    public static void registerPlacedBackpackRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(JustABackpack.BACKPACK_BLOCK_ENTITY.get(), PlacedBackpackRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(JustABackpack.BACKPACK_MENU.get(), BackpackScreen::new);
    }

    @SubscribeEvent
    public static void registerStyleProperty(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(JustABackpack.BACKPACK.get(),
                ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, "style"),
                (stack, level, entity, seed) -> BackpackModels.vanillaStyle(BackpackStyle.idOf(stack))));
    }
}
