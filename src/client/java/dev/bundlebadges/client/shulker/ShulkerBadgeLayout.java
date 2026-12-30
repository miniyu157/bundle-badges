package dev.bundlebadges.client.shulker;

import com.mojang.math.Axis;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;

public final class ShulkerBadgeLayout {
    public static final float BADGE_XY_SCALE = 0.5f;
    public static final float BADGE_THICKNESS = 1.0f / 16.0f;
    public static final float MAX_Z_SCALE = 1.0f;
    public static final float SURFACE_EPSILON = 0.002f;
    public static final float SIDE_LID_OFFSET = 0.125f;
    public static final float MIN_TILT_DEGREES = 4.0f;
    public static final float MAX_TILT_DEGREES = 14.0f;
    public static final float MAX_JITTER = 0.015f;

    public record Jitter(float tiltDegrees, float offsetX, float offsetY) {
    }

    private ShulkerBadgeLayout() {
    }

    public static float zScale(AABB bounds) {
        double depth = bounds.maxZ - bounds.minZ;
        return depth > 1.0e-4 ? Math.min(MAX_Z_SCALE, BADGE_THICKNESS / (float) depth) : 1.0f;
    }

    public static float surfaceDistance(AABB bounds, float zScale) {
        return 0.5f + SURFACE_EPSILON - (float) (bounds.minZ * zScale);
    }

    public static Jitter jitter(BlockPos pos, Item badgeItem) {
        long seed = pos.asLong() ^ (BuiltInRegistries.ITEM.getKey(badgeItem).toString().hashCode() * 0x9E3779B97F4A7C15L);
        long s1 = splitMix64(seed);
        long s2 = splitMix64(s1);
        long s3 = splitMix64(s2);
        float sign = (s1 & 1L) == 0L ? 1.0f : -1.0f;
        float u1 = unitFloat(s1 >>> 1);
        float u2 = unitFloat(s2);
        float u3 = unitFloat(s3);
        float tilt = sign * (MIN_TILT_DEGREES + u1 * (MAX_TILT_DEGREES - MIN_TILT_DEGREES));
        float offsetX = (u2 * 2.0f - 1.0f) * MAX_JITTER;
        float offsetY = (u3 * 2.0f - 1.0f) * MAX_JITTER;
        return new Jitter(tilt, offsetX, offsetY);
    }

    public static Quaternionf faceOrientation(Direction badgeFace, Direction badgeFacing) {
        Direction facing = ShulkerBadgePlacement.effectiveFacing(badgeFacing);
        if (badgeFace == Direction.UP) {
            return Axis.YP.rotationDegrees(180.0f - facing.toYRot()).mul(Axis.XP.rotationDegrees(-90.0f));
        }
        if (badgeFace == Direction.DOWN) {
            return Axis.YP.rotationDegrees(180.0f - facing.toYRot()).mul(Axis.XP.rotationDegrees(90.0f));
        }
        return Axis.YP.rotationDegrees(-badgeFace.toYRot());
    }

    private static long splitMix64(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static float unitFloat(long bits) {
        return (bits >>> 40) * (1.0f / (1 << 24));
    }
}
