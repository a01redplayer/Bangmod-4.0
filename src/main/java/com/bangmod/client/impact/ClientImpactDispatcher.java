package com.bangmod.client.impact;

import com.bangmod.impact.BangImpact;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * Client entry point for a Bang impact. It only hands the one BangImpact to each effect;
 * every effect takes its position, direction and timing from it and nothing else.
 */
public final class ClientImpactDispatcher {
    private ClientImpactDispatcher() {}

    public static void onImpact(BangImpact impact) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        ImpactAudio.play(level, impact);

        if (impact.hasTarget()) {
            Entity target = level.getEntity(impact.targetId());
            if (target != null) {
                TargetSplitEffect.start(level, impact, target);
            }
        }
        if (impact.hasWall()) {
            WallImpactEffect.start(level, impact);
        }
    }
}
