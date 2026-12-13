package com.bangmod.impact;

import com.bangmod.BangAbility;
import com.bangmod.config.BangConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * The one place that works out where Bang lands. It runs once, on the server, and produces a BangImpact
 * that every other system reads. Nothing else is allowed to re-aim or recompute the hit.
 */
public final class ImpactCalculator {

    private ImpactCalculator() {}

    public static BangImpact compute(Player player, Level level, Predicate<Entity> allowed) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 end = eye.add(look.scale(BangAbility.RANGE));
        long time = level.getGameTime();
        long seed = time * 31L + player.getId() * 7919L + Double.doubleToLongBits(eye.x * 13.0 + eye.z * 17.0);

        // Stop at walls so you can't bang through them
        BlockHitResult blockHit = level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
        if (hitBlock) {
            end = blockHit.getLocation();
        }

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(BangAbility.RANGE)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                level, player, eye, end, searchBox,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e.isPickable() && allowed.test(e));

        if (entityHit == null) {
            if (!hitBlock) {
                return build(seed, player, time, eye, look, ImpactKind.MISS, null, eye, null, 0, blockHit, false);
            }
            return build(seed, player, time, eye, look, ImpactKind.WALL, null, blockHit.getLocation(), null, 0, blockHit, true);
        }

        // Where the force landed on the target, kept on the surface of its hitbox
        Entity target = entityHit.getEntity();
        AABB box = target.getBoundingBox();
        Optional<Vec3> clip = box.inflate(0.3).clip(eye, end);
        Vec3 raw = clip.orElse(box.getCenter());
        Vec3 point = new Vec3(
                Mth.clamp(raw.x, box.minX, box.maxX),
                Mth.clamp(raw.y, box.minY, box.maxY),
                Mth.clamp(raw.z, box.minZ, box.maxZ));

        boolean doom = BangAbility.dooms(target);

        // Does the force carry on into a wall behind the target?
        BlockHitResult behind = level.clip(new ClipContext(
                point, point.add(look.scale(BangConfig.WALL_REACH.get())),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean wall = behind.getType() == HitResult.Type.BLOCK;

        return build(seed, player, time, eye, look, doom ? ImpactKind.MOB : ImpactKind.ENTITY,
                target, point, target, doom ? BangAbility.DOOM_TICKS : 0, behind, wall);
    }

    private static BangImpact build(long seed, Player player, long time, Vec3 eye, Vec3 look, ImpactKind kind,
                                    Entity target, Vec3 point, Entity splitTarget, int doomTicks,
                                    BlockHitResult wallHit, boolean hasWall) {
        // Cut of the target
        SplitMode split = SplitMode.NONE;
        Vec3 cutPoint = Vec3.ZERO;
        Vec3 cutNormal = new Vec3(0, 1, 0);
        float gap = 0.0F, bandRx = 0.0F, bandRy = 0.0F;

        if (kind == ImpactKind.MOB && splitTarget != null) {
            float w = splitTarget.getBbWidth();
            float h = splitTarget.getBbHeight();
            Vec3 off = point.subtract(splitTarget.position());

            if (Math.max(w, h) > 3.0F) {
                // Too big to cut in two cleanly (ghast, dragon...): erase a band instead
                split = SplitMode.BAND;
                cutPoint = new Vec3(0, Mth.clamp((float) off.y, 0.2F * h, 0.8F * h), 0);
                bandRx = Math.max(0.25F, w * 0.9F);
                bandRy = Mth.clamp(h * 0.18F, 0.2F, 0.9F);
            } else if (w < 0.45F && h < 0.45F) {
                split = SplitMode.NONE; // too small for a visible cut
            } else if (h >= w * 1.1F) {
                // Upright mob (zombie, skeleton, creeper, villager...): cut across the waist, top half flies
                // The middle of the body is simply gone (like the panel): the head and shoulders are one piece,
                // the legs another, with the torso erased between them
                split = SplitMode.SPLIT;
                gap = 0.34F * h;
                cutPoint = new Vec3(0, Mth.clamp((float) off.y, 0.48F * h, 0.62F * h), 0);
                cutNormal = new Vec3(0, 1, 0);
            } else {
                // Long, low mob (cow, pig, spider...): cut across the body, the half further along the shot flies
                split = SplitMode.SPLIT;
                gap = Mth.clamp(0.34F * Math.max(w, h), 0.1F, 0.7F);
                double yaw = Math.toRadians(((LivingEntity) splitTarget).yBodyRot);
                Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
                double sign = look.dot(forward) >= 0 ? 1.0 : -1.0;
                cutNormal = forward.scale(sign);
                cutPoint = cutNormal.scale(off.dot(cutNormal)).add(0, h * 0.5, 0);
            }
        }

        // Wall
        BlockPos wallPos = BlockPos.ZERO;
        Direction wallFace = Direction.NORTH;
        float rx = 0, ry = 0, depth = 0;
        boolean carve = false;
        if (hasWall) {
            wallPos = wallHit.getBlockPos();
            wallFace = wallHit.getDirection();
            rx = BangConfig.CRATER_RADIUS.get().floatValue();
            ry = rx * 1.55F;
            depth = BangConfig.CRATER_DEPTH.get().floatValue();
            carve = BangConfig.TERRAIN_DESTRUCTION.get();
        }

        return new BangImpact(seed, player.getId(), time, eye, look, kind,
                target == null ? -1 : target.getId(), point,
                split, cutPoint, cutNormal, gap, bandRx, bandRy, doomTicks,
                hasWall, wallPos, wallFace, rx, ry, depth, carve);
    }
}
