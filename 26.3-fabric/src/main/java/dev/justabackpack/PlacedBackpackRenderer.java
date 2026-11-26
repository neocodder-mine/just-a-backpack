package dev.justabackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class PlacedBackpackRenderer implements BlockEntityRenderer<PlacedBackpack, PlacedBackpackRenderer.State> {
    static final RenderStateDataKey<Outline> OUTLINE = RenderStateDataKey.create();
    private static QuadCollection outlinedModel;
    private static Set<Edge> outline = Set.of();

    private final ItemModelResolver items;

    PlacedBackpackRenderer(BlockEntityRendererProvider.Context context) {
        items = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PlacedBackpack backpack, State state, float tick, Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(backpack, state, tick, camera, breakProgress);
        state.height = height(backpack);
        state.facing = backpack.getBlockState().getValue(PlacedBackpackBlock.FACING);
        items.updateForTopItem(state.item, backpack.stack(), ItemDisplayContext.NONE, backpack.getLevel(), null, 0);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        applyPlacement(pose, state.height, state.facing);
        state.item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    static void extractOutline(LevelExtractionContext context, HitResult hit) {
        var state = context.levelState();
        state.setData(OUTLINE, null);
        if (state.blockOutlineRenderState == null || !(hit instanceof BlockHitResult blockHit)) {
            return;
        }
        var pos = blockHit.getBlockPos();
        if (!(context.level().getBlockEntity(pos) instanceof PlacedBackpack backpack)
                || !(Minecraft.getInstance().getModelManager().getItemModel(BackpackItemModel.ID) instanceof BackpackItemModel model)) {
            return;
        }
        QuadCollection quads = model.resolve(backpack.stack()).quads();
        if (quads != outlinedModel) {
            outline = collectEdges(quads);
            outlinedModel = quads;
        }
        if (!outline.isEmpty()) {
            state.setData(OUTLINE, new Outline(outline, height(backpack),
                    backpack.getBlockState().getValue(PlacedBackpackBlock.FACING)));
        }
    }

    static void submitOutline(LevelRenderContext context) {
        var level = context.levelState();
        var outline = level.getData(OUTLINE);
        var state = level.blockOutlineRenderState;
        if (outline == null || state == null) {
            return;
        }
        var pose = context.poseStack();
        var collector = context.submitNodeCollector();
        Vec3 camera = level.cameraRenderState.pos;
        var pos = state.pos();
        pose.pushPose();
        pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        applyPlacement(pose, outline.height(), outline.facing());
        pose.translate(-0.5, -0.5, -0.5);
        if (state.highContrast()) {
            collector.submitCustomGeometry(pose, RenderTypes.secondaryBlockOutline(),
                    (matrix, buffer) -> renderEdges(outline.edges(), matrix, buffer, 0xff000000, 7.0F));
        }
        collector.submitCustomGeometry(pose, state.highContrast() ? RenderTypes.linesDepthBias() : RenderTypes.linesTranslucent(),
                (matrix, buffer) -> renderEdges(outline.edges(), matrix, buffer, state.highContrast() ? 0xff57fbe1 : 0x66000000, 2.5F));
        pose.popPose();
    }

    private static double height(PlacedBackpack backpack) {
        return BackpackStyle.idOf(backpack.stack()) == BackpackStyle.JO_39_ID ? 6.42 : 5.8;
    }

    private static void applyPlacement(PoseStack pose, double height, Direction facing) {
        pose.translate(0.5, height / 16.0, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(-facing.toYRot()));
    }

    private static Set<Edge> collectEdges(QuadCollection quads) {
        Set<Edge> edges = new LinkedHashSet<>();
        for (var quad : quads.getAll()) {
            for (int vertex = 0; vertex < 4; vertex++) {
                Vector3fc start = quad.position(vertex);
                Vector3fc end = quad.position((vertex + 1) % 4);
                if (start.distanceSquared(end) > 1.0E-12F && !edges.contains(new Edge(end, start))) {
                    edges.add(new Edge(start, end));
                }
            }
        }
        return edges;
    }

    private static void renderEdges(Set<Edge> edges, PoseStack.Pose pose, VertexConsumer buffer, int color, float width) {
        var tangent = new Vector3f();
        for (Edge edge : edges) {
            edge.end().sub(edge.start(), tangent).normalize();
            buffer.addVertex(pose, edge.start().x(), edge.start().y(), edge.start().z())
                    .setColor(color).setNormal(pose, tangent.x, tangent.y, tangent.z).setLineWidth(width);
            buffer.addVertex(pose, edge.end().x(), edge.end().y(), edge.end().z())
                    .setColor(color).setNormal(pose, tangent.x, tangent.y, tangent.z).setLineWidth(width);
        }
    }

    static final class State extends BlockEntityRenderState {
        final ItemStackRenderState item = new ItemStackRenderState();
        double height;
        Direction facing;
    }

    record Outline(Set<Edge> edges, double height, Direction facing) {}

    private record Edge(Vector3fc start, Vector3fc end) {}
}
