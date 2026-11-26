package dev.justabackpack;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

final class BackpackMenu extends ChestMenu {
    private static final int ROWS = 3;
    private final ItemStack backpack;
    private final Supplier<ItemStack> source;
    private final BackpackInventory contents;
    private final Runnable styleChanged;
    // Vanilla menu data packets carry signed shorts.
    private final DataSlot styleLow = DataSlot.standalone();
    private final DataSlot styleHigh = DataSlot.standalone();
    private boolean customizing;

    BackpackMenu(int id, Inventory inventory) {
        this(id, inventory, ItemStack.EMPTY, null);
    }

    BackpackMenu(int id, Inventory inventory, ItemStack backpack, Supplier<ItemStack> source) {
        this(id, inventory, backpack, source, new BackpackInventory(backpack, () -> {}), () -> {});
    }

    BackpackMenu(int id, Inventory inventory, ItemStack backpack, Supplier<ItemStack> source,
            BackpackInventory contents, Runnable styleChanged) {
        super(JustABackpack.BACKPACK_MENU, id, inventory, contents, ROWS);
        this.contents = contents;
        this.styleChanged = styleChanged;
        this.backpack = backpack;
        this.source = source;
        syncStyle(BackpackStyle.idOf(backpack));
        addDataSlot(styleLow);
        addDataSlot(styleHigh);
    }

    int selectedStyle() {
        return (styleHigh.get() << 16) | (styleLow.get() & 0xffff);
    }

    int selectionRevision() {
        return contents.styleRevision;
    }

    private void syncStyle(int style) {
        styleLow.set((short) style);
        styleHigh.set(style >>> 16);
    }

    void setCustomizing(boolean customizing) {
        this.customizing = customizing;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (source == null || !player.isAlive() || player.isSpectator() || !stillValid(player)
                || !BackpackModelNetwork.canSelect(player, button)) {
            return false;
        }
        BackpackStyle.apply(backpack, button);
        syncStyle(button);
        contents.styleRevision++;
        styleChanged.run();
        return true;
    }

    @Override
    public void broadcastChanges() {
        if (source != null) {
            int style = BackpackStyle.idOf(backpack);
            if (selectedStyle() != style) {
                syncStyle(style);
            }
        }
        super.broadcastChanges();
    }

    @Override
    protected Slot addSlot(Slot slot) {
        return super.addSlot(new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y) {
            @Override
            public boolean isActive() {
                return !customizing;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return slot.container instanceof Inventory || stack.getItem().canFitInsideContainerItems();
            }
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return source == null || (!backpack.isEmpty() && source.get() == backpack);
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        // Keep the backing stack in its original slot while the menu is open.
        if (source != null) {
            boolean swapsBackpack = type == ContainerInput.SWAP
                    && (Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND)
                    && player.getInventory().getItem(button) == backpack;
            if (swapsBackpack
                    || (slotId >= 0 && slotId < slots.size() && getSlot(slotId).getItem() == backpack)) {
                return;
            }
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return (source == null || slot.getItem() != backpack) && super.canTakeItemForPickAll(stack, slot);
    }

    static final class BackpackInventory extends SimpleContainer {
        private final ItemStack backpack;
        private final Runnable contentsChanged;
        // Placed backpacks share this inventory across everyone viewing them.
        private int styleRevision;

        BackpackInventory(ItemStack backpack, Runnable contentsChanged) {
            super(ROWS * 9);
            this.backpack = backpack;
            this.contentsChanged = contentsChanged;
            backpack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(getItems());
        }

        @Override
        public void setChanged() {
            if (!backpack.isEmpty()) {
                backpack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
                contentsChanged.run();
            }
            super.setChanged();
        }
    }
}
