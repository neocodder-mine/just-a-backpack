package dev.justabackpack;

import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class JustABackpack implements ModInitializer {
    public static final String MOD_ID = "justabackpack";
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MOD_ID, "backpack");

    static final PlacedBackpackBlock BACKPACK_BLOCK = Registry.register(BuiltInRegistries.BLOCK, ID,
            new PlacedBackpackBlock(BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL)
                    .noOcclusion().lightLevel(state -> state.getValue(PlacedBackpackBlock.LIT) ? PlacedBackpackBlock.STANDARD_LIGHT_LEVEL : 0)
                    .setId(ResourceKey.create(Registries.BLOCK, ID))));
    static final BlockEntityType<PlacedBackpack> BACKPACK_BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, new BlockEntityType<>(PlacedBackpack::new, Set.of(BACKPACK_BLOCK)));
    static final Item BACKPACK = Registry.register(BuiltInRegistries.ITEM, ID,
            new BackpackItem(new Item.Properties().stacksTo(1).setId(ResourceKey.create(Registries.ITEM, ID))
                    .overrideDescription("item.justabackpack.backpack")));
    static final MenuType<BackpackMenu> BACKPACK_MENU = Registry.register(BuiltInRegistries.MENU, ID,
            new MenuType<>(BackpackMenu::new, FeatureFlags.DEFAULT_FLAGS));

    @Override
    public void onInitialize() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(output -> output.accept(BACKPACK));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof PlacedBackpack backpack) {
                var state = backpack.getBlockState();
                if (PlacedBackpackBlock.styleState(state, backpack.stack()) != state) {
                    level.scheduleTick(backpack.getBlockPos(), BACKPACK_BLOCK, 1);
                }
            }
        });
        OpenBackpackPayload.register();
        BackpackModelNetwork.register();
    }
}
