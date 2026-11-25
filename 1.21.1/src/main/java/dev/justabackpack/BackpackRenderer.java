package dev.justabackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackRenderer implements ICurioRenderer {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        CuriosRendererRegistry.register(JustABackpack.BACKPACK.get(), BackpackRenderer::new);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack, SlotContext slotContext, PoseStack poseStack, RenderLayerParent<T, M> parent,
            MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (!slotContext.identifier().equals("back") || !(parent.getModel() instanceof HumanoidModel<?> humanoid)) {
            return;
        }

        poseStack.pushPose();
        humanoid.body.translateAndRotate(poseStack);
        double liftPixels = switch (BackpackStyle.idOf(stack)) {
            case 0 -> 2.0;
            case BackpackStyle.JO_39_ID -> 3.0;
            default -> 0.0;
        };
        poseStack.translate(0.0, (6.5 - liftPixels) / 16.0, 5.7 / 16.0);
        // The item model is Y-up, while the player's model is Y-down.
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, poseStack,
                buffers, slotContext.entity().level(), slotContext.entity().getId());
        poseStack.popPose();
    }
}
