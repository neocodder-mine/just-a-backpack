package dev.justabackpack;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackModelReceiver {
    private static Session session;

    private BackpackModelReceiver() {}

    static boolean multiplayer() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && !connection.getConnection().isMemoryConnection();
    }

    static boolean uploadsAllowed() {
        return session != null && session.uploads;
    }

    static List<BackpackModels.Style> selectableStyles() {
        if (session == null) {
            return List.of();
        }
        List<BackpackModels.Style> styles = new ArrayList<>();
        session.models.values().forEach(entry -> {
            if (entry.selectable) styles.add(entry.style);
        });
        return styles;
    }

    static BackpackModels.Style style(int id) {
        Entry entry = session == null ? null : session.models.get(id);
        return entry == null ? null : entry.style;
    }

    static BakedModel model(int id) {
        Entry entry = session == null ? null : session.models.get(id);
        return entry == null ? null : entry.variant.model();
    }

    static void options(BackpackModelNetwork.Options options, Connection connection) {
        if (session == null || session.connection != connection) {
            clear();
            session = new Session(connection);
        }
        session.uploads = options.uploads();
    }

    static void receive(BackpackModelNetwork.Download packet, Connection connection) {
        Session current = session;
        if (current == null || current.connection != connection) {
            return;
        }
        if (packet.offset() == 0) {
            if (current.download != null || packet.total() <= 0 || packet.total() > BackpackModelNetwork.MAX_UPLOAD_BYTES
                    || current.bytes + packet.total() > BackpackModelNetwork.MAX_CLIENT_BYTES
                    || current.ids.size() >= BackpackModelNetwork.MAX_CLIENT_MODELS
                    || (packet.style() >= 0 && (packet.style() < BackpackStyle.FIRST_CUSTOM_ID || packet.style() > BackpackStyle.MAX_ID))
                    || !current.ids.add(packet.style())) {
                return;
            }
            current.bytes += packet.total();
            current.download = new Download(packet.style(), packet.selectable(), new byte[packet.total()]);
        }
        Download download = current.download;
        if (download == null) {
            return;
        }
        if (packet.style() != download.id || packet.selectable() != download.selectable
                || packet.total() != download.bytes.length || packet.offset() != download.received
                || packet.bytes().length == 0 || packet.bytes().length > download.bytes.length - download.received) {
            current.download = null;
            return;
        }
        System.arraycopy(packet.bytes(), 0, download.bytes, download.received, packet.bytes().length);
        download.received += packet.bytes().length;
        if (download.received == download.bytes.length) {
            current.download = null;
            // Decode one model at a time, then upload only its textures on the render thread.
            current.work = current.work.thenApplyAsync(ignored -> prepare(current, download), Util.backgroundExecutor())
                    .handleAsync((prepared, error) -> {
                        if (error != null) {
                            LogUtils.getLogger().warn("Skipping a backpack model from the server", error);
                        } else if (prepared != null) {
                            if (session == current && current.connection.isConnected()) {
                                install(current, download, prepared);
                            } else {
                                prepared.discard();
                            }
                        }
                        return null;
                    }, Minecraft.getInstance());
        }
    }

    private static LiveBackpackRenderer.Prepared prepare(Session current, Download download) {
        if (!current.connection.isConnected()) {
            return null;
        }
        try {
            var models = BackpackModelFiles.decode(download.bytes);
            if (models.size() != 1 || download.id >= 0 && models.getFirst().id() != download.id) {
                throw new IOException("wrong backpack model ID");
            }
            var model = models.getFirst();
            long pixels = BackpackModelFiles.pixelCount(model);
            if (current.pixels + pixels > BackpackModelNetwork.MAX_CLIENT_PIXELS) {
                throw new IOException("backpack texture budget exceeded");
            }
            var prepared = LiveBackpackRenderer.prepare(download.id, model);
            current.pixels += pixels;
            return prepared;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static void install(Session current, Download download, LiveBackpackRenderer.Prepared prepared) {
        try {
            var variant = prepared.upload();
            current.models.put(download.id, new Entry(
                    new BackpackModels.Style(download.id, Component.literal(prepared.name()), false),
                    variant, download.selectable));
        } catch (RuntimeException error) {
            LogUtils.getLogger().warn("Could not upload backpack textures", error);
        }
    }

    static void selectLocal(BackpackMenu menu, int localId) {
        var minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        Session current = session;
        if (current == null || !current.uploads || connection == null
                || connection.getConnection() != current.connection || !connection.hasChannel(BackpackModelNetwork.Upload.TYPE)) {
            return;
        }
        Integer published = current.published.get(localId);
        if (published != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, published);
            return;
        }
        if (current.pending != null) {
            return;
        }
        var local = BackpackModels.localModel(localId);
        if (local == null) {
            return;
        }
        try {
            byte[] bytes = BackpackModelFiles.encode(List.of(local));
            if (bytes.length <= BackpackModelNetwork.MAX_UPLOAD_BYTES) {
                current.pending = new Pending(menu.containerId, localId, bytes);
            } else {
                uploadFailed();
            }
        } catch (IOException error) {
            uploadFailed();
        }
    }

    static void result(BackpackModelNetwork.Result result, Connection connection) {
        if (session != null && session.connection == connection && session.pending != null
                && session.pending.localId == result.localId()) {
            session.pending = null;
            if (result.styleId() < 0) {
                session.published.put(result.localId(), result.styleId());
            } else {
                uploadFailed();
            }
        }
    }

    private static void uploadFailed() {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.translatable("network.justabackpack.upload_failed"), true);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (session == null) {
            return;
        }
        if (!session.connection.isConnected()) {
            clear();
            return;
        }
        Pending upload = session.pending;
        if (upload == null) {
            return;
        }
        if (Util.getMillis() - upload.startedAt > 20_000L) {
            session.pending = null;
            uploadFailed();
            return;
        }
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null && connection.getConnection() == session.connection) {
            for (int i = 0; i < 4 && upload.sent < upload.bytes.length; i++) {
                int end = Math.min(upload.sent + BackpackModelNetwork.UPLOAD_CHUNK, upload.bytes.length);
                connection.send(new BackpackModelNetwork.Upload(upload.menu, upload.localId, upload.sent,
                        upload.bytes.length, Arrays.copyOfRange(upload.bytes, upload.sent, end)));
                upload.sent = end;
            }
        }
    }

    private static void clear() {
        if (session != null) {
            session.models.values().forEach(entry -> entry.variant.release());
            session = null;
        }
    }

    private record Entry(BackpackModels.Style style, LiveBackpackRenderer.Variant variant, boolean selectable) {}

    private static final class Session {
        private final Connection connection;
        private final Map<Integer, Entry> models = new LinkedHashMap<>();
        private final Set<Integer> ids = new HashSet<>();
        private final Map<Integer, Integer> published = new HashMap<>();
        private CompletableFuture<Void> work = CompletableFuture.completedFuture(null);
        private boolean uploads;
        private long bytes;
        private long pixels;
        private Download download;
        private Pending pending;

        private Session(Connection connection) { this.connection = connection; }
    }

    private static final class Download {
        private final int id;
        private final boolean selectable;
        private final byte[] bytes;
        private int received;

        private Download(int id, boolean selectable, byte[] bytes) {
            this.id = id;
            this.selectable = selectable;
            this.bytes = bytes;
        }
    }

    private static final class Pending {
        private final int menu;
        private final int localId;
        private final byte[] bytes;
        private final long startedAt = Util.getMillis();
        private int sent;

        private Pending(int menu, int localId, byte[] bytes) {
            this.menu = menu;
            this.localId = localId;
            this.bytes = bytes;
        }
    }
}
