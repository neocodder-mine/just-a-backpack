package dev.justabackpack;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
        if (button != InputConstants.MOUSE_BUTTON_LEFT || x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) {
            return false;
        }
        dragging = true;
        return true;
    }

    boolean drag(int button, double deltaX, double deltaY) {
        if (!dragging || button != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        yaw = Mth.wrapDegrees(yaw + (float) deltaX * DRAG_SENSITIVITY);
        pitch = Mth.clamp(pitch + (float) deltaY * DRAG_SENSITIVITY, -75.0F, 75.0F);
        return true;
    }

    boolean endDrag(int button, long now) {
        if (!dragging || button != InputConstants.MOUSE_BUTTON_LEFT) {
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

    void render(GuiGraphicsExtractor graphics, Minecraft minecraft, int x, int y, int style) {
        advance(Util.getMillis());

        BackpackStyle.apply(item, style);
        var state = new ItemEntityRenderState();
        state.entityType = EntityTypes.ITEM;
        state.count = 1;
        state.shouldBob = false;
        state.bobOffset = 0.0F;
        minecraft.getItemModelResolver().updateForTopItem(state.item, item, ItemDisplayContext.NONE,
                minecraft.level, null, 0);
        float base = (float) state.item.getModelBoundingBox().minY;
        // The GUI entity renderer flips Z, so turn the item around X to match the original preview axes.
        var rotation = new Quaternionf().rotateX((180.0F + pitch) * Mth.DEG_TO_RAD).rotateY(yaw * Mth.DEG_TO_RAD);
        var translation = new Vector3f(0.0F, base - 0.0625F, 0.0F).rotate(rotation);
        graphics.entity(state, 68.0F, translation, rotation, null,
                x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2);
    }
}
