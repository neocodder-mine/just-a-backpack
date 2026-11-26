package dev.justabackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.api.client.TrinketRenderer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class BackpackRenderer implements TrinketRenderer {
    private final ItemModelResolver items;

    BackpackRenderer(EntityRendererProvider.Context context) {
        items = context.getItemModelResolver();
    }

    @Override
    public void submit(ItemStack stack, TrinketSlotAccess slot, EntityModel<? extends LivingEntityRenderState> model,
            PoseStack pose, SubmitNodeCollector collector, int light, LivingEntityRenderState state, float yaw, float pitch) {
        if (!slot.reference().slot().equals(OpenBackpackPayload.BACK_SLOT) || !(model instanceof HumanoidModel<?> humanoid)) {
            return;
        }

        var item = new ItemStackRenderState();
        items.updateForTopItem(item, stack, ItemDisplayContext.NONE, null, null, 0);
        pose.pushPose();
        humanoid.body.translateAndRotate(pose);
        double liftPixels = switch (BackpackStyle.idOf(stack)) {
            case 0 -> 2.0;
            case BackpackStyle.JO_39_ID -> 3.0;
            default -> 0.0;
        };
        pose.translate(0.0, (6.5 - liftPixels) / 16.0, 5.7 / 16.0);
        pose.rotate(Axis.ZP.rotationDegrees(180.0F));
        item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }
}
