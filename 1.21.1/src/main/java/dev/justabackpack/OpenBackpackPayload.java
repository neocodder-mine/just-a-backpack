package dev.justabackpack;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

enum OpenBackpackPayload implements CustomPacketPayload {
    INSTANCE;

    private static final String BACK_SLOT = "back";
    private static final Type<OpenBackpackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, "open_backpack"));

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, StreamCodec.unit(INSTANCE), OpenBackpackPayload::handle);
    }

    @Override
    public Type<OpenBackpackPayload> type() {
        return TYPE;
    }

    private static void handle(OpenBackpackPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()
                || !player.isAlive() || player.containerMenu != player.inventoryMenu) {
            return;
        }

        var curios = CuriosApi.getCuriosInventory(player).orElse(null);
        if (curios != null) {
            for (SlotResult equipped : curios.findCurios(BACK_SLOT)) {
                if (equipped.stack().is(JustABackpack.BACKPACK.get())) {
                    int slot = equipped.slotContext().index();
                    if (BackpackItem.open(player, () -> CuriosApi.getCuriosInventory(player)
                            .flatMap(inventory -> inventory.findCurio(BACK_SLOT, slot))
                            .map(SlotResult::stack).orElse(ItemStack.EMPTY))) {
                        return;
                    }
                }
            }
        }

        if (!BackpackItem.open(player, player.getInventory().selected)) {
            BackpackItem.open(player, Inventory.SLOT_OFFHAND);
        }
    }
}
