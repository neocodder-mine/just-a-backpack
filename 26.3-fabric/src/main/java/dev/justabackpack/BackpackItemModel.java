package dev.justabackpack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;

record BackpackItemModel(Variant standard, Map<String, Variant> styles) implements ItemModel {
    static final Identifier ID = Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "backpack");
    static final Identifier TYPE = Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "style");

    static void register() {
        ItemModels.ID_MAPPER.put(TYPE, Unbaked.CODEC);
    }

    Variant resolve(ItemStack stack) {
        int style = BackpackStyle.idOf(stack);
        Variant received = BackpackModelReceiver.model(style);
        if (received != null) {
            return received;
        }
        return styles.getOrDefault(Integer.toString(BackpackModels.vanillaStyle(style)), standard);
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
            ItemDisplayContext context, ClientLevel level, ItemOwner owner, int seed) {
        resolve(item).model().update(output, item, resolver, context, level, owner, seed);
    }

    record Variant(ItemModel model, QuadCollection quads, ItemTransforms transforms) {}

    record Unbaked(Identifier standard, Map<String, Identifier> styles) implements ItemModel.Unbaked {
        static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Identifier.CODEC.fieldOf("standard").forGetter(Unbaked::standard),
                Codec.unboundedMap(Codec.STRING, Identifier.CODEC).fieldOf("styles").forGetter(Unbaked::styles)
        ).apply(instance, Unbaked::new));

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(standard);
            styles.values().forEach(resolver::markDependency);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transform) {
            var baked = new LinkedHashMap<String, Variant>();
            styles.forEach((style, model) -> baked.put(style, bakeVariant(context, transform, model)));
            return new BackpackItemModel(bakeVariant(context, transform, standard), Map.copyOf(baked));
        }

        private static Variant bakeVariant(ItemModel.BakingContext context, Matrix4fc transform, Identifier model) {
            var baker = context.blockModelBaker();
            var resolved = baker.getModel(model);
            var textures = resolved.getTopTextureSlots();
            var quads = resolved.bakeTopGeometry(textures, baker, BlockModelRotation.IDENTITY);
            var properties = ModelRenderProperties.fromResolvedModel(baker, resolved, textures);
            return new Variant(new CuboidItemModelWrapper(List.of(), quads, properties, transform), quads,
                    properties.transforms());
        }

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }
    }
}
