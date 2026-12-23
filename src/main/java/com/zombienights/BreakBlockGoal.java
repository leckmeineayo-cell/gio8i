package com.zombienights;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Зомби с топором или киркой: если к игроку нельзя пройти, подходит к стене на пути и ОДИН раз ломает один блок или дверь
 * (топор: дерево, кирка: железная дверь, камень, булыжник). После этого способность использована.
 */
public class BreakBlockGoal extends Goal {

    public static final String TAG_TOOL = "zombienights_tool";
    public static final String TAG_USED = "zombienights_used";

    public enum Kind {
        AXE("axe"),
        PICKAXE("pickaxe");

        public final String tag;

        Kind(String tag) {
            this.tag = tag;
        }

        public static Kind fromTag(String tag) {
            for (Kind k : values()) {
                if (k.tag.equals(tag)) {
                    return k;
                }
            }
            return null;
        }
    }

    private final Zombie mob;
    private final Kind kind;
    private int cooldown;
    private int ticks;
    private BlockPos wall;

    public BreakBlockGoal(Zombie mob, Kind kind) {
        this.mob = mob;
        this.kind = kind;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private boolean used() {
        return mob.getPersistentData().getBoolean(TAG_USED);
    }

    public boolean canBreak(BlockState s) {
        if (kind == Kind.AXE) {
            return s.is(BlockTags.PLANKS) || s.is(BlockTags.LOGS) || s.is(BlockTags.WOODEN_DOORS)
                    || s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(BlockTags.WOODEN_FENCES)
                    || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOODEN_SLABS)
                    || s.is(BlockTags.WOODEN_STAIRS);
        }
        return s.is(Blocks.IRON_DOOR) || s.is(Blocks.STONE) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.STONE_BRICKS);
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || used()) {
            return false;
        }
        if (mob.distanceToSqr(target) > 32.0D * 32.0D) {
            return false;
        }
        if (--cooldown > 0) {
            return false;
        }
        cooldown = 10;

        // Если путь к игроку есть, ломать ничего не надо
        var path = mob.getNavigation().createPath(target, 0);
        if (path != null && path.canReach()) {
            return false;
        }

        BlockHitResult hit = mob.level().clip(new ClipContext(mob.getEyePosition(), target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        if (hit.getType() != HitResult.Type.BLOCK || !canBreak(mob.level().getBlockState(hit.getBlockPos()))) {
            return false;
        }
        wall = hit.getBlockPos();
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return wall != null && !used() && ticks < 200 && mob.getTarget() != null && mob.getTarget().isAlive();
    }

    @Override
    public void start() {
        ticks = 0;
    }

    @Override
    public void stop() {
        wall = null;
    }

    @Override
    public void tick() {
        ticks++;
        Vec3 center = Vec3.atCenterOf(wall);
        mob.getLookControl().setLookAt(center.x, center.y, center.z);

        double dx = center.x - mob.getX();
        double dz = center.z - mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        if (horizontal > 2.0D) {
            if (ticks % 10 == 1) {
                Vec3 dir = new Vec3(dx, 0.0D, dz).normalize();
                Vec3 approach = new Vec3(center.x - dir.x * 1.2D, mob.getY(), center.z - dir.z * 1.2D);
                mob.getNavigation().moveTo(approach.x, approach.y, approach.z, 1.0D);
            }
            return;
        }

        // Рядом со стеной: ломаем ровно ОДИН блок (дверь считается за один блок)
        Level level = mob.level();
        BlockPos target = wall;
        BlockState state = level.getBlockState(target);
        if (canBreak(state)) {
            if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
                target = target.below();
            }
            level.destroyBlock(target, true, mob);
            mob.swing(InteractionHand.MAIN_HAND);
            mob.getPersistentData().putBoolean(TAG_USED, true);
        }
        wall = null;
    }
}
