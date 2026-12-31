package dev.bundlebadges.badge;

import dev.bundlebadges.BundleBadges;
import java.util.Objects;
import net.minecraft.core.Direction;
//? if >=26.4 {
import net.minecraft.core.HolderGetter;
//?} else {
/*import net.minecraft.core.HolderLookup;
*///?}
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public record ShulkerBadgePlacement(Direction face, Direction facing) {
    public static final String FACE_KEY = "bundle_badges:badge_face";
    public static final String FACING_KEY = "bundle_badges:badge_facing";

    public ShulkerBadgePlacement {
        Objects.requireNonNull(face, "face");
        facing = face.getAxis().isHorizontal() ? Direction.NORTH : effectiveFacing(facing);
    }

    public static ShulkerBadgePlacement resolve(Direction shulkerFacing, Direction nearestLooking,
                                                Direction horizontalFacing) {
        Direction preferred = nearestLooking.getOpposite();
        Direction face = preferred == shulkerFacing.getOpposite() ? shulkerFacing : preferred;
        return new ShulkerBadgePlacement(face, effectiveFacing(horizontalFacing));
    }

    public static ShulkerBadgePlacement onLid(Direction shulkerFacing, Direction horizontalFacing) {
        return new ShulkerBadgePlacement(shulkerFacing, effectiveFacing(horizontalFacing));
    }

    public static ShulkerBadgePlacement forClickedFace(Direction clickedFace, Direction horizontalFacing) {
        return new ShulkerBadgePlacement(clickedFace, effectiveFacing(horizontalFacing));
    }

    public static Direction effectiveFace(Direction shulkerFacing, Direction storedFace) {
        return storedFace != null ? storedFace : shulkerFacing;
    }

    public static Direction effectiveFacing(Direction storedFacing) {
        return storedFacing != null && storedFacing.getAxis().isHorizontal() ? storedFacing : Direction.NORTH;
    }

    public static boolean isOnBase(Direction shulkerFacing, Direction badgeFace) {
        return badgeFace == shulkerFacing.getOpposite();
    }

    public static ShulkerBadgePlacement effective(Direction shulkerFacing, ShulkerBadgePlacement stored) {
        return new ShulkerBadgePlacement(
                effectiveFace(shulkerFacing, stored == null ? null : stored.face()),
                effectiveFacing(stored == null ? null : stored.facing()));
    }

    public static void applyBadgeComponent(ShulkerBoxBlockEntity shulker, ItemStackTemplate nextBadge) {
        if (nextBadge == null) {
            shulker.setComponents(shulker.components().filter(type -> type != BadgeData.COMPONENT));
        } else {
            shulker.setComponents(DataComponentMap.builder()
                    .addAll(shulker.components())
                    .set(BadgeData.COMPONENT, nextBadge)
                    .build());
        }
    }

    public static void save(ValueOutput output, ShulkerBadgePlacement placement) {
        if (placement == null) {
            return;
        }
        output.putString(FACE_KEY, placement.face().getSerializedName());
        if (placement.face().getAxis().isVertical()) {
            output.putString(FACING_KEY, placement.facing().getSerializedName());
        }
    }

    public static ShulkerBadgePlacement load(ValueInput input) {
        Direction face = input.getString(FACE_KEY).map(Direction::byName).orElse(null);
        if (face == null) {
            return null;
        }
        Direction facing = input.getString(FACING_KEY).map(Direction::byName).orElse(null);
        return new ShulkerBadgePlacement(face, effectiveFacing(facing));
    }

    public static void writeUpdateTag(CompoundTag tag, ShulkerBoxBlockEntity blockEntity,
                                      ShulkerBadgePlacement placement,
                                      //? if >=26.4 {
                                      HolderGetter.Provider registries
                                      //?} else {
                                      /*HolderLookup.Provider registries
                                      *///?}
    ) {
        if (!BadgeTarget.isVanillaShulkerBlock(blockEntity.getBlockState().getBlock())) {
            return;
        }
        ItemStackTemplate badge = blockEntity.components().get(BadgeData.COMPONENT);
        if (badge == null) {
            return;
        }
        DataComponentMap badgeOnly = DataComponentMap.builder().set(BadgeData.COMPONENT, badge).build();
        DataComponentMap.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), badgeOnly)
                .resultOrPartial(error -> BundleBadges.LOGGER.warn("Failed to encode shulker badge update tag: {}", error))
                .ifPresent(encoded -> {
                    if (encoded instanceof CompoundTag badgeComponents) {
                        if (tag.get("components") instanceof CompoundTag existing) {
                            existing.merge(badgeComponents);
                        } else {
                            tag.put("components", badgeComponents);
                        }
                    }
                });
        if (placement != null) {
            tag.putString(FACE_KEY, placement.face().getSerializedName());
            if (placement.face().getAxis().isVertical()) {
                tag.putString(FACING_KEY, placement.facing().getSerializedName());
            }
        }
    }
}
