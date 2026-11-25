package dev.justabackpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackModels {
    private static final String BASE_MODEL = JustABackpack.MOD_ID + ":item/backpack_standard_mesh";
    private static final Component STUDIO = Component.literal("MIRROR Studio");
    private static final Style STANDARD = builtIn(0, "standard");
    private static final Style JO_39 = builtIn(BackpackStyle.JO_39_ID, "jo_39");
    private static final Style STRAWBERRY = builtIn(BackpackStyle.STRAWBERRY_ID, "strawberry", Component.literal("aspberry"));
    private static final List<Style> BUILT_INS = List.of(STANDARD, JO_39, STRAWBERRY);
    private static final Map<Integer, Style> BUILT_INS_BY_ID = Map.of(
            STANDARD.id(), STANDARD, JO_39.id(), JO_39, STRAWBERRY.id(), STRAWBERRY);
    private static Catalog catalog = new Catalog(BUILT_INS, BUILT_INS_BY_ID, Map.of());

    record Details(Component author, Component description) {}

    record Style(int id, Component label, boolean localUpload, Details details) {
        Style(int id, Component label, boolean localUpload) {
            this(id, label, localUpload, null);
        }
    }

    private static Style builtIn(int id, String name) {
        return builtIn(id, name, STUDIO);
    }

    private static Style builtIn(int id, String name, Component author) {
        String key = "gui.justabackpack.style." + name;
        return new Style(id, Component.translatable(key), false,
                new Details(author, Component.translatable(key + ".description")));
    }
    record Catalog(List<Style> styles, Map<Integer, Style> byId, Map<ResourceLocation, byte[]> resources) {}

    private static class Startup {
        private static final List<BackpackModelFiles.Model> MODELS = localModels(BackpackModelFiles.folder());
        private static final Catalog CATALOG = createCatalog(MODELS);
    }

    static List<Style> styles() {
        if (!BackpackModelReceiver.multiplayer()) {
            return catalog.styles();
        }
        List<Style> styles = new ArrayList<>(BUILT_INS);
        styles.addAll(BackpackModelReceiver.selectableStyles());
        if (BackpackModelReceiver.uploadsAllowed()) {
            for (Style style : catalog.styles()) {
                if (style.id() >= BackpackStyle.FIRST_CUSTOM_ID) {
                    styles.add(new Style(style.id(), style.label(), true));
                }
            }
        }
        return List.copyOf(styles);
    }

    static Style resolve(int id) {
        Style received = BackpackModelReceiver.style(id);
        if (received != null) {
            return received;
        }
        var styles = BackpackModelReceiver.multiplayer() ? BUILT_INS_BY_ID : catalog.byId();
        return styles.getOrDefault(id, STANDARD);
    }

    static int vanillaStyle(int id) {
        var styles = BackpackModelReceiver.multiplayer() ? BUILT_INS_BY_ID : catalog.byId();
        return styles.getOrDefault(id, STANDARD).id();
    }

    static BackpackModelFiles.Model localModel(int id) {
        return Startup.MODELS.stream().filter(model -> model.id() == id).findFirst().orElse(null);
    }

    @SubscribeEvent
    public static void addResources(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES || event.isTrusted()) {
            return;
        }
        catalog = Startup.CATALOG;
        event.addRepositorySource(packs -> {
            Map<ResourceLocation, byte[]> resources = catalog.resources();
            if (!resources.isEmpty()) {
                packs.accept(BackpackResourcePack.create(
                        "local_models", "Just a Backpack models", PackType.CLIENT_RESOURCES, () -> resources));
            }
        });
    }

    private static List<BackpackModelFiles.Model> localModels(Path directory) {
        List<BackpackModelFiles.Model> validated = new ArrayList<>();
        for (var model : BackpackModelFiles.load(directory)) {
            try {
                BlockbenchBackpack.validateGeometry(model);
                BlockModel.fromString(new String(model.geometry(), StandardCharsets.UTF_8));
                validated.add(model);
            } catch (IOException | RuntimeException error) {
                LogUtils.getLogger().warn("Skipping backpack model {}: {}", model.name(), error.getMessage());
            }
        }
        return List.copyOf(validated);
    }

    private static Catalog createCatalog(List<BackpackModelFiles.Model> local) {
        var models = new LinkedHashMap<Integer, BackpackModelFiles.Model>();
        local.forEach(model -> models.put(model.id(), model));

        Map<Integer, Style> styles = new LinkedHashMap<>();
        BUILT_INS.forEach(style -> styles.put(style.id(), style));
        Map<ResourceLocation, byte[]> resources = new LinkedHashMap<>();
        for (var model : models.values()) {
            resources.put(resource("models/" + model.path() + ".json"), model.geometry());
            for (int i = 0; i < model.textures().size(); i++) {
                resources.put(resource("textures/" + model.path() + "/texture_" + i + ".png"), model.textures().get(i));
            }
            styles.put(model.id(), new Style(model.id(), Component.literal(model.name()), false));
        }

        if (!resources.isEmpty()) {
            JsonObject model = new JsonObject();
            model.addProperty("parent", BASE_MODEL);
            JsonArray overrides = new JsonArray();
            styles.keySet().stream().filter(id -> id != 0).sorted().forEach(id -> {
                JsonObject predicate = new JsonObject();
                predicate.addProperty(JustABackpack.MOD_ID + ":style", id);
                JsonObject override = new JsonObject();
                override.add("predicate", predicate);
                String path = switch (id) {
                    case BackpackStyle.JO_39_ID -> "item/backpack_jo_39";
                    case BackpackStyle.STRAWBERRY_ID -> "item/backpack_strawberry";
                    default -> models.get(id).path();
                };
                override.addProperty("model", resource(path).toString());
                overrides.add(override);
            });
            model.add("overrides", overrides);
            resources.put(resource("models/item/backpack.json"), model.toString().getBytes(StandardCharsets.UTF_8));
        }
        return new Catalog(List.copyOf(styles.values()), Map.copyOf(styles), Map.copyOf(resources));
    }

    private static ResourceLocation resource(String path) {
        return ResourceLocation.fromNamespaceAndPath(JustABackpack.MOD_ID, path);
    }
}
