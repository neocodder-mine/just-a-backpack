package dev.justabackpack;

import eu.pb4.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

enum OpenBackpackPayload implements CustomPacketPayload {
    INSTANCE;

    static final String BACK_SLOT = "chest/back";
    private static final Type<OpenBackpackPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "open_backpack"));

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, StreamCodec.unit(INSTANCE));
        ServerPlayNetworking.registerGlobalReceiver(TYPE, OpenBackpackPayload::handle);
    }

    @Override
    public Type<OpenBackpackPayload> type() {
        return TYPE;
    }

    private static void handle(OpenBackpackPayload payload, ServerPlayNetworking.Context context) {
        var player = context.player();
        if (player.isSpectator() || !player.isAlive() || player.containerMenu != player.inventoryMenu) {
            return;
        }
        var trinkets = TrinketsApi.getAttachment(player);
        for (var slot : trinkets.equipped(JustABackpack.BACKPACK, false)) {
            var reference = slot.reference();
            if (reference.slot().equals(BACK_SLOT) && BackpackItem.open(player, () -> {
                var current = trinkets.getSlotAccess(reference);
                return current == null || !current.isValid() ? ItemStack.EMPTY : current.get();
            })) {
                return;
            }
        }

        if (!BackpackItem.open(player, player.getInventory().getSelectedSlot())) {
            BackpackItem.open(player, Inventory.SLOT_OFFHAND);
        }
    }
}
