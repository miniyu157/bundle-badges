package dev.bundlebadges.client.shulker;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

public interface ShulkerBadgeRenderStateAccess {
    ItemStackRenderState bundleBadges$badgeItem();

    boolean bundleBadges$hasBadge();

    Direction bundleBadges$badgeFace();

    Direction bundleBadges$badgeFacing();

    int bundleBadges$badgeLightCoords();

    float bundleBadges$tiltDegrees();

    float bundleBadges$offsetX();

    float bundleBadges$offsetY();

    void bundleBadges$clearBadge();

    void bundleBadges$setBadge(Direction face, Direction facing, int lightCoords,
                              float tiltDegrees, float offsetX, float offsetY);
}
