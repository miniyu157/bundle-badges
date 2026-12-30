package dev.bundlebadges.client.shulker;

import static dev.bundlebadges.test.TestSupport.check;

import dev.bundlebadges.client.compat.EmfCompat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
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
        emfLidDeltaMath();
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

    private static void emfLidDeltaMath() {
        Matrix4f identity = new Matrix4f();
        Matrix4f closed = new Matrix4f().translation(0.0f, 1.5f, 0.0f);
        Matrix4f stillDelta = EmfCompat.computeLidDelta(identity, closed, closed);
        check(stillDelta != null && stillDelta.equals(identity, EPS),
                "Unchanged lid pose yields an identity delta matrix");
        check(EmfCompat.computeLidDelta(identity, new Matrix4f().scaling(0.0f), closed) == null,
                "Degenerate zero-scale closed pose returns null");

        float progress = 0.37f;
        Matrix4f animated = new Matrix4f()
                .translation(0.0f, 1.5f - 0.5f * progress, 0.0f)
                .rotateY((float) Math.toRadians(270.0f * progress));
        for (Direction facing : Direction.values()) {
            Matrix4f modelMatrix = new Matrix4f(ShulkerBoxRenderer.modelTransform(facing).getMatrix());
            Matrix4f delta = EmfCompat.computeLidDelta(modelMatrix, closed, animated);
            check(delta != null, "Vanilla lid delta exists for " + facing);

            Matrix4f expected = new Matrix4f()
                    .translate(0.5f, 0.5f, 0.5f)
                    .translate(facing.getStepX() * 0.5f * 0.9995f * progress,
                            facing.getStepY() * 0.5f * 0.9995f * progress,
                            facing.getStepZ() * 0.5f * 0.9995f * progress)
                    .rotate(new Quaternionf().fromAxisAngleDeg(
                            facing.getStepX(), facing.getStepY(), facing.getStepZ(), -270.0f * progress))
                    .translate(-0.5f, -0.5f, -0.5f);

            Vector3f top = new Vector3f(
                    0.5f + facing.getStepX() * 0.5f,
                    0.5f + facing.getStepY() * 0.5f,
                    0.5f + facing.getStepZ() * 0.5f);
            Direction sideDir = facing.getAxis().isVertical() ? Direction.SOUTH : Direction.UP;
            Vector3f side = new Vector3f(
                    0.5f + sideDir.getStepX() * 0.5f + facing.getStepX() * 0.125f,
                    0.5f + sideDir.getStepY() * 0.5f + facing.getStepY() * 0.125f,
                    0.5f + sideDir.getStepZ() * 0.5f + facing.getStepZ() * 0.125f);

            check(delta.transformPosition(new Vector3f(top)).distance(expected.transformPosition(new Vector3f(top))) < EPS,
                    "EMF lid delta matches vanilla top-center motion for " + facing);
            check(delta.transformPosition(new Vector3f(side)).distance(expected.transformPosition(new Vector3f(side))) < EPS,
                    "EMF lid delta matches vanilla off-center side motion for " + facing);
        }

        // Simulate FA+All_Extensions: static "/base" and moving "/base/lid2" with 180 deg Y rotation + nonlinear lift
        Matrix4f faClosedLid2 = new Matrix4f();
        Matrix4f faAnimatedLid2 = new Matrix4f().translation(0.0f, -0.35f, 0.0f).rotateY((float) Math.PI);
        Map<String, Matrix4f> closedPoses = new LinkedHashMap<>();
        closedPoses.put("/base", new Matrix4f());
        closedPoses.put("/base/lid2", faClosedLid2);
        Map<String, Matrix4f> animatedPoses = new LinkedHashMap<>();
        animatedPoses.put("/base", new Matrix4f());
        animatedPoses.put("/base/lid2", faAnimatedLid2);
        check("/base/lid2".equals(EmfCompat.selectLidPart(closedPoses, animatedPoses)),
                "EMF part selector picks moving /base/lid2 over static /base");

        Matrix4f upModel = new Matrix4f(ShulkerBoxRenderer.modelTransform(Direction.UP).getMatrix());
        Matrix4f faDelta = EmfCompat.computeLidDelta(upModel, faClosedLid2, faAnimatedLid2);
        Vector3f faTop = faDelta.transformPosition(new Vector3f(0.5f, 1.0f, 0.5f));
        check(faTop.distance(new Vector3f(0.5f, 1.0f + 0.35f * 0.9995f, 0.5f)) < EPS,
                "FA lid2 nonlinear lift moves top center upward along +Y");
        Vector3f faSide = faDelta.transformPosition(new Vector3f(0.5f, 0.625f, 1.0f));
        check(faSide.distance(new Vector3f(0.5f, 0.625f + 0.35f * 0.9995f, 0.0f)) < EPS,
                "FA lid2 180 deg rotation flips south side to north");
    }
}
