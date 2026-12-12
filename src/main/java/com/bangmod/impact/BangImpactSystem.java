package com.bangmod.impact;

import com.bangmod.BangAbility;
import com.bangmod.network.BangImpactPacket;
import com.bangmod.network.ModNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.PacketDistributor;

/**
 * Coordinates one Bang on the server: work out the impact once, let each system act on it, tell the clients.
 * The systems themselves (TargetEffects, TerrainEffects, and on the client the separation, wall, particle and
 * audio effects) only ever read the BangImpact.
 */
public final class BangImpactSystem {

    /** Clients within this many blocks of the shooter are told (shots reach 64 blocks, so everyone who can see it is covered). */
    private static final double NOTIFY_RADIUS = 128.0;

    private BangImpactSystem() {}

    public static void fire(ServerPlayer player, ServerLevel level) {
        BangImpact impact = ImpactCalculator.compute(player, level,
                e -> !e.getPersistentData().contains(BangAbility.DOOM_KEY));

        Entity target = impact.hasTarget() ? level.getEntity(impact.targetId()) : null;
        if (target != null) {
            TargetEffects.apply(level, player, impact, target);
        }
        TerrainEffects.carve(level, player, impact);

        // One message carries the whole impact, so every client draws the same thing in the same place
        PacketDistributor.TargetPoint area = new PacketDistributor.TargetPoint(
                impact.origin().x, impact.origin().y, impact.origin().z, NOTIFY_RADIUS, level.dimension());
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> area), new BangImpactPacket(impact));
    }
}
