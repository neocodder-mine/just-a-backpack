package dev.justabackpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;

@EventBusSubscriber(modid = JustABackpack.MOD_ID)
public final class BackpackRecipeConfig {
    private static final String FILE_NAME = "justabackpack-recipe.json";
    private static final String BACKPACK_ID = JustABackpack.MOD_ID + ":backpack";
    private static final int MAX_CONFIG_BYTES = 16 * 1024;
    private static final String DEFAULT_CONFIG = """
            {
              "pattern": [
                "BCB",
                "BAB",
                "BDB"
              ],
              "ingredients": {
                "A": "minecraft:chest",
                "B": "minecraft:leather",
                "C": "minecraft:string",
                "D": "minecraft:iron_ingot"
              }
            }
            """;
    private static Map<ResourceLocation, byte[]> lastValid;

    @SubscribeEvent
    public static void addRecipePack(AddPackFindersEvent event) {
        if (event.getPackType() == PackType.SERVER_DATA && !event.isTrusted()) {
            event.addRepositorySource(packs -> packs.accept(BackpackResourcePack.create(
                    "recipe_config", "Just a Backpack recipe", PackType.SERVER_DATA, BackpackRecipeConfig::resources)));
        }
    }

    private static synchronized Map<ResourceLocation, byte[]> resources() {
        Path file = FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
        try {
            lastValid = read(file);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("Could not load {}: {}. Using the {} backpack recipe.", file,
                    error.getMessage(), lastValid == null ? "default" : "last valid");
            if (lastValid == null) {
                lastValid = compile(GsonHelper.parse(DEFAULT_CONFIG));
            }
        }
        return lastValid;
    }

    static Map<ResourceLocation, byte[]> read(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.getParent());
            try {
                Files.writeString(file, DEFAULT_CONFIG, StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException ignored) {
                // Another server process already created the config.
            }
        }

        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_CONFIG_BYTES + 1);
            if (bytes.length > MAX_CONFIG_BYTES) {
                throw new IOException("recipe config exceeds 16 KiB");
            }
            return compile(GsonHelper.parse(new String(bytes, StandardCharsets.UTF_8)));
        }
    }

    private static Map<ResourceLocation, byte[]> compile(JsonObject config) {
        JsonArray pattern = GsonHelper.getAsJsonArray(config, "pattern");
        JsonObject choices = GsonHelper.getAsJsonObject(config, "ingredients");
        if (pattern.isEmpty() || pattern.size() > 3) {
            throw new IllegalArgumentException("pattern must have 1 to 3 rows");
        }

        int width = 0;
        var symbols = new LinkedHashSet<String>();
        for (var entry : pattern) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("pattern rows must be strings");
            }
            String row = entry.getAsString();
            if (row.isEmpty() || row.length() > 3 || (width != 0 && row.length() != width)) {
                throw new IllegalArgumentException("pattern rows must have the same width, from 1 to 3");
            }
            width = row.length();
            for (int column = 0; column < width; column++) {
                char symbol = row.charAt(column);
                if (symbol != ' ') {
                    symbols.add(String.valueOf(symbol));
                }
            }
        }
        if (symbols.isEmpty()) {
            throw new IllegalArgumentException("pattern must contain at least one ingredient");
        }

        JsonObject keys = new JsonObject();
        String unlockItem = null;
        for (String symbol : symbols) {
            String value = GsonHelper.getAsString(choices, symbol);
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.ITEM.get(id) == Items.AIR) {
                throw new IllegalArgumentException("unknown item '" + value + "' for symbol '" + symbol + "'");
            }
            JsonObject ingredient = new JsonObject();
            ingredient.addProperty("item", id.toString());
            keys.add(symbol, ingredient);
            if (unlockItem == null || id.equals(ResourceLocation.withDefaultNamespace("chest"))) {
                unlockItem = id.toString();
            }
        }

        JsonObject recipe = new JsonObject();
        recipe.addProperty("type", "minecraft:crafting_shaped");
        recipe.addProperty("category", "equipment");
        recipe.add("pattern", pattern);
        recipe.add("key", keys);
        JsonObject result = new JsonObject();
        result.addProperty("id", BACKPACK_ID);
        result.addProperty("count", 1);
        recipe.add("result", result);

        JsonObject advancement = GsonHelper.parse("""
                {
                  "parent": "minecraft:recipes/root",
                  "criteria": {
                    "has_ingredient": {
                      "trigger": "minecraft:inventory_changed",
                      "conditions": { "items": [] }
                    },
                    "has_the_recipe": {
                      "trigger": "minecraft:recipe_unlocked",
                      "conditions": {}
                    }
                  },
                  "requirements": [["has_the_recipe", "has_ingredient"]],
                  "rewards": { "recipes": [] }
                }
                """);
        JsonObject criteria = advancement.getAsJsonObject("criteria");
        JsonObject item = new JsonObject();
        item.addProperty("items", unlockItem);
        criteria.getAsJsonObject("has_ingredient").getAsJsonObject("conditions").getAsJsonArray("items").add(item);
        criteria.getAsJsonObject("has_the_recipe").getAsJsonObject("conditions").addProperty("recipe", BACKPACK_ID);
        advancement.getAsJsonObject("rewards").getAsJsonArray("recipes").add(BACKPACK_ID);

        return Map.of(
                ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, "recipe/backpack.json"),
                recipe.toString().getBytes(StandardCharsets.UTF_8),
                ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, "advancement/recipes/equipment/backpack.json"),
                advancement.toString().getBytes(StandardCharsets.UTF_8));
    }
}
