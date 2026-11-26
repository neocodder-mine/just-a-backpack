package dev.justabackpack;

import com.mojang.logging.LogUtils;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector2f;
import org.joml.Vector3f;

final class BackpackMeshes {
    private static final List<String> BUILT_IN = List.of("backpack_standard_mesh", "backpack_jo_39", "backpack_strawberry");

    static void register() {
        PreparableModelLoadingPlugin.register(
                (state, executor) -> CompletableFuture.supplyAsync(() -> readMeshes(state.resourceManager()), executor),
                (meshes, context) -> context.modifyModelOnLoad().register((model, source) -> {
                    var quads = meshes.get(source.id());
                    return quads == null ? model : new MeshModel(model, quads);
                }));
    }

    private static Map<Identifier, List<Face>> readMeshes(ResourceManager resources) {
        var meshes = new HashMap<Identifier, List<Face>>();
        for (String name : BUILT_IN) {
            var id = Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, "item/" + name);
            try (var reader = resources.openAsReader(id.withPath("models/" + id.getPath() + ".obj"))) {
                meshes.put(id, read(reader));
            } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException error) {
                LogUtils.getLogger().error("Could not load backpack mesh {}", id, error);
            }
        }
        return meshes;
    }

    // The shipped OBJ meshes use a single texture and four indexed vertices per face.
    static List<Face> read(BufferedReader reader) throws IOException {
        var positions = new ArrayList<Vector3f>();
        var uv = new ArrayList<Vector2f>();
        var faces = new ArrayList<Face>();
        String line;
        while ((line = reader.readLine()) != null) {
            String[] fields = line.trim().split("\\s+");
            switch (fields[0]) {
                case "v" -> positions.add(new Vector3f(value(fields, 1), value(fields, 2), value(fields, 3)));
                case "vt" -> uv.add(new Vector2f(value(fields, 1), value(fields, 2)));
                case "f" -> {
                    if (fields.length != 5) {
                        throw new IOException("expected a quad");
                    }
                    var a = vertex(fields[1], positions, uv);
                    var b = vertex(fields[2], positions, uv);
                    var c = vertex(fields[3], positions, uv);
                    var d = vertex(fields[4], positions, uv);
                    var normal = b.position().sub(a.position(), new Vector3f())
                            .cross(c.position().sub(a.position(), new Vector3f()));
                    faces.add(new Face(a, b, c, d, Direction.getApproximateNearest(normal.x, normal.y, normal.z)));
                }
                default -> {}
            }
        }
        if (faces.isEmpty()) {
            throw new IOException("mesh contains no faces");
        }
        return List.copyOf(faces);
    }

    private static float value(String[] fields, int index) throws IOException {
        float value = Float.parseFloat(fields[index]);
        if (!Float.isFinite(value)) {
            throw new IOException("mesh contains a non-finite coordinate");
        }
        return value;
    }

    private static Vertex vertex(String face, List<Vector3f> positions, List<Vector2f> uv) {
        String[] fields = face.split("/");
        return new Vertex(positions.get(Integer.parseInt(fields[0]) - 1), uv.get(Integer.parseInt(fields[1]) - 1));
    }

    record Face(Vertex a, Vertex b, Vertex c, Vertex d, Direction direction) {}

    record Vertex(Vector3f position, Vector2f uv) {
        long atlasUv(BakedQuad.MaterialInfo material) {
            return UVPair.pack(material.sprite().getU(uv.x), material.sprite().getV(uv.y));
        }
    }

    private record MeshModel(UnbakedModel base, List<Face> faces) implements UnbakedModel {
        @Override public Boolean ambientOcclusion() { return base.ambientOcclusion(); }
        @Override public GuiLight guiLight() { return base.guiLight(); }
        @Override public ItemTransforms transforms() { return base.transforms(); }
        @Override public TextureSlots.Data textureSlots() { return base.textureSlots(); }
        @Override public Identifier parent() { return base.parent(); }

        @Override
        public UnbakedGeometry geometry() {
            return (textures, baker, state, model) -> {
                var sprite = baker.materials().resolveSlot(textures, "particle", model);
                var material = BakedQuad.MaterialInfo.of(sprite, sprite.sprite().transparency(), -1, null, 0);
                var quads = new QuadCollection.Builder();
                for (Face face : faces) {
                    quads.addUnculledFace(new BakedQuad(face.a.position(), face.b.position(), face.c.position(),
                            face.d.position(), face.a.atlasUv(material), face.b.atlasUv(material), face.c.atlasUv(material),
                            face.d.atlasUv(material), face.direction, material));
                }
                return quads.build();
            };
        }
    }
}
