package com.bangmod.client.impact;

import com.bangmod.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Ink droplets for the impact. Positions and directions always come from the BangImpact. */
final class ImpactParticles {
    private ImpactParticles() {}

    /** Droplets flung from the cut, away from the shooter. */
    static void targetImpact(ClientLevel level, Vec3 at, Vec3 direction) {
        RandomSource rand = level.random;
        for (int i = 0; i < 18; i++) {
            Vec3 v = direction.scale(0.15 + rand.nextDouble() * 0.30)
                    .add((rand.nextDouble() - 0.5) * 0.22, (rand.nextDouble() - 0.4) * 0.22, (rand.nextDouble() - 0.5) * 0.22);
            level.addParticle(ModParticles.INK_DROP.get(), at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }

    /** Droplets spraying outward across the wall from the crater. */
    static void wallImpact(ClientLevel level, Vec3 faceCenter, Vec3 normal) {
        RandomSource rand = level.random;
        for (int i = 0; i < 16; i++) {
            Vec3 spread = new Vec3(rand.nextDouble() - 0.5, rand.nextDouble() - 0.5, rand.nextDouble() - 0.5);
            spread = spread.subtract(normal.scale(spread.dot(normal)));
            if (spread.lengthSqr() < 1.0E-4) continue;
            Vec3 v = spread.normalize().scale(0.08 + rand.nextDouble() * 0.22).add(normal.scale(0.03 + rand.nextDouble() * 0.05));
            level.addParticle(ModParticles.INK_DROP.get(),
                    faceCenter.x + normal.x * 0.05, faceCenter.y + normal.y * 0.05, faceCenter.z + normal.z * 0.05,
                    v.x, v.y, v.z);
        }
    }

    /** A single drip, used while a cut mob bleeds ink. */
    static void drip(ClientLevel level, Vec3 at) {
        level.addParticle(ModParticles.INK_DROP.get(), at.x, at.y, at.z, 0.0, -0.01, 0.0);
    }
}
