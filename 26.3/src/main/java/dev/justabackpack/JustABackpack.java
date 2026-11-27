package dev.justabackpack;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(JustABackpack.MOD_ID)
public final class JustABackpack {
    public static final String MOD_ID = "justabackpack";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    static final DeferredHolder<Block, PlacedBackpackBlock> BACKPACK_BLOCK =
            BLOCKS.registerBlock("backpack", PlacedBackpackBlock::new,
                    () -> BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL)
                            .noOcclusion().lightLevel(state -> state.getValue(PlacedBackpackBlock.LIT) ? PlacedBackpackBlock.STANDARD_LIGHT_LEVEL : 0));
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlacedBackpack>> BACKPACK_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("backpack",
                    () -> new BlockEntityType<>(PlacedBackpack::new, BACKPACK_BLOCK.get()));

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    static final DeferredItem<Item> BACKPACK =
            ITEMS.registerItem("backpack", BackpackItem::new, () -> new Item.Properties().stacksTo(1).overrideDescription("item.justabackpack.backpack"));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    static final DeferredHolder<MenuType<?>, MenuType<BackpackMenu>> BACKPACK_MENU =
            MENUS.register("backpack", () -> new MenuType<>(BackpackMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public JustABackpack(IEventBus modBus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.LOCAL, BackpackModelNetwork.CONFIG, "justabackpack-models.toml");
        MENUS.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::addCreativeTabContents);
        modBus.addListener(OpenBackpackPayload::register);
    }

    private void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            event.accept(BACKPACK.get());
        }
    }
}
