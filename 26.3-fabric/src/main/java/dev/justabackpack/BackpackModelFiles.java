package dev.justabackpack;

import com.google.common.hash.Hashing;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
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

    record Model(int id, String name, byte[] geometry, List<byte[]> textures, long pixels) {
        String path() {
            return "item/local_backpacks/" + id;
        }
    }

    private BackpackModelFiles() {}

    static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("Backpacks");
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
                        models.add(new Model(id, name, data.model(), data.textures(), data.pixels()));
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

    // Keep the leading count for compatibility with version 1 of the protocol.
    static byte[] encode(Model model) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            output.writeInt(1);
            output.writeUTF(model.name());
            writeBytes(output, model.geometry());
            output.writeInt(model.textures().size());
            for (byte[] texture : model.textures()) {
                writeBytes(output, texture);
            }
        }
        return bytes.toByteArray();
    }

    static Model decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_TRANSFER_BYTES) {
            throw new IOException("model transfer is too large");
        }
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (input.readInt() != 1) {
                throw new IOException("expected one backpack model");
            }

            String name = input.readUTF();
            int id = idFor(name);
            byte[] geometry = readBytes(input, MAX_MODEL_BYTES);
            int textureCount = checkedCount(input.readInt(), BlockbenchBackpack.MAX_TEXTURES);
            List<byte[]> textures = new ArrayList<>(textureCount);
            long pixels = 0;
            for (int i = 0; i < textureCount; i++) {
                byte[] texture = readBytes(input, MAX_TEXTURE_BYTES);
                pixels += BlockbenchBackpack.validatePng(texture, BlockbenchBackpack.MAX_MODEL_PIXELS - pixels);
                textures.add(texture);
            }
            if (input.available() != 0) {
                throw new IOException("unexpected trailing model data");
            }

            var model = new Model(id, name, geometry, List.copyOf(textures), pixels);
            BlockbenchBackpack.validateGeometry(model);
            return model;
        }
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
