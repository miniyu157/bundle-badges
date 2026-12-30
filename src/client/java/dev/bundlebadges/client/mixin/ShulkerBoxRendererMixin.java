package dev.bundlebadges.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bundlebadges.client.shulker.ShulkerBadgeRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShulkerBoxRenderer.class)
public abstract class ShulkerBoxRendererMixin {
    @Unique
    private ItemModelResolver bundleBadges$itemModelResolver;

    @Inject(method = "<init>(Lnet/minecraft/client/renderer/blockentity/BlockEntityRendererProvider$Context;)V",
            at = @At("TAIL"))
    private void bundleBadges$captureItemModelResolver(BlockEntityRendererProvider.Context context, CallbackInfo ci) {
        this.bundleBadges$itemModelResolver = context.itemModelResolver();
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;"
            + "Lnet/minecraft/client/renderer/blockentity/state/ShulkerBoxRenderState;F"
            + "Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at = @At("TAIL"))
    private void bundleBadges$extractBadge(ShulkerBoxBlockEntity blockEntity, ShulkerBoxRenderState renderState,
                                           float partialTick, Vec3 cameraPosition,
                                           ModelFeatureRenderer.CrumblingOverlay crumblingOverlay, CallbackInfo ci) {
        ShulkerBadgeRenderer.extract(blockEntity, renderState, this.bundleBadges$itemModelResolver);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ShulkerBoxRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("TAIL"))
    private void bundleBadges$submitBadge(ShulkerBoxRenderState renderState, PoseStack poseStack,
                                          SubmitNodeCollector submitNodeCollector, CameraRenderState cameraState,
                                          CallbackInfo ci) {
        ShulkerBadgeRenderer.submit((ShulkerBoxRenderer) (Object) this, renderState, poseStack, submitNodeCollector);
    }
}
