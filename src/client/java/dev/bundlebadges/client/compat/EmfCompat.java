package dev.bundlebadges.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bundlebadges.BundleBadges;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Optional reflective bridge for Entity Model Features (EMF) custom shulker box lid animations. */
public final class EmfCompat {
    private static final float EPS = 1.0e-4f;
    private static final float DET_EPS = 1.0e-6f;

    private EmfCompat() {
    }

    public static Matrix4f computeLidDelta(Matrix4fc modelTransform, Matrix4fc closedPose, Matrix4fc animatedPose) {
        if (Math.abs(modelTransform.determinant()) < DET_EPS || Math.abs(closedPose.determinant()) < DET_EPS) {
            return null;
        }
        Matrix4f invModel = new Matrix4f(modelTransform).invert();
        Matrix4f invClosed = new Matrix4f(closedPose).invert();
        return new Matrix4f(modelTransform).mul(animatedPose).mul(invClosed).mul(invModel);
    }

    public static String selectLidPart(Map<String, Matrix4f> closedPoses, Map<String, Matrix4f> animatedPoses) {
        String movingNonBase = null;
        String staticLid = null;
        for (var entry : animatedPoses.entrySet()) {
            String path = entry.getKey();
            Matrix4f closed = closedPoses.get(path);
            if (closed == null) {
                continue;
            }
            Matrix4f animated = entry.getValue();
            boolean moved = !animated.equals(closed, EPS);
            String lower = path.toLowerCase(Locale.ROOT);
            boolean isLid = lower.contains("lid");
            if (isLid && moved) {
                return path;
            }
            if (movingNonBase == null && moved && !lower.equals("base") && !lower.endsWith("/base")) {
                movingNonBase = path;
            }
            if (staticLid == null && isLid) {
                staticLid = path;
            }
        }
        if (movingNonBase != null) {
            return movingNonBase;
        }
        return staticLid;
    }

    public static Matrix4f lidDeltaTransform(ShulkerBoxRenderer renderer, ShulkerBoxRenderState renderState) {
        if (renderer == null || renderState == null || renderState.progress <= 0.0f) {
            return null;
        }
        Bridge bridge = Holder.INSTANCE;
        return bridge == null ? null : bridge.lidDeltaTransform(renderer, renderState);
    }

    private static final class Holder {
        static final Bridge INSTANCE = Bridge.create();

        private Holder() {
        }
    }

    private static final class Bridge {
        private final Field modelField;
        private final Class<?> emfModelPartRootClass;
        private final Field containsCustomAnimsField;
        private final Method doVariantCheckMethod;
        private final Method hasAnimationMethod;
        private final Method animateMethod;
        private final Class<?> emfEntityRenderStateClass;
        private final Method emfManagerGetInstanceMethod;
        private final Field entityRenderCountField;
        private final Method stateOfEntityOrEntityStateMethod;
        private final Method etfStateCurrentMethod;
        private final Method etfMountMethod;
        private final Method etfUnMountMethod;
        private volatile boolean failed;

        private Bridge(Field modelField,
                       Class<?> emfModelPartRootClass,
                       Field containsCustomAnimsField,
                       Method doVariantCheckMethod,
                       Method hasAnimationMethod,
                       Method animateMethod,
                       Class<?> emfEntityRenderStateClass,
                       Method emfManagerGetInstanceMethod,
                       Field entityRenderCountField,
                       Method stateOfEntityOrEntityStateMethod,
                       Method etfStateCurrentMethod,
                       Method etfMountMethod,
                       Method etfUnMountMethod) {
            this.modelField = modelField;
            this.emfModelPartRootClass = emfModelPartRootClass;
            this.containsCustomAnimsField = containsCustomAnimsField;
            this.doVariantCheckMethod = doVariantCheckMethod;
            this.hasAnimationMethod = hasAnimationMethod;
            this.animateMethod = animateMethod;
            this.emfEntityRenderStateClass = emfEntityRenderStateClass;
            this.emfManagerGetInstanceMethod = emfManagerGetInstanceMethod;
            this.entityRenderCountField = entityRenderCountField;
            this.stateOfEntityOrEntityStateMethod = stateOfEntityOrEntityStateMethod;
            this.etfStateCurrentMethod = etfStateCurrentMethod;
            this.etfMountMethod = etfMountMethod;
            this.etfUnMountMethod = etfUnMountMethod;
        }

