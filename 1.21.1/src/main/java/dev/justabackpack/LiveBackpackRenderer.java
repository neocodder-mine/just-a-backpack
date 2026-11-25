package dev.justabackpack;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

final class LiveBackpackRenderer {
    static final ModelResourceLocation BACKPACK = ModelResourceLocation.inventory(
            ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, "backpack"));

    private LiveBackpackRenderer() {}

    static BakedModel wrap(BakedModel original) {
        return new BakedModelWrapper<>(original) {
            private final ItemOverrides styles = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel fallback, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                    BakedModel live = BackpackModelReceiver.model(BackpackStyle.idOf(stack));
                    return live != null ? live : original.getOverrides().resolve(fallback, stack, level, entity, seed);
                }
            };
            @Override public ItemOverrides getOverrides() { return styles; }
        };
    }

    static Prepared prepare(int id, BackpackModelFiles.Model source) throws IOException {
        BlockbenchBackpack.validateGeometry(source);
        BlockModel geometry = BlockModel.fromString(new String(source.geometry(), StandardCharsets.UTF_8));
        List<Part> parts = new ArrayList<>();
        try {
            for (int index = 0; index < source.textures().size(); index++) {
                var location = ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID,
                        "live_backpacks/" + Integer.toUnsignedString(id) + "/" + index);
                NativeImage image = NativeImage.read(source.textures().get(index));
                try {
                    var size = new FrameSize(image.getWidth(), image.getHeight());
                    var contents = new SpriteContents(location, size, image, ResourceMetadata.EMPTY);
                    var sprite = new TextureAtlasSprite(location, contents, size.width(), size.height(), 0, 0) {
                        @Override
                        public float uvShrinkRatio() {
                            return 0.0F;
                        }
                    };
                    parts.add(new Part(location, image, sprite, new ArrayList<>()));
                } catch (RuntimeException error) {
                    image.close();
                    throw error;
                }
            }
            var bakery = new FaceBakery();
            for (var cube : geometry.getElements()) {
                for (var entry : cube.faces.entrySet()) {
                    var face = entry.getValue();
                    var part = parts.get(Integer.parseInt(face.texture().substring("#tex_".length())));
                    part.quads.add(bakery.bakeQuad(cube.from, cube.to, face, part.sprite, entry.getKey(),
                            BlockModelRotation.X0_Y0, cube.rotation, cube.shade));
                }
            }
            return new Prepared(source.name(), geometry.getTransforms(), List.copyOf(parts));
        } catch (IOException | RuntimeException error) {
            parts.forEach(part -> part.image.close());
            throw error;
        }
    }

    record Prepared(String name, ItemTransforms transforms, List<Part> parts) {
        void discard() {
            parts.forEach(part -> part.image.close());
        }

        Variant upload() {
            var minecraft = Minecraft.getInstance();
            var vanilla = minecraft.getModelManager().getModel(BACKPACK);
            var textures = minecraft.getTextureManager();
            List<ResourceLocation> registered = new ArrayList<>();
            List<BakedModel> passes = new ArrayList<>();
            try {
                for (Part part : parts) {
                    textures.register(part.location, new DynamicTexture(part.image));
                    registered.add(part.location);
                    if (!part.quads.isEmpty()) {
                        passes.add(new TexturePass(vanilla, List.copyOf(part.quads), part.location));
                    }
                }
            } catch (RuntimeException error) {
                registered.forEach(textures::release);
                parts.subList(registered.size(), parts.size()).forEach(part -> part.image.close());
                throw error;
            }

            BakedModel model = new BakedModelWrapper<>(vanilla) {
                @Override
                public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
                    ItemTransforms display = transforms.hasTransform(context) ? transforms : vanilla.getTransforms();
                    display.getTransform(context).apply(leftHand, pose);
                    return this;
                }

                @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return passes; }
            };
            return new Variant(model, List.copyOf(registered));
        }
    }

    record Variant(BakedModel model, List<ResourceLocation> textures) {
        void release() {
            var manager = Minecraft.getInstance().getTextureManager();
            textures.forEach(manager::release);
        }
    }

    private record Part(ResourceLocation location, NativeImage image, TextureAtlasSprite sprite, List<BakedQuad> quads) {}

    private static final class TexturePass extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> quads;
        private final List<RenderType> layers;

        TexturePass(BakedModel original, List<BakedQuad> quads, ResourceLocation texture) {
            super(original);
            this.quads = quads;
            layers = List.of(RenderType.entityTranslucent(texture));
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return side == null ? quads : List.of();
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return layers;
        }
    }
}
