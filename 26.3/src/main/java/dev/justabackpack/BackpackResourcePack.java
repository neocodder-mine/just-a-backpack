package dev.justabackpack;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;

final class BackpackResourcePack implements PackResources {
    private final PackLocationInfo location;
    private final PackType type;
    private final Map<Identifier, byte[]> resources;

    private BackpackResourcePack(PackLocationInfo location, PackType type, Map<Identifier, byte[]> resources) {
        this.location = location;
        this.type = type;
        this.resources = resources;
    }

    static Pack create(String id, String name, PackType type, Supplier<Map<Identifier, byte[]>> resources) {
        Component title = Component.literal(name);
        PackLocationInfo location = new PackLocationInfo(
                JustABackpack.MOD_ID + ":" + id, title, PackSource.BUILT_IN, Optional.empty());
        return new Pack(location, new Pack.ResourcesSupplier() {
            @Override public PackMetadataResources openMetadata(PackLocationInfo info) {
                return new BackpackResourcePack(info, type, Map.of());
            }

            @Override public Stream<PackResources> openResources(PackLocationInfo info, Pack.Metadata metadata) {
                return Stream.of(new BackpackResourcePack(info, type, resources.get()));
            }
        },
                new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), true),
                new PackSelectionConfig(true, Pack.Position.TOP, true));
    }

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        byte[] data = this.type == type ? resources.get(location) : null;
        return data == null ? null : () -> new ByteArrayInputStream(data);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (this.type == type && namespace.equals(JustABackpack.MOD_ID)) {
            resources.forEach((location, data) -> {
                if (location.getPath().startsWith(path + "/")) {
                    output.accept(location, () -> new ByteArrayInputStream(data));
                }
            });
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return this.type == type ? Set.of(JustABackpack.MOD_ID) : Set.of();
    }

    @Override
    public <T> T getMetadataSection(net.minecraft.server.packs.metadata.MetadataSectionType<T> type) {
        return null;
    }

    @Override
    public void close() {}
}
