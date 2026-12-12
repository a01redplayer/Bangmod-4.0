package com.bangmod;

import com.bangmod.impact.BangImpactSystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * The "bang" ability. Runs on the server when the player releases the bang key.
 * It checks the cooldown, then hands over to the Bang Impact System (see the impact package),
 * which works out where it lands once and drives every effect from that.
 *
 * Easy settings to tweak are right below. Crater settings are in config/bangmod-common.toml.
 */
public class BangAbility {

    // ===== SETTINGS =====
    /** How far away (in blocks) you can bang something. */
    public static final double RANGE = 64.0;
    /** Damage for targets that are not mobs (other players, armor stands). 100 kills almost anything. */
    public static final float DAMAGE = 100.0F;
    /** Cooldown between uses, in ticks (20 ticks = 1 second). */
    public static final int COOLDOWN_TICKS = 40;
    /** How hard non-mob targets get slammed downward (0 = not at all). */
    public static final double SLAM_FORCE = 1.0;
    /**
     * How long a mob takes to be consumed after being hit, in ticks (200 = 10 seconds).
     * Set to 0 to go back to the old behavior (instant kill).
     */
    public static final int DOOM_TICKS = 200;
    /** Bang sound volume for the person using it. */
    public static final float SHOOTER_VOLUME = 0.9F;
    /** Bang sound volume for everyone else. Above 1 makes it carry further (1.5 = about 24 blocks). */
    public static final float OTHERS_VOLUME = 1.5F;
    // ====================

    private static final String COOLDOWN_KEY = "bangmod_last_use";
    /** Game time when a hit mob will die. Stored on the mob so it survives saving and reloading. */
    public static final String DOOM_KEY = "bangmod_doom_at";
    /** Who banged the mob, so the kill (loot and XP) is credited to them. */
    public static final String DOOM_BY_KEY = "bangmod_doom_by";

    /** Whether a hit on this entity starts the delayed consume (vs. the instant crush). */
    public static boolean dooms(Entity target) {
        return target instanceof Mob && DOOM_TICKS > 0;
    }

    public static void use(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();

        // Cooldown check
        CompoundTag data = player.getPersistentData();
        long now = level.getGameTime();
        long lastUse = data.getLong(COOLDOWN_KEY);
        if (now - lastUse < COOLDOWN_TICKS && now >= lastUse) {
            return;
        }
        data.putLong(COOLDOWN_KEY, now);

        player.swing(InteractionHand.MAIN_HAND, true);
        player.displayClientMessage(Component.literal("BANG."), true);

        // Everything else happens from one shared impact
        BangImpactSystem.fire(player, level);
    }
}
