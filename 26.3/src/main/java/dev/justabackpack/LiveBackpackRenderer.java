package dev.justabackpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

final class LiveBackpackRenderer {
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(CuboidModelElement.class, new CuboidModelElement.Deserializer())
            .registerTypeAdapter(CuboidFace.class, new CuboidFace.Deserializer())
            .registerTypeAdapter(ItemTransform.class, new ItemTransform.Deserializer())
            .registerTypeAdapter(ItemTransforms.class, new ItemTransforms.Deserializer())
            .create();
    private static final ModelBaker.Interner DIRECT = new ModelBaker.Interner() {
        @Override public Vector3fc vector(Vector3fc vector) { return vector; }
        @Override public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) { return material; }
    };

    private LiveBackpackRenderer() {}

    static Geometry parseGeometry(BackpackModelFiles.Model source) {
        var json = JsonParser.parseString(new String(source.geometry(), StandardCharsets.UTF_8)).getAsJsonObject();
        var cubes = new ArrayList<CuboidModelElement>();
        json.getAsJsonArray("elements").forEach(cube -> cubes.add(GSON.fromJson(cube, CuboidModelElement.class)));
        ItemTransforms transforms = json.has("display") ? GSON.fromJson(json.get("display"), ItemTransforms.class)
                : ItemTransforms.NO_TRANSFORMS;
        return new Geometry(List.copyOf(cubes), transforms);
    }

    static Prepared prepare(int id, BackpackModelFiles.Model source) throws IOException {
        BlockbenchBackpack.validateGeometry(source);
        Geometry geometry = parseGeometry(source);
        List<Part> parts = new ArrayList<>();
        try {
            for (int index = 0; index < source.textures().size(); index++) {
                var location = Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID,
                        "live_backpacks/" + Integer.toUnsignedString(id) + "/" + index);
                NativeImage image = NativeImage.read(source.textures().get(index));
                try {
                    var size = new FrameSize(image.getWidth(), image.getHeight());
                    var contents = new SpriteContents(location, size, image);
                    var sprite = new TextureAtlasSprite(location, contents, size.width(), size.height(), 0, 0, 0) {};
                    parts.add(new Part(location, image, sprite));
                } catch (RuntimeException error) {
                    image.close();
                    throw error;
                }
            }

            var builder = new QuadCollection.Builder();
            for (var cube : geometry.cubes()) {
                for (var entry : cube.faces().entrySet()) {
                    var face = entry.getValue();
                    var part = parts.get(Integer.parseInt(face.texture().substring("#tex_".length())));
                    var material = part.materialInfo();
                    builder.addUnculledFace(FaceBakery.bakeQuad(DIRECT, cube.from(), cube.to(),
                            face.uvs(), face.rotation(), material, entry.getKey(),
                            BlockModelRotation.IDENTITY, cube.rotation(), face.faceData()));
                }
            }
            return new Prepared(source.name(), geometry.transforms(), List.copyOf(parts), builder.build());
        } catch (IOException | RuntimeException error) {
            parts.forEach(part -> part.image.close());
            throw error;
        }
    }

    record Geometry(List<CuboidModelElement> cubes, ItemTransforms transforms) {}

    record Prepared(String name, ItemTransforms transforms, List<Part> parts, QuadCollection quads) {
        void discard() {
            parts.forEach(part -> part.image.close());
        }

        Variant upload() {
            var minecraft = Minecraft.getInstance();
            var textures = minecraft.getTextureManager();
            List<Identifier> registered = new ArrayList<>();
            try {
                for (Part part : parts) {
                    textures.register(part.location, new DynamicTexture(part.location::toString, part.image));
                    registered.add(part.location);
                }

                var standard = (BackpackItemModel) minecraft.getModelManager().getItemModel(BackpackItemModel.ID);
                var effective = mergeTransforms(transforms, standard.standard().transforms());
                var properties = new ModelRenderProperties(false, new Material.Baked(parts.getFirst().sprite, false), effective);
                var model = new CuboidItemModelWrapper(List.of(), quads, properties, new Matrix4f());
                return new Variant(new BackpackItemModel.Variant(model, quads, effective), List.copyOf(registered));
            } catch (RuntimeException error) {
                registered.forEach(textures::release);
                parts.subList(registered.size(), parts.size()).forEach(part -> part.image.close());
                throw error;
            }
        }
    }

    private static ItemTransforms mergeTransforms(ItemTransforms custom, ItemTransforms standard) {
        return new ItemTransforms(
                transform(custom, standard, ItemDisplayContext.THIRD_PERSON_LEFT_HAND),
                transform(custom, standard, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND),
                transform(custom, standard, ItemDisplayContext.FIRST_PERSON_LEFT_HAND),
                transform(custom, standard, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND),
                transform(custom, standard, ItemDisplayContext.HEAD),
                transform(custom, standard, ItemDisplayContext.GUI),
                transform(custom, standard, ItemDisplayContext.GROUND),
                transform(custom, standard, ItemDisplayContext.FIXED), standard.fixedFromBottom(), standard.moddedTransforms());
    }

    private static ItemTransform transform(ItemTransforms custom, ItemTransforms standard, ItemDisplayContext context) {
        ItemTransform value = custom.getTransform(context);
        return value == ItemTransform.NO_TRANSFORM ? standard.getTransform(context) : value;
    }

    record Variant(BackpackItemModel.Variant model, List<Identifier> textures) {
        void release() {
            var manager = Minecraft.getInstance().getTextureManager();
            textures.forEach(manager::release);
        }
    }

    private record Part(Identifier location, NativeImage image, TextureAtlasSprite sprite) {
        BakedQuad.MaterialInfo materialInfo() {
            var transparency = sprite.transparency();
            var vanilla = BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false),
                    transparency, -1, null, 0, false);
            boolean translucent = transparency.hasTranslucent();
            return new BakedQuad.MaterialInfo(sprite, vanilla.layer(),
                    translucent ? RenderTypes.itemTranslucent(location) : RenderTypes.itemCutout(location),
                    translucent ? RenderTypes.itemTranslucentGlint(location) : RenderTypes.itemCutoutGlint(location),
                    translucent ? RenderTypes.itemTranslucentGlintSpecial(location) : RenderTypes.itemCutoutGlintSpecial(location),
                    -1, null, 0, false);
        }
    }
}
