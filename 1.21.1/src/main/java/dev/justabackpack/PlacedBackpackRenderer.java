package dev.justabackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
final class PlacedBackpackRenderer implements BlockEntityRenderer<PlacedBackpack> {
    private static BakedModel outlinedModel;
    private static Set<Edge> outline = Set.of();

    private final ItemRenderer items;

    PlacedBackpackRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(PlacedBackpack backpack, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        pose.pushPose();
        applyPlacement(backpack, pose);
        items.renderStatic(backpack.stack(), ItemDisplayContext.NONE, light, overlay, pose, buffers,
                backpack.getLevel(), 0);
        pose.popPose();
    }

    @SubscribeEvent
    public static void highlight(RenderHighlightEvent.Block event) {
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        var pos = event.getTarget().getBlockPos();
        if (level == null || !level.getWorldBorder().isWithinBounds(pos)
                || !(level.getBlockEntity(pos) instanceof PlacedBackpack backpack)) {
            return;
        }

        ItemStack stack = backpack.stack();
        BakedModel model = minecraft.getItemRenderer().getModel(stack, level, null, 0);
        PoseStack pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        pose.pushPose();
        try {
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            applyPlacement(backpack, pose);
            model = model.applyTransform(ItemDisplayContext.NONE, pose, false);
            pose.translate(-0.5, -0.5, -0.5);
            if (model != outlinedModel) {
                outline = collectEdges(model, stack);
                outlinedModel = model;
            }
            if (outline.isEmpty()) {
                return;
            }

            var lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
            var transform = pose.last();
            var tangent = new Vector3f();
            for (Edge edge : outline) {
                edge.end().sub(edge.start(), tangent).normalize();
                lines.addVertex(transform, edge.start().x, edge.start().y, edge.start().z)
                        .setColor(0.0F, 0.0F, 0.0F, 0.4F)
                        .setNormal(transform, tangent.x, tangent.y, tangent.z);
                lines.addVertex(transform, edge.end().x, edge.end().y, edge.end().z)
                        .setColor(0.0F, 0.0F, 0.0F, 0.4F)
                        .setNormal(transform, tangent.x, tangent.y, tangent.z);
            }
            event.setCanceled(true);
        } finally {
            pose.popPose();
        }
    }

    private static void applyPlacement(PlacedBackpack backpack, PoseStack pose) {
        double height = BackpackStyle.idOf(backpack.stack()) == BackpackStyle.JO_39_ID ? 6.42 : 5.8;
        pose.translate(0.5, height / 16.0, 0.5);
        Direction facing = backpack.getBlockState().getValue(PlacedBackpackBlock.FACING);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
    }

    private static Set<Edge> collectEdges(BakedModel model, ItemStack stack) {
        Set<Edge> edges = new LinkedHashSet<>();
        var random = RandomSource.create(42L);
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (Direction side : Direction.values()) {
                random.setSeed(42L);
                addEdges(edges, pass.getQuads(null, side, random));
            }
            random.setSeed(42L);
            addEdges(edges, pass.getQuads(null, null, random));
        }
        return edges;
    }

    private static void addEdges(Set<Edge> edges, List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            var corners = new Vector3f[4];
            for (int vertex = 0; vertex < 4; vertex++) {
                int index = vertex * stride;
                corners[vertex] = new Vector3f(Float.intBitsToFloat(data[index]),
                        Float.intBitsToFloat(data[index + 1]), Float.intBitsToFloat(data[index + 2]));
            }
            for (int vertex = 0; vertex < 4; vertex++) {
                Vector3f start = corners[vertex];
                Vector3f end = corners[(vertex + 1) % 4];
                if (start.distanceSquared(end) > 1.0E-12F && !edges.contains(new Edge(end, start))) {
                    edges.add(new Edge(start, end));
                }
            }
        }
    }

    private record Edge(Vector3f start, Vector3f end) {}
}
