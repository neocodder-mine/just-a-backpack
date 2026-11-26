package dev.justabackpack;

import eu.pb4.trinkets.api.client.TrinketRendererRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;

public final class BackpackClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BackpackItemModel.register();
        BackpackMeshes.register();
        BlockEntityRendererRegistry.register(JustABackpack.BACKPACK_BLOCK_ENTITY, PlacedBackpackRenderer::new);
        MenuScreens.register(JustABackpack.BACKPACK_MENU, BackpackScreen::new);
        TrinketRendererRegistry.registerRenderer(JustABackpack.BACKPACK, BackpackRenderer::new);
        LevelRenderEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register(PlacedBackpackRenderer::extractOutline);
        LevelRenderEvents.COLLECT_SUBMITS.register(PlacedBackpackRenderer::submitOutline);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, state) ->
                context.levelState().getData(PlacedBackpackRenderer.OUTLINE) == null);
        BackpackKeybind.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> BackpackModelReceiver.tick());
        ClientPlayNetworking.registerGlobalReceiver(BackpackModelNetwork.Download.TYPE, (packet, context) ->
                BackpackModelReceiver.receive(packet, context.player().connection.getConnection()));
        ClientPlayNetworking.registerGlobalReceiver(BackpackModelNetwork.Options.TYPE, (packet, context) ->
                BackpackModelReceiver.options(packet, context.player().connection.getConnection()));
        ClientPlayNetworking.registerGlobalReceiver(BackpackModelNetwork.Result.TYPE, (packet, context) ->
                BackpackModelReceiver.result(packet, context.player().connection.getConnection()));
    }
}
