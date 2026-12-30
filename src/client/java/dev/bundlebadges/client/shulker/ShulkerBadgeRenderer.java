package dev.bundlebadges.client.shulker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.badge.ShulkerBadgeAccess;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
import dev.bundlebadges.client.compat.EmfCompat;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.client.platform.ClientPlatform;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class ShulkerBadgeRenderer {
    private static final float SHULKER_MODEL_SCALE = 0.9995f;

    private ShulkerBadgeRenderer() {
    }

    public static void extract(ShulkerBoxBlockEntity blockEntity, ShulkerBoxRenderState renderState,
                               ItemModelResolver itemModelResolver) {
        var access = (ShulkerBadgeRenderStateAccess) renderState;
        access.bundleBadges$clearBadge();
        if (!ClientConfig.worldShulkerBadgesEnabled() || itemModelResolver == null
                || !BadgeTarget.isVanillaShulkerBlock(blockEntity.getBlockState().getBlock())) {
            return;
        }
        ItemStackTemplate badge = blockEntity.components().get(BadgeData.COMPONENT);
        if (badge == null) {
            return;
        }
        ItemStack badgeStack = badge.create();
        ItemStackRenderState badgeItem = access.bundleBadges$badgeItem();
        itemModelResolver.updateForTopItem(badgeItem, badgeStack, ItemDisplayContext.GUI,
                blockEntity.getLevel(), null, (int) blockEntity.getBlockPos().asLong());
        if (badgeItem.isEmpty()) {
            return;
        }
        ShulkerBadgePlacement placement = ShulkerBadgePlacement.effective(
                renderState.direction, ((ShulkerBadgeAccess) blockEntity).bundleBadges$getBadgePlacement());
        Direction face = placement.face();
        Direction facing = placement.facing();
        int light = renderState.lightCoords;
        Level level = blockEntity.getLevel();
        if (level != null) {
            BlockPos neighbor = blockEntity.getBlockPos().relative(face);
            if (!level.getBlockState(neighbor).isSolidRender()) {
                light = LightCoordsUtil.getLightCoords(level, neighbor);
            } else {
                BlockPos lidNeighbor = blockEntity.getBlockPos().relative(renderState.direction);
                if (!level.getBlockState(lidNeighbor).isSolidRender()) {
                    light = LightCoordsUtil.getLightCoords(level, lidNeighbor);
                }
            }
        }
        var jitter = ShulkerBadgeLayout.jitter(blockEntity.getBlockPos(), badgeStack.getItem());
        access.bundleBadges$setBadge(face, facing, light, jitter.tiltDegrees(), jitter.offsetX(), jitter.offsetY());
    }

    public static void submit(ShulkerBoxRenderer renderer, ShulkerBoxRenderState renderState,
                              PoseStack poseStack, SubmitNodeCollector collector) {
        var access = (ShulkerBadgeRenderStateAccess) renderState;
        if (!access.bundleBadges$hasBadge() || access.bundleBadges$badgeItem().isEmpty()) {
            return;
        }
        Direction shulkerFacing = renderState.direction;
        Direction badgeFace = access.bundleBadges$badgeFace();
        Direction badgeFacing = access.bundleBadges$badgeFacing();
        ItemStackRenderState badgeItem = access.bundleBadges$badgeItem();
        AABB bounds = badgeItem.getModelBoundingBox();
        float zScale = ShulkerBadgeLayout.zScale(bounds);
        float surfaceZ = ShulkerBadgeLayout.surfaceDistance(bounds, zScale);
        poseStack.pushPose();
        try {
            boolean onBase = ShulkerBadgePlacement.isOnBase(shulkerFacing, badgeFace);
            float progress = renderState.progress;
            Matrix4f emfDelta = !onBase && progress > 0.0f
                    ? EmfCompat.lidDeltaTransform(renderer, renderState)
                    : null;
            if (emfDelta != null) {
                poseStack.mulPose(emfDelta);
            }
            poseStack.translate(0.5f, 0.5f, 0.5f);
            poseStack.scale(SHULKER_MODEL_SCALE, SHULKER_MODEL_SCALE, SHULKER_MODEL_SCALE);
            if (!onBase && progress > 0.0f && emfDelta == null) {
                poseStack.translate(
                        shulkerFacing.getStepX() * 0.5f * progress,
                        shulkerFacing.getStepY() * 0.5f * progress,
                        shulkerFacing.getStepZ() * 0.5f * progress);
                ClientPlatform.rotate(poseStack, new Quaternionf().fromAxisAngleDeg(
                        shulkerFacing.getStepX(), shulkerFacing.getStepY(), shulkerFacing.getStepZ(),
                        -270.0f * progress));
            }
            if (badgeFace.getAxis() != shulkerFacing.getAxis()) {
                poseStack.translate(
                        shulkerFacing.getStepX() * ShulkerBadgeLayout.SIDE_LID_OFFSET,
                        shulkerFacing.getStepY() * ShulkerBadgeLayout.SIDE_LID_OFFSET,
                        shulkerFacing.getStepZ() * ShulkerBadgeLayout.SIDE_LID_OFFSET);
            }
            ClientPlatform.rotate(poseStack, ShulkerBadgeLayout.faceOrientation(badgeFace, badgeFacing));
            poseStack.translate(access.bundleBadges$offsetX(), access.bundleBadges$offsetY(), surfaceZ);
            ClientPlatform.rotate(poseStack, Axis.ZP.rotationDegrees(access.bundleBadges$tiltDegrees()));
            poseStack.scale(ShulkerBadgeLayout.BADGE_XY_SCALE, ShulkerBadgeLayout.BADGE_XY_SCALE, zScale);
            badgeItem.submit(poseStack, collector, access.bundleBadges$badgeLightCoords(),
                    OverlayTexture.NO_OVERLAY, 0);
        } finally {
            poseStack.popPose();
        }
    }
}
