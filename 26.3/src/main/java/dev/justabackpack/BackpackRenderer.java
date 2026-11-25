package dev.justabackpack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

@EventBusSubscriber(modid = JustABackpack.MOD_ID, value = Dist.CLIENT)
public final class BackpackRenderer implements ICurioRenderer {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ICurioRenderer.register(JustABackpack.BACKPACK.get(), BackpackRenderer::new);
    }

    @Override
    public <S extends LivingEntityRenderState, M extends EntityModel<? super S>> void render(
            ItemStack stack, SlotContext slotContext, PoseStack pose, SubmitNodeCollector collector, int light,
            S state, RenderLayerParent<S, M> parent, EntityRendererProvider.Context context, float yaw, float pitch) {
        if (!slotContext.identifier().equals("back") || !(parent.getModel() instanceof HumanoidModel<?> humanoid)) {
            return;
        }

        var item = new ItemStackRenderState();
        context.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.NONE,
                slotContext.entity().level(), slotContext.entity(), slotContext.entity().getId());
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
