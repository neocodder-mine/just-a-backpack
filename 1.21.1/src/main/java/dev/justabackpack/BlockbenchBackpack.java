package dev.justabackpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.util.GsonHelper;

final class BlockbenchBackpack {
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TEXTURE_SIZE = 1024;
    private static final long MAX_MODEL_PIXELS = 4L * 1024 * 1024;
    private static final String PNG_PREFIX = "data:image/png;base64,";
    private static final List<String> DIRECTIONS = List.of("north", "south", "east", "west", "up", "down");

    record Converted(byte[] model, List<byte[]> textures, long pixels) {}
    private record Texture(int index, float uvWidth, float uvHeight) {}

    private BlockbenchBackpack() {}

    static Converted read(Path file, String resourcePath) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            bytes = input.readNBytes(MAX_FILE_BYTES + 1);
        }
        if (bytes.length > MAX_FILE_BYTES) {
            throw new IOException("model exceeds 8 MiB");
        }
        var reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
        JsonObject project = JsonParser.parseReader(reader).getAsJsonObject();
        String format = GsonHelper.getAsString(GsonHelper.getAsJsonObject(project, "meta"), "model_format");
        // shortcut: vanilla 1.21.1 cuboids only; use a custom mesh loader if arbitrary geometry is needed.
        if (!format.equals("java_block") && !format.equals("free")) {
            throw new IOException("use a Java Block/Item or Generic Model project with cuboids");
        }
        JsonObject resolution = GsonHelper.getAsJsonObject(project, "resolution", new JsonObject());
        float width = GsonHelper.getAsFloat(resolution, "width", 16);
        float height = GsonHelper.getAsFloat(resolution, "height", 16);
        JsonArray entries = GsonHelper.getAsJsonArray(project, "textures");
        if (entries.isEmpty() || entries.size() > 16) {
            throw new IOException("expected between 1 and 16 embedded PNG textures");
        }

        List<byte[]> images = new ArrayList<>();
        Map<String, Texture> references = new HashMap<>();
        long pixels = 0;
        for (int i = 0; i < entries.size(); i++) {
            JsonObject entry = entries.get(i).getAsJsonObject();
            String source = GsonHelper.getAsString(entry, "source", "");
            if (!source.startsWith(PNG_PREFIX)) {
                throw new IOException("embed each texture as a PNG in the .bbmodel");
            }
            byte[] png = Base64.getDecoder().decode(source.substring(PNG_PREFIX.length()));
            pixels += validatePng(png, MAX_MODEL_PIXELS - pixels);
            float uvWidth = format.equals("free") ? GsonHelper.getAsFloat(entry, "uv_width", width) : width;
            float uvHeight = format.equals("free") ? GsonHelper.getAsFloat(entry, "uv_height", height) : height;
            Texture texture = new Texture(i, positive(uvWidth), positive(uvHeight));
            references.put(Integer.toString(i), texture);
            references.putIfAbsent(GsonHelper.getAsString(entry, "uuid", Integer.toString(i)), texture);
            references.putIfAbsent(GsonHelper.getAsString(entry, "id", Integer.toString(i)), texture);
            images.add(png);
        }

        JsonArray cubes = GsonHelper.getAsJsonArray(project, "elements");
        if (cubes.isEmpty() || cubes.size() > 512) {
            throw new IOException("expected between 1 and 512 cuboids");
        }
        JsonArray elements = new JsonArray();
        for (JsonElement value : cubes) {
            JsonObject cube = value.getAsJsonObject();
            if (GsonHelper.getAsBoolean(cube, "export", true)) {
                elements.add(convertCube(cube, references));
            }
        }
        if (elements.isEmpty()) {
            throw new IOException("no exported cuboids");
        }

        JsonObject model = new JsonObject();
        model.addProperty("parent", JustABackpack.MOD_ID + ":item/backpack_standard");
        model.add("textures", textureMap(resourcePath, images.size()));
        model.add("elements", elements);
        if (project.has("display")) {
            model.add("display", convertDisplay(project.getAsJsonObject("display")));
        }
        String json = model.toString();
        return new Converted(json.getBytes(StandardCharsets.UTF_8), List.copyOf(images), pixels);
    }

    static void validateGeometry(BackpackModelFiles.Model model) throws IOException {
        try {
            JsonObject json = JsonParser.parseString(new String(model.geometry(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject textures = textureMap(model.path(), model.textures().size());
            JsonArray cubes = GsonHelper.getAsJsonArray(json, "elements");
            if (!Set.of("parent", "textures", "elements", "display").containsAll(json.keySet())
                    || !(JustABackpack.MOD_ID + ":item/backpack_standard").equals(GsonHelper.getAsString(json, "parent"))
                    || !textures.equals(json.get("textures")) || cubes.isEmpty() || cubes.size() > 512) {
                throw new IOException("invalid backpack model resources");
            }
            for (JsonElement value : cubes) {
                JsonObject cube = value.getAsJsonObject();
                if (!Set.of("from", "to", "shade", "rotation", "faces").containsAll(cube.keySet())) {
                    throw new IOException("unexpected cuboid properties");
                }
                var from = vector(cube, "from", 0);
                var to = vector(cube, "to", 0);
                for (int axis = 0; axis < 3; axis++) {
                    float min = from.get(axis).getAsFloat();
                    float max = to.get(axis).getAsFloat();
                    if (min < -16 || max > 32 || min > max) {
                        throw new IOException("cuboid coordinates exceed the Java model bounds");
                    }
                }
                if (cube.has("rotation")) {
                    JsonObject rotation = GsonHelper.getAsJsonObject(cube, "rotation");
                    vector(rotation, "origin", 0);
                    float angle = finite(GsonHelper.getAsFloat(rotation, "angle"));
                    if (!Set.of("x", "y", "z").contains(GsonHelper.getAsString(rotation, "axis"))
                            || (angle != 0 && Math.abs(angle) != 22.5F && Math.abs(angle) != 45F)) {
                        throw new IOException("invalid cuboid rotation");
                    }
                }
                JsonObject faces = GsonHelper.getAsJsonObject(cube, "faces");
                if (faces.size() == 0 || !DIRECTIONS.containsAll(faces.keySet())) {
                    throw new IOException("invalid cuboid faces");
                }
                for (var entry : faces.entrySet()) {
                    JsonObject face = entry.getValue().getAsJsonObject();
                    String texture = GsonHelper.getAsString(face, "texture");
                    JsonArray uv = GsonHelper.getAsJsonArray(face, "uv");
                    int turn = GsonHelper.getAsInt(face, "rotation", 0);
                    if (!Set.of("texture", "uv", "rotation").containsAll(face.keySet())
                            || !texture.startsWith("#tex_") || !textures.has(texture.substring(1))
                            || uv.size() != 4 || turn < 0 || turn >= 360 || turn % 90 != 0) {
                        throw new IOException("invalid face texture or UV");
                    }
                    for (var coordinate : uv) {
                        finite(coordinate.getAsFloat());
                    }
                }
            }
            if (json.has("display") && !json.get("display").equals(convertDisplay(json.getAsJsonObject("display")))) {
                throw new IOException("invalid display transforms");
            }
        } catch (RuntimeException error) {
            throw new IOException("invalid backpack geometry", error);
        }
    }

    static JsonObject textureMap(String resourcePath, int count) {
        JsonObject textures = new JsonObject();
        for (int i = 0; i < count; i++) {
            textures.addProperty("tex_" + i, JustABackpack.MOD_ID + ":" + resourcePath + "/texture_" + i);
        }
        textures.addProperty("particle", "#tex_0");
        return textures;
    }

    private static JsonObject convertDisplay(JsonObject display) throws IOException {
        JsonObject result = new JsonObject();
        for (String context : List.of("thirdperson_righthand", "thirdperson_lefthand",
                "firstperson_righthand", "firstperson_lefthand", "head", "gui", "ground", "fixed")) {
            if (display.has(context)) {
                JsonObject transforms = display.getAsJsonObject(context);
                JsonObject resultTransforms = new JsonObject();
                for (String key : List.of("rotation", "translation", "scale")) {
                    if (transforms.has(key)) {
                        resultTransforms.add(key, vector(transforms, key, 0));
                    }
                }
                result.add(context, resultTransforms);
            }
        }
        return result;
    }

    private static JsonObject convertCube(JsonObject cube, Map<String, Texture> textures) throws IOException {
        if (!GsonHelper.getAsString(cube, "type", "cube").equals("cube")) {
            throw new IOException("mesh elements are unsupported; use cuboids");
        }
        float inflate = GsonHelper.getAsFloat(cube, "inflate", 0);
        JsonObject element = new JsonObject();
        JsonArray from = vector(cube, "from", -inflate);
        JsonArray to = vector(cube, "to", inflate);
        for (int axis = 0; axis < 3; axis++) {
            float min = from.get(axis).getAsFloat();
            float max = to.get(axis).getAsFloat();
            if (min < -16 || max > 32 || min > max) {
                throw new IOException("cuboid coordinates exceed the Java model bounds");
            }
        }
        element.add("from", from);
        element.add("to", to);
        if (cube.has("shade")) {
            element.addProperty("shade", GsonHelper.getAsBoolean(cube, "shade"));
        }

        JsonArray angles = GsonHelper.getAsJsonArray(cube, "rotation", new JsonArray());
        if (!angles.isEmpty()) {
            JsonObject rotation = null;
            for (int axis = 0; axis < 3; axis++) {
                float angle = finite(angles.get(axis).getAsFloat());
                if (angle != 0) {
                    if (rotation != null || (Math.abs(angle) != 22.5F && Math.abs(angle) != 45.0F)) {
                        throw new IOException("cuboid rotation must use one axis and an angle of 0, ±22.5 or ±45 degrees");
                    }
                    rotation = new JsonObject();
                    rotation.add("origin", vector(cube, "origin", 0));
                    rotation.addProperty("axis", "xyz".substring(axis, axis + 1));
                    rotation.addProperty("angle", angle);
                    rotation.addProperty("rescale", GsonHelper.getAsBoolean(cube, "rescale", false));
                }
            }
            if (rotation != null) {
                element.add("rotation", rotation);
            }
        }

        JsonObject faces = new JsonObject();
        JsonObject inputFaces = GsonHelper.getAsJsonObject(cube, "faces");
        for (String direction : DIRECTIONS) {
            JsonObject face = GsonHelper.getAsJsonObject(inputFaces, direction, null);
            if (face == null || !GsonHelper.getAsBoolean(face, "enabled", true)) {
                continue;
            }
            JsonElement reference = face.get("texture");
            if (reference != null && reference.isJsonNull()) {
                continue;
            }
            String key = reference == null ? "0" : reference.getAsString();
            Texture texture = textures.get(key.startsWith("#") ? key.substring(1) : key);
            if (texture == null) {
                throw new IOException("a face references a missing texture");
            }
            JsonArray inputUv = GsonHelper.getAsJsonArray(face, "uv");
            JsonArray uv = new JsonArray();
            for (int i = 0; i < 4; i++) {
                float unit = i % 2 == 0 ? texture.uvWidth() : texture.uvHeight();
                uv.add(finite(inputUv.get(i).getAsFloat() * 16 / unit));
            }
            JsonObject output = new JsonObject();
            output.add("uv", uv);
            output.addProperty("texture", "#tex_" + texture.index());
            int rotation = Math.floorMod(GsonHelper.getAsInt(face, "rotation", 0), 360);
            if (rotation % 90 != 0) {
                throw new IOException("face rotation must be a multiple of 90 degrees");
            }
            output.addProperty("rotation", rotation);
            faces.add(direction, output);
        }
        if (faces.isEmpty()) {
            throw new IOException("cuboid has no textured faces");
        }
        element.add("faces", faces);
        return element;
    }

    private static JsonArray vector(JsonObject object, String key, float offset) throws IOException {
        JsonArray input = GsonHelper.getAsJsonArray(object, key);
        if (input.size() != 3) {
            throw new IOException("invalid " + key + " vector");
        }
        JsonArray output = new JsonArray();
        for (JsonElement coordinate : input) {
            output.add(finite(coordinate.getAsFloat() + offset));
        }
        return output;
    }

    private static float positive(float value) throws IOException {
        if (value <= 0) {
            throw new IOException("UV size must be positive");
        }
        return finite(value);
    }

    private static float finite(float value) throws IOException {
        if (!Float.isFinite(value)) {
            throw new IOException("model coordinates must be finite");
        }
        return value;
    }

    static long validatePng(byte[] png, long remainingPixels) throws IOException {
        if (png.length < 24) {
            throw new IOException("truncated embedded PNG");
        }
        ByteBuffer header = ByteBuffer.wrap(png);
        if (header.getLong() != 0x89504e470d0a1a0aL || header.getInt() != 13 || header.getInt() != 0x49484452) {
            throw new IOException("invalid embedded PNG");
        }
        int width = header.getInt();
        int height = header.getInt();
        if (width <= 0 || height <= 0 || width > MAX_TEXTURE_SIZE || height > MAX_TEXTURE_SIZE) {
            throw new IOException("textures must be at most 1024×1024 pixels");
        }
        long pixels = (long) width * height;
        if (pixels > remainingPixels) {
            throw new IOException("texture pixel budget exceeded");
        }
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IOException("could not decode embedded PNG");
            }
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                reader.read(0);
            } finally {
                reader.dispose();
            }
        }
        return pixels;
    }
}
