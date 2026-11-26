package dev.justabackpack;

import com.google.common.hash.Hashing;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.player.Player;

public final class BackpackModelNetwork {
    private static final int DOWNLOAD_CHUNK = 256 * 1024;
    static final int UPLOAD_CHUNK = 24 * 1024;
    static final int MAX_UPLOAD_BYTES = 8 * 1024 * 1024;
    static final long MAX_PERSONAL_BYTES = 16L * 1024 * 1024;
    static final long MAX_PERSONAL_PIXELS = 8L * 1024 * 1024;
    static final long MAX_CLIENT_BYTES = BackpackModelFiles.MAX_TRANSFER_BYTES + MAX_PERSONAL_BYTES;
    static final long MAX_CLIENT_PIXELS = 24L * 1024 * 1024;
    static final int MAX_CLIENT_MODELS = 192;
    private static final int MAX_PERSONAL_MODELS = 64;
    private static final int MAX_PER_PLAYER = 8;
    private static final int MAX_SIMULTANEOUS_UPLOADS = 4;

    private static boolean allowUploads = true;

    private static boolean readUploadSetting() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("justabackpack-models.toml");
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, "# Allow players to publish their preferred local backpack models.\n"
                        + "allowPlayerModels = true\n", StandardOpenOption.CREATE_NEW);
            }
            try (var reader = Files.newBufferedReader(file)) {
                var settings = new Properties();
                settings.load(reader);
                var value = settings.getProperty("allowPlayerModels", "true").split("#", 2)[0].trim();
                if (value.equals("true") || value.equals("false")) {
                    return Boolean.parseBoolean(value);
                }
            }
            LogUtils.getLogger().warn("Expected true or false for allowPlayerModels in {}", file);
        } catch (IOException | IllegalArgumentException error) {
            LogUtils.getLogger().warn("Could not read backpack model settings from {}", file, error);
        }
        return false;
    }
    private static final Map<Integer, Asset> assets = new LinkedHashMap<>();
    private static final Map<UUID, UploadState> uploads = new HashMap<>();
    private static final Map<UUID, Integer> lastUpload = new HashMap<>();
    private static final Map<UUID, Peer> peers = new HashMap<>();
    private static final ArrayDeque<Peer> deliveryQueue = new ArrayDeque<>();
    private static long personalBytes;
    private static long personalPixels;
    private static int personalCount;

    private BackpackModelNetwork() {}

    private static void starting(MinecraftServer server) {
        reset();
        allowUploads = readUploadSetting();
        for (var model : BackpackModelFiles.load(BackpackModelFiles.folder())) {
            try {
                assets.put(model.id(), new Asset(model.id(), null, BackpackModelFiles.encode(model), null, 0));
            } catch (IOException error) {
                LogUtils.getLogger().warn("Could not serialize backpack model {}", model.name(), error);
            }
        }
    }

    private static void reset() {
        assets.clear();
        uploads.clear();
        lastUpload.clear();
        peers.clear();
        deliveryQueue.clear();
        personalBytes = 0;
        personalPixels = 0;
        personalCount = 0;
    }

    static void register() {
        var clientbound = PayloadTypeRegistry.clientboundPlay();
        clientbound.register(Download.TYPE, Download.CODEC);
        clientbound.register(Options.TYPE, Options.CODEC);
        clientbound.register(Result.TYPE, Result.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Upload.TYPE, Upload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Upload.TYPE, BackpackModelNetwork::receiveUpload);
        ServerLifecycleEvents.SERVER_STARTING.register(BackpackModelNetwork::starting);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> reset());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> joined(handler.player, server));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> left(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(BackpackModelNetwork::tick);
    }

    private static void joined(ServerPlayer player, MinecraftServer server) {
        if (!ServerPlayNetworking.canSend(player, Download.TYPE) || !ServerPlayNetworking.canSend(player, Options.TYPE)) {
            return;
        }
        boolean local = server.isSingleplayerOwner(new NameAndId(player.getGameProfile()));
        Peer peer = new Peer(player, local);
        peers.put(player.getUUID(), peer);
        boolean uploadsAllowed = !local && allowUploads
                && ServerPlayNetworking.canSend(player, Result.TYPE);
        ServerPlayNetworking.send(player, new Options(uploadsAllowed));
        for (Asset asset : assets.values()) {
            enqueue(peer, asset);
        }
    }

    private static void left(ServerPlayer player) {
        UUID id = player.getUUID();
        Peer peer = peers.remove(id);
        if (peer != null) {
            deliveryQueue.remove(peer);
        }
        uploads.remove(id);
        lastUpload.remove(id);
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        uploads.entrySet().removeIf(entry -> {
            UploadState upload = entry.getValue();
            if (upload.data != null && now - upload.startedAt > 240) {
                reply(upload.player, upload.localId, 0);
                return true;
            }
            return false;
        });

        // Spread large catalogs across ticks and rotate between connected clients.
        int count = Math.min(8, deliveryQueue.size());
        for (int i = 0; i < count; i++) {
            Peer peer = deliveryQueue.removeFirst();
            if (peers.get(peer.player.getUUID()) != peer || !peer.player.connection.isAcceptingMessages()) {
                continue;
            }
            Asset asset = peer.waiting.getFirst();
            int end = Math.min(peer.offset + DOWNLOAD_CHUNK, asset.bytes.length);
            ServerPlayNetworking.send(peer.player, new Download(asset.id, asset.owner == null || asset.owner.equals(peer.player.getUUID()),
                    peer.offset, asset.bytes.length, Arrays.copyOfRange(asset.bytes, peer.offset, end)));
            peer.offset = end;
            if (end == asset.bytes.length) {
                peer.waiting.removeFirst();
                peer.offset = 0;
            }
            if (!peer.waiting.isEmpty()) {
                deliveryQueue.addLast(peer);
            }
        }
    }

    private static void enqueue(Peer peer, Asset asset) {
        // The LAN host already loads the server's file-based models from disk.
        if (peer.local && asset.owner == null) {
            return;
        }
        if (peer.waiting.isEmpty()) {
            deliveryQueue.addLast(peer);
        }
        peer.waiting.addLast(asset);
    }

    static boolean canSelect(Player player, int id) {
        if (id == 0 || id == BackpackStyle.JO_39_ID || id == BackpackStyle.STRAWBERRY_ID) {
            return true;
        }
        Asset asset = assets.get(id);
        return asset != null && (asset.owner == null || asset.owner.equals(player.getUUID()));
    }

    private static void receiveUpload(Upload packet, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (!ServerPlayNetworking.canSend(player, Result.TYPE)) {
            return;
        }
        UUID owner = player.getUUID();
        Peer peer = peers.get(owner);
        if (peer == null || peer.local) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        UploadState state = uploads.get(owner);
        if (packet.offset == 0) {
            int now = server.getTickCount();
            if (!allowUploads || state != null
                    || uploads.size() >= MAX_SIMULTANEOUS_UPLOADS || now - lastUpload.getOrDefault(owner, now - 40) < 40
                    || packet.localId < BackpackStyle.FIRST_CUSTOM_ID || packet.localId > BackpackStyle.MAX_ID
                    || packet.total <= 0 || packet.total > MAX_UPLOAD_BYTES
                    || player.isSpectator() || !(player.containerMenu instanceof BackpackMenu menu)
                    || menu.containerId != packet.menu || !menu.stillValid(player)) {
                reply(player, packet.localId, 0);
                return;
            }
            lastUpload.put(owner, now);
            state = new UploadState(player, menu, packet.localId, now, new byte[packet.total]);
            uploads.put(owner, state);
        }
        if (state == null || state.data == null) {
            return;
        }
        if (state.localId != packet.localId || state.menu.containerId != packet.menu
                || packet.offset != state.received || packet.total != state.data.length
                || packet.bytes.length == 0 || packet.bytes.length > state.data.length - state.received) {
            uploads.remove(owner);
            reply(player, state.localId, 0);
            return;
        }
        System.arraycopy(packet.bytes, 0, state.data, state.received, packet.bytes.length);
        state.received += packet.bytes.length;
        if (state.received == state.data.length) {
            UploadState completed = state;
            byte[] data = state.data;
            state.data = null;
            CompletableFuture.supplyAsync(() -> validateUpload(owner, completed.localId, data), Util.backgroundExecutor())
                    .whenCompleteAsync((asset, error) -> completeUpload(completed, asset), server);
        }
    }

    private static Asset validateUpload(UUID owner, int localId, byte[] data) {
        try {
            var model = BackpackModelFiles.decode(data);
            if (model.id() != localId) {
                return null;
            }
            byte[] encoded = BackpackModelFiles.encode(model);
            var hash = Hashing.sha256().newHasher().putLong(owner.getMostSignificantBits())
                    .putLong(owner.getLeastSignificantBits()).putBytes(encoded).hash();
            int id = hash.asInt() | Integer.MIN_VALUE;
            return new Asset(id, owner, encoded, hash.toString(), model.pixels());
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }

    private static void completeUpload(UploadState upload, Asset candidate) {
        ServerPlayer player = upload.player;
        UUID owner = player.getUUID();
        if (!uploads.remove(owner, upload)) {
            return;
        }
        if (candidate == null || player.containerMenu != upload.menu || !upload.menu.stillValid(player)
                || upload.menu.selectionRevision() != upload.revision || player.isSpectator() || !allowUploads) {
            reply(player, upload.localId, 0);
            return;
        }
        Asset existing = assets.get(candidate.id);
        if (existing == null) {
            long pixels = candidate.pixels;
            long owned = assets.values().stream().filter(asset -> owner.equals(asset.owner)).count();
            if (owned >= MAX_PER_PLAYER || personalCount >= MAX_PERSONAL_MODELS
                    || personalBytes + candidate.bytes.length > MAX_PERSONAL_BYTES
                    || personalPixels + pixels > MAX_PERSONAL_PIXELS) {
                reply(player, upload.localId, 0);
                return;
            }
            assets.put(candidate.id, candidate);
            personalCount++;
            personalBytes += candidate.bytes.length;
            personalPixels += pixels;
            peers.values().forEach(peer -> enqueue(peer, candidate));
        } else if (!owner.equals(existing.owner) || !Objects.equals(candidate.digest, existing.digest)) {
            reply(player, upload.localId, 0);
            return;
        }
        if (upload.menu.clickMenuButton(player, candidate.id)) {
            upload.menu.broadcastChanges();
            reply(player, upload.localId, candidate.id);
        } else {
            reply(player, upload.localId, 0);
        }
    }

    private static void reply(ServerPlayer player, int localId, int styleId) {
        if (player.connection.isAcceptingMessages() && ServerPlayNetworking.canSend(player, Result.TYPE)) {
            ServerPlayNetworking.send(player, new Result(localId, styleId));
        }
    }

    private record Asset(int id, UUID owner, byte[] bytes, String digest, long pixels) {}

    private static final class Peer {
        private final ServerPlayer player;
        private final boolean local;
        private final ArrayDeque<Asset> waiting = new ArrayDeque<>();
        private int offset;

        private Peer(ServerPlayer player, boolean local) {
            this.player = player;
            this.local = local;
        }
    }

    private static final class UploadState {
        private final ServerPlayer player;
        private final BackpackMenu menu;
        private final int localId;
        private final int startedAt;
        private final int revision;
        private byte[] data;
        private int received;

        private UploadState(ServerPlayer player, BackpackMenu menu, int localId, int startedAt, byte[] data) {
            this.player = player;
            this.menu = menu;
            this.localId = localId;
            this.startedAt = startedAt;
            this.revision = menu.selectionRevision();
            this.data = data;
        }
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(JustABackpack.MOD_ID, name);
    }

    record Download(int style, boolean selectable, int offset, int total, byte[] bytes) implements CustomPacketPayload {
        static final Type<Download> TYPE = new Type<>(id("live_backpack_model"));
        private static final StreamCodec<FriendlyByteBuf, Download> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Download::style, ByteBufCodecs.BOOL, Download::selectable,
                ByteBufCodecs.VAR_INT, Download::offset, ByteBufCodecs.VAR_INT, Download::total,
                ByteBufCodecs.byteArray(DOWNLOAD_CHUNK), Download::bytes, Download::new);
        @Override public Type<Download> type() { return TYPE; }
    }

    record Options(boolean uploads) implements CustomPacketPayload {
        static final Type<Options> TYPE = new Type<>(id("live_backpack_options"));
        private static final StreamCodec<FriendlyByteBuf, Options> CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, Options::uploads, Options::new);
        @Override public Type<Options> type() { return TYPE; }
    }

    record Upload(int menu, int localId, int offset, int total, byte[] bytes) implements CustomPacketPayload {
        static final Type<Upload> TYPE = new Type<>(id("upload_backpack_model"));
        private static final StreamCodec<FriendlyByteBuf, Upload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Upload::menu, ByteBufCodecs.VAR_INT, Upload::localId,
                ByteBufCodecs.VAR_INT, Upload::offset, ByteBufCodecs.VAR_INT, Upload::total,
                ByteBufCodecs.byteArray(UPLOAD_CHUNK), Upload::bytes, Upload::new);
        @Override public Type<Upload> type() { return TYPE; }
    }

    record Result(int localId, int styleId) implements CustomPacketPayload {
        static final Type<Result> TYPE = new Type<>(id("uploaded_backpack_model"));
        private static final StreamCodec<FriendlyByteBuf, Result> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Result::localId, ByteBufCodecs.VAR_INT, Result::styleId, Result::new);
        @Override public Type<Result> type() { return TYPE; }
    }
}
