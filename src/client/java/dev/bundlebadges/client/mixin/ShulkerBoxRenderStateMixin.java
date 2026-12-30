package dev.bundlebadges.client.mixin;

import dev.bundlebadges.client.shulker.ShulkerBadgeRenderStateAccess;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ShulkerBoxRenderState.class)
public abstract class ShulkerBoxRenderStateMixin implements ShulkerBadgeRenderStateAccess {
    @Unique
    private final ItemStackRenderState bundleBadges$badgeItem = new ItemStackRenderState();
    @Unique
    private boolean bundleBadges$hasBadge;
    @Unique
    private Direction bundleBadges$badgeFace = Direction.UP;
    @Unique
    private Direction bundleBadges$badgeFacing = Direction.NORTH;
    @Unique
    private int bundleBadges$badgeLightCoords;
    @Unique
    private float bundleBadges$tiltDegrees;
    @Unique
    private float bundleBadges$offsetX;
    @Unique
    private float bundleBadges$offsetY;

    @Override
    public ItemStackRenderState bundleBadges$badgeItem() {
        return this.bundleBadges$badgeItem;
    }

    @Override
    public boolean bundleBadges$hasBadge() {
        return this.bundleBadges$hasBadge;
    }

    @Override
    public Direction bundleBadges$badgeFace() {
        return this.bundleBadges$badgeFace;
    }

    @Override
    public Direction bundleBadges$badgeFacing() {
        return this.bundleBadges$badgeFacing;
    }

    @Override
    public int bundleBadges$badgeLightCoords() {
        return this.bundleBadges$badgeLightCoords;
    }

    @Override
    public float bundleBadges$tiltDegrees() {
        return this.bundleBadges$tiltDegrees;
    }

    @Override
    public float bundleBadges$offsetX() {
        return this.bundleBadges$offsetX;
    }

    @Override
    public float bundleBadges$offsetY() {
        return this.bundleBadges$offsetY;
    }

    @Override
    public void bundleBadges$clearBadge() {
        this.bundleBadges$badgeItem.clear();
        this.bundleBadges$hasBadge = false;
        this.bundleBadges$badgeFace = Direction.UP;
        this.bundleBadges$badgeFacing = Direction.NORTH;
        this.bundleBadges$badgeLightCoords = 0;
        this.bundleBadges$tiltDegrees = 0.0f;
        this.bundleBadges$offsetX = 0.0f;
        this.bundleBadges$offsetY = 0.0f;
    }

    @Override
    public void bundleBadges$setBadge(Direction face, Direction facing, int lightCoords,
                                      float tiltDegrees, float offsetX, float offsetY) {
        this.bundleBadges$hasBadge = true;
        this.bundleBadges$badgeFace = face;
        this.bundleBadges$badgeFacing = facing;
        this.bundleBadges$badgeLightCoords = lightCoords;
        this.bundleBadges$tiltDegrees = tiltDegrees;
        this.bundleBadges$offsetX = offsetX;
        this.bundleBadges$offsetY = offsetY;
    }
}
