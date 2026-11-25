package dev.justabackpack;

import com.google.common.hash.Hashing;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

final class BackpackModelFiles {
    static final int MAX_TRANSFER_BYTES = 33 * 1024 * 1024;
    private static final int MAX_ASSET_BYTES = 32 * 1024 * 1024;
    private static final long MAX_PIXELS = 16L * 1024 * 1024;
    private static final int MAX_MODELS = 128;
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_MODEL_BYTES = 1024 * 1024;
    private static final int MAX_TEXTURE_BYTES = 8 * 1024 * 1024;
    private static final Logger LOGGER = LogUtils.getLogger();

    record Model(int id, String name, byte[] geometry, List<byte[]> textures) {
        String path() {
            return "item/local_backpacks/" + id;
        }
    }

    private BackpackModelFiles() {}

    static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve("Backpacks");
    }

    static List<Model> load(Path directory) {
        List<Model> models = new ArrayList<>();
        var ids = new HashSet<Integer>();
        long pixels = 0;
        long bytes = 0;
        try {
            Files.createDirectories(directory);
            try (var files = Files.list(directory)) {
                var candidates = files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".bbmodel"))
                        .sorted(Comparator.comparing(Path::getFileName)).toList();
                for (Path file : candidates) {
                    String filename = file.getFileName().toString();
                    String name = filename.substring(0, filename.length() - ".bbmodel".length());
                    try {
                        if (models.size() == MAX_MODELS) {
                            LOGGER.warn("Skipping remaining backpack models: {} models already loaded", MAX_MODELS);
                            break;
                        }
                        int id = idFor(name);
                        if (ids.contains(id)) {
                            throw new IOException("another file has the same model ID");
                        }
                        var data = BlockbenchBackpack.read(file, "item/local_backpacks/" + id);
                        long size = data.model().length + data.textures().stream().mapToLong(texture -> texture.length).sum();
                        if (data.model().length > MAX_MODEL_BYTES || pixels + data.pixels() > MAX_PIXELS
                                || bytes + size > MAX_ASSET_BYTES) {
                            throw new IOException("model or total import budget exceeded");
                        }
                        models.add(new Model(id, name, data.model(), data.textures()));
                        ids.add(id);
                        pixels += data.pixels();
                        bytes += size;
                    } catch (IOException | RuntimeException error) {
                        LOGGER.warn("Skipping backpack model {}: {}", filename, error.getMessage());
                    }
                }
            }
        } catch (IOException | UncheckedIOException error) {
            LOGGER.warn("Could not read backpack models: {}", error.getMessage());
        }
        LOGGER.info("Loaded {} backpack model(s) from {}", models.size(), directory);
        return List.copyOf(models);
    }

    // The wire format contains only the normalized cube JSON and PNGs.
    static byte[] encode(List<Model> models) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            output.writeInt(models.size());
            for (Model model : models) {
                output.writeUTF(model.name());
                writeBytes(output, model.geometry());
                output.writeInt(model.textures().size());
                for (byte[] texture : model.textures()) {
                    writeBytes(output, texture);
                }
            }
        }
        return bytes.toByteArray();
    }

    static List<Model> decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_TRANSFER_BYTES) {
            throw new IOException("model transfer is too large");
        }
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int count = checkedCount(input.readInt(), MAX_MODELS);
            List<Model> models = new ArrayList<>(count);
            var ids = new HashSet<Integer>();
            long pixels = 0;
            for (int i = 0; i < count; i++) {
                String name = input.readUTF();
                int id = idFor(name);
                if (!ids.add(id)) {
                    throw new IOException("duplicate model ID");
                }
                byte[] geometry = readBytes(input, MAX_MODEL_BYTES);
                int textureCount = checkedCount(input.readInt(), 16);
                List<byte[]> textures = new ArrayList<>(textureCount);
                for (int j = 0; j < textureCount; j++) {
                    byte[] texture = readBytes(input, MAX_TEXTURE_BYTES);
                    pixels += BlockbenchBackpack.validatePng(texture, MAX_PIXELS - pixels);
                    textures.add(texture);
                }
                models.add(new Model(id, name, geometry, List.copyOf(textures)));
            }
            if (input.available() != 0) {
                throw new IOException("unexpected trailing model data");
            }
            return List.copyOf(models);
        }
    }

    static long pixelCount(Model model) {
        return model.textures.stream().mapToLong(texture -> {
            var png = ByteBuffer.wrap(texture);
            return (long) png.getInt(16) * png.getInt(20);
        }).sum();
    }

    private static int idFor(String name) throws IOException {
        if (name.isBlank() || name.length() > MAX_NAME_LENGTH || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IOException("invalid model name");
        }
        return BackpackStyle.FIRST_CUSTOM_ID + Math.floorMod(
                Hashing.sha256().hashString(name, StandardCharsets.UTF_8).asInt(),
                BackpackStyle.MAX_ID - BackpackStyle.FIRST_CUSTOM_ID + 1);
    }

    private static int checkedCount(int count, int max) throws IOException {
        if (count <= 0 || count > max) {
            throw new IOException("invalid model transfer length");
        }
        return count;
    }

    private static void writeBytes(DataOutputStream output, byte[] bytes) throws IOException {
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static byte[] readBytes(DataInputStream input, int max) throws IOException {
        int length = checkedCount(input.readInt(), Math.min(max, input.available()));
        return input.readNBytes(length);
    }
}
