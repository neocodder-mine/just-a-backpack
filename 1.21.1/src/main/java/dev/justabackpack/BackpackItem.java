package dev.justabackpack;

import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class BackpackItem extends BlockItem {
    BackpackItem(Properties properties) {
        super(JustABackpack.BACKPACK_BLOCK.get(), properties);
    }

    @Override
    public String getDescriptionId() {
        return "item.justabackpack.backpack";
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        return player != null && player.isSecondaryUseActive() ? super.useOn(context) : InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack backpack = player.getItemInHand(hand);
        if (getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE).getType() != HitResult.Type.MISS
                || isLookingAtEntity(player)) {
            return InteractionResultHolder.pass(backpack);
        }

        if (player instanceof ServerPlayer serverPlayer) {
            int heldSlot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
            open(serverPlayer, heldSlot);
        }
        return InteractionResultHolder.sidedSuccess(backpack, level.isClientSide());
    }

    static boolean open(ServerPlayer player, int inventorySlot) {
        return open(player, () -> player.getInventory().getItem(inventorySlot));
    }

    static boolean open(ServerPlayer player, Supplier<ItemStack> source) {
        ItemStack backpack = source.get();
        if (!player.isAlive() || player.isSpectator() || !backpack.is(JustABackpack.BACKPACK.get())) {
            return false;
        }
        return player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new BackpackMenu(id, inventory, backpack, source),
                backpack.getHoverName())).isPresent();
    }

    private static boolean isLookingAtEntity(Player player) {
        double reach = player.entityInteractionRange();
        Vec3 eyes = player.getEyePosition();
        Vec3 offset = player.getLookAngle().scale(reach);
        return ProjectileUtil.getEntityHitResult(
                player, eyes, eyes.add(offset), player.getBoundingBox().expandTowards(offset).inflate(1.0),
                entity -> !entity.isSpectator() && entity.isPickable(), reach * reach) != null;
    }

    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return false;
    }
}
