package dev.justabackpack.mixin;

import dev.justabackpack.BackpackModels;
import dev.justabackpack.BackpackRecipeConfig;

import java.util.function.Consumer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BuiltInPackSource.class)
abstract class BackpackPackSource {
    @Shadow @Final private PackType packType;

    @Inject(method = "loadPacks", at = @At("TAIL"))
    private void justabackpack$addPack(Consumer<Pack> packs, CallbackInfo callback) {
        if (packType == PackType.SERVER_DATA) {
            BackpackRecipeConfig.addRecipePack(packs);
        } else if (packType == PackType.CLIENT_RESOURCES) {
            BackpackModels.addResources(packs);
        }
    }
}
