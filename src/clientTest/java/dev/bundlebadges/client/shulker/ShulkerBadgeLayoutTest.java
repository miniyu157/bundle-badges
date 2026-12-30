package dev.bundlebadges.client.shulker;

import static dev.bundlebadges.test.TestSupport.check;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ShulkerBadgeLayoutTest {
    private static final float EPS = 1.0e-4f;

    private ShulkerBadgeLayoutTest() {
    }

    public static void run() {
        depthNormalization();
        faceOrientations();
        jitterDeterminism();
    }

    private static void depthNormalization() {
        List<AABB> cases = List.of(
                new AABB(-0.5, -0.5, -0.03125, 0.5, 0.5, 0.03125),
                new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5),
                new AABB(-0.5, -0.5, -0.1, 0.5, 0.5, 0.4),
                new AABB(-0.5, -0.5, 0.0, 0.5, 0.5, 0.0)
        );
        for (AABB bounds : cases) {
            float zScale = ShulkerBadgeLayout.zScale(bounds);
            float surfaceZ = ShulkerBadgeLayout.surfaceDistance(bounds, zScale);
            float backFace = surfaceZ + (float) (bounds.minZ * zScale);
            float thickness = (float) ((bounds.maxZ - bounds.minZ) * zScale);
            check(Math.abs(backFace - (0.5f + ShulkerBadgeLayout.SURFACE_EPSILON)) < EPS,
                    "Badge back face sits flush outside the shulker surface for " + bounds);
            check(thickness <= ShulkerBadgeLayout.BADGE_THICKNESS + EPS,
                    "Scaled badge thickness stays within 1px for " + bounds);
            check(zScale <= ShulkerBadgeLayout.MAX_Z_SCALE + EPS,
                    "Badge Z scale never exceeds max Z scale for " + bounds);
        }
    }

    private static void faceOrientations() {
        for (Direction face : Direction.values()) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Quaternionf q = ShulkerBadgeLayout.faceOrientation(face, facing);
                Vector3f normal = q.transform(new Vector3f(0.0f, 0.0f, 1.0f));
                Vector3f expectedNormal = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
                check(normal.distance(expectedNormal) < EPS,
                        "Face orientation maps +Z to " + face + " normal");

                Vector3f up = q.transform(new Vector3f(0.0f, 1.0f, 0.0f));
                Direction expectedUpDir = switch (face) {
                    case UP -> facing;
                    case DOWN -> facing.getOpposite();
                    default -> Direction.UP;
                };
                Vector3f expectedUp = new Vector3f(
                        expectedUpDir.getStepX(), expectedUpDir.getStepY(), expectedUpDir.getStepZ());
                check(up.distance(expectedUp) < EPS,
                        "Face orientation maps +Y to " + expectedUpDir + " on face " + face + " facing " + facing);
            }
        }
    }

    private static void jitterDeterminism() {
        BlockPos a = new BlockPos(10, 64, -5);
        BlockPos b = new BlockPos(11, 64, -5);
        var j1 = ShulkerBadgeLayout.jitter(a, Items.DIAMOND_PICKAXE);
        var j2 = ShulkerBadgeLayout.jitter(a, Items.DIAMOND_PICKAXE);
        check(j1.equals(j2), "Jitter is deterministic for the same position and item");

        boolean sawDifferent = false;
        for (int i = 0; i < 32; i++) {
            var j = ShulkerBadgeLayout.jitter(new BlockPos(i, 64, i * 3), Items.EMERALD);
            float absTilt = Math.abs(j.tiltDegrees());
            check(absTilt >= ShulkerBadgeLayout.MIN_TILT_DEGREES - EPS
                            && absTilt <= ShulkerBadgeLayout.MAX_TILT_DEGREES + EPS,
                    "Jitter tilt stays within configured degree bounds");
            check(Math.abs(j.offsetX()) <= ShulkerBadgeLayout.MAX_JITTER + EPS
                            && Math.abs(j.offsetY()) <= ShulkerBadgeLayout.MAX_JITTER + EPS,
                    "Jitter offset stays within configured bounds");
            if (!j.equals(j1)) {
                sawDifferent = true;
            }
        }
        check(sawDifferent && !j1.equals(ShulkerBadgeLayout.jitter(b, Items.DIAMOND_PICKAXE)),
                "Jitter varies across block positions");
    }
}