        static Bridge create() {
            if (!FabricLoader.getInstance().isModLoaded("entity_model_features")) {
                return null;
            }
            try {
                Field modelField = null;
                for (Field field : ShulkerBoxRenderer.class.getDeclaredFields()) {
                    if (Model.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        modelField = field;
                        break;
                    }
                }
                if (modelField == null) {
                    throw new NoSuchFieldException("ShulkerBoxRenderer model field");
                }
                Class<?> emfModelPartRootClass = Class.forName(
                        "traben.entity_model_features.models.parts.EMFModelPartRoot");
                Class<?> emfEntityRenderStateClass = Class.forName(
                        "traben.entity_model_features.models.animation.state.EMFEntityRenderState");
                Field containsCustomAnimsField = emfModelPartRootClass.getField("containsCustomAnims");
                Method doVariantCheckMethod = emfModelPartRootClass.getMethod(
                        "doVariantCheck", emfEntityRenderStateClass);
                Method hasAnimationMethod = emfModelPartRootClass.getMethod("hasAnimation");
                Method animateMethod = emfModelPartRootClass.getMethod("animate");

                Class<?> emfManagerClass = Class.forName("traben.entity_model_features.EMFManager");
                Method emfManagerGetInstanceMethod = emfManagerClass.getMethod("getInstance");
                Field entityRenderCountField = emfManagerClass.getField("entityRenderCount");

                Class<?> etfApiClass = Class.forName("traben.entity_texture_features.ETFApi");
                Method stateOfEntityOrEntityStateMethod = etfApiClass.getMethod(
                        "stateOfEntityOrEntityState", Object.class);

                Class<?> etfRenderStateClass = Class.forName(
                        "traben.entity_texture_features.features.state.ETFEntityRenderState");
                Class<?> etfStateClass = Class.forName("traben.entity_texture_features.features.state.ETFState");
                Method etfStateCurrentMethod = etfStateClass.getMethod("state");
                Method etfMountMethod = etfStateClass.getMethod("mount", etfRenderStateClass);
                Method etfUnMountMethod = etfStateClass.getMethod("unMount");
                return new Bridge(
                        modelField,
                        emfModelPartRootClass,
                        containsCustomAnimsField,
                        doVariantCheckMethod,
                        hasAnimationMethod,
                        animateMethod,
                        emfEntityRenderStateClass,
                        emfManagerGetInstanceMethod,
                        entityRenderCountField,
                        stateOfEntityOrEntityStateMethod,
                        etfStateCurrentMethod,
                        etfMountMethod,
                        etfUnMountMethod);
            } catch (Throwable throwable) {
                BundleBadges.LOGGER.warn(
                        "EMF shulker box animation bridge unavailable; falling back to vanilla lid motion", throwable);
                return null;
            }
        }

        @SuppressWarnings("unchecked")
        Matrix4f lidDeltaTransform(ShulkerBoxRenderer renderer, ShulkerBoxRenderState renderState) {
            if (this.failed) {
                return null;
            }
            Model<Float> model = null;
            boolean mounted = false;
            try {
                model = (Model<Float>) this.modelField.get(renderer);
                if (model == null) {
                    return null;
                }
                ModelPart root = model.root();
                if (!this.emfModelPartRootClass.isInstance(root)) {
                    return null;
                }
                if (!this.containsCustomAnimsField.getBoolean(root)) {
                    return null;
                }
                Object etfState = this.stateOfEntityOrEntityStateMethod.invoke(null, renderState);
                if (etfState == null || !this.emfEntityRenderStateClass.isInstance(etfState)) {
                    return null;
                }
                if (this.etfStateCurrentMethod.invoke(null) != etfState) {
                    this.etfMountMethod.invoke(null, etfState);
                    mounted = true;
                }
                this.doVariantCheckMethod.invoke(root, etfState);
                if (!(boolean) this.hasAnimationMethod.invoke(root)) {
                    return null;
                }
                Object manager = this.emfManagerGetInstanceMethod.invoke(null);
                Map<String, Matrix4f> animatedPoses = evaluateAndCapture(model, root, manager, renderState.progress);
                Map<String, Matrix4f> closedPoses = evaluateAndCapture(model, root, manager, 0.0f);
                String lidPath = selectLidPart(closedPoses, animatedPoses);
                if (lidPath == null) {
                    return null;
                }
                Matrix4fc modelMatrix = ShulkerBoxRenderer.modelTransform(renderState.direction).getMatrix();
                return computeLidDelta(modelMatrix, closedPoses.get(lidPath), animatedPoses.get(lidPath));
            } catch (Throwable throwable) {
                if (!this.failed) {
                    this.failed = true;
                    BundleBadges.LOGGER.warn(
                            "Failed to read EMF shulker box animation; falling back to vanilla lid motion", throwable);
                }
                return null;
            } finally {
                if (model != null) {
                    try {
                        model.setupAnim(renderState.progress);
                    } catch (Throwable ignored) {
                    }
                }
                if (mounted) {
                    try {
                        this.etfUnMountMethod.invoke(null);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        private Map<String, Matrix4f> evaluateAndCapture(Model<Float> model, ModelPart root, Object manager,
                                                         float progress) throws ReflectiveOperationException {
            model.setupAnim(progress);
            bumpRenderCount(manager);
            this.animateMethod.invoke(root);
            // Bump again so the deferred ModelFeatureRenderer draw later in the frame still runs EMF animation.
            bumpRenderCount(manager);
            Map<String, Matrix4f> poses = new LinkedHashMap<>();
            PoseStack scratch = new PoseStack();
            root.visit(scratch, (pose, path, index, cube) -> {
                if (!path.isEmpty()) {
                    poses.putIfAbsent(path, new Matrix4f(pose.pose()));
                }
            });
            return poses;
        }

        private void bumpRenderCount(Object manager) throws IllegalAccessException {
            this.entityRenderCountField.setLong(manager, this.entityRenderCountField.getLong(manager) + 1L);
        }
    }
}
