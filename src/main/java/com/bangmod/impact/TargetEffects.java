package com.bangmod.impact;

import com.bangmod.BangAbility;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Server side: what Bang does to the thing it hit (damage, or the delayed consume for mobs). */
public final class TargetEffects {

    private TargetEffects() {}

    public static void apply(ServerLevel level, ServerPlayer player, BangImpact impact, Entity target) {
        if (impact.kind() == ImpactKind.MOB && target instanceof Mob mob) {
            // The mob is condemned: it freezes and is consumed over doomTicks (see BangEvents)
            CompoundTag tag = mob.getPersistentData();
            tag.putLong(BangAbility.DOOM_KEY, level.getGameTime() + impact.doomTicks());
            tag.putUUID(BangAbility.DOOM_BY_KEY, player.getUUID());
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setDeltaMovement(Vec3.ZERO);
            mob.setNoAi(true);
        } else if (impact.kind() == ImpactKind.ENTITY) {
            // Other players, armor stands, etc.: the original instant crush
            target.hurt(player.damageSources().playerAttack(player), BangAbility.DAMAGE);
            if (BangAbility.SLAM_FORCE > 0) {
                target.setDeltaMovement(target.getDeltaMovement().add(0, -BangAbility.SLAM_FORCE, 0));
                target.hurtMarked = true;
            }
        }
    }
}
