package dev.justabackpack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class PlacedBackpack extends BlockEntity implements MenuProvider {
    private ItemStack stack = new ItemStack(JustABackpack.BACKPACK.get());
    private BackpackMenu.BackpackInventory inventory = new BackpackMenu.BackpackInventory(stack, this::setChanged);

    PlacedBackpack(BlockPos pos, BlockState state) {
        super(JustABackpack.BACKPACK_BLOCK_ENTITY.get(), pos, state);
    }

    ItemStack stack() {
        return stack;
    }

    void place(ItemStack source) {
        setStack(source.copyWithCount(1));
        updateStyle();
    }

    private void setStack(ItemStack stack) {
        this.stack = stack;
        inventory = new BackpackMenu.BackpackInventory(stack, this::setChanged);
    }

    private void updateStyle() {
        setChanged();
        if (level instanceof ServerLevel server) {
            BlockState state = getBlockState();
            BlockState updated = PlacedBackpackBlock.particleState(state, stack);
            if (updated != state) {
                server.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
            } else {
                server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && PlacedBackpackBlock.particleState(getBlockState(), stack) != getBlockState()) {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    @Override
    public Component getDisplayName() {
        return stack.getHoverName();
    }

    @Override
    public BackpackMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new BackpackMenu(id, playerInventory, stack,
                () -> player.level() == level && !isRemoved() && Container.stillValidBlockEntity(this, player)
                        ? stack : ItemStack.EMPTY,
                inventory, this::updateStyle);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("backpack", ItemStack.OPTIONAL_CODEC, stack);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        int style = input.getIntOr("style", Integer.MAX_VALUE);
        if (style != Integer.MAX_VALUE) {
            BackpackStyle.apply(stack, style);
        } else {
            ItemStack saved = input.read("backpack", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
            if (saved.is(JustABackpack.BACKPACK.get())) {
                setStack(saved.copyWithCount(1));
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("style", BackpackStyle.idOf(stack));
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
