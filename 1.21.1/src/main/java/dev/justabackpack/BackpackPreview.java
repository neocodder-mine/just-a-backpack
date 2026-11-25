package dev.justabackpack;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

final class BackpackPreview {
    private static final int WIDTH = 83;
    private static final int HEIGHT = 97;
    private static final float DEGREES_PER_MILLISECOND = 0.042F;
    private static final float DRAG_SENSITIVITY = 1.8F;
    private static final long INSPECTION_PAUSE_MS = 1200L;

    private final ItemStack item;
    private float yaw = -31.0F;
    private float pitch = 22.0F;
    private long lastFrame;
    private long resumeAt;
    private boolean dragging;

    BackpackPreview(ItemStack item) {
        this.item = item;
    }

    void resetInteraction() {
        dragging = false;
        lastFrame = 0L;
        resumeAt = 0L;
    }

    boolean beginDrag(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) {
            return false;
        }
        dragging = true;
        return true;
    }

    boolean drag(int button, double deltaX, double deltaY) {
        if (!dragging || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        yaw = Mth.wrapDegrees(yaw + (float) deltaX * DRAG_SENSITIVITY);
        pitch = Mth.clamp(pitch + (float) deltaY * DRAG_SENSITIVITY, -75.0F, 75.0F);
        return true;
    }

    boolean endDrag(int button, long now) {
        if (!dragging || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        dragging = false;
        resumeAt = now + INSPECTION_PAUSE_MS;
        return true;
    }

    void advance(long now) {
        long elapsed = now - Math.max(lastFrame, resumeAt);
        if (!dragging && lastFrame != 0L && elapsed > 0L) {
            yaw = Mth.wrapDegrees(yaw + Math.min(elapsed, 100L) * DEGREES_PER_MILLISECOND);
        }
        lastFrame = now;
    }

    void render(GuiGraphics graphics, Minecraft minecraft, int x, int y, int style) {
        advance(Util.getMillis());

        BackpackStyle.apply(item, style);
        var renderer = minecraft.getItemRenderer();
        var model = renderer.getModel(item, minecraft.level, null, 0);
        boolean flatLight = !model.usesBlockLight();

        graphics.enableScissor(x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2);
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(x + WIDTH / 2.0, y + 46, 150);
            pose.scale(68.0F, -68.0F, 68.0F);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            if (flatLight) {
                Lighting.setupForFlatItems();
            }
            renderer.render(item, ItemDisplayContext.NONE, false, pose, graphics.bufferSource(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
        } finally {
            if (flatLight) {
                Lighting.setupFor3DItems();
            }
            pose.popPose();
            graphics.disableScissor();
        }
    }
}
