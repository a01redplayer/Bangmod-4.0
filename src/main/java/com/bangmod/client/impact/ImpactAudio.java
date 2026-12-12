package com.bangmod.client.impact;

import com.bangmod.BangAbility;
import com.bangmod.ModSounds;
import com.bangmod.impact.BangImpact;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * The Bang sound for everyone except the shooter. The shooter's own game plays it the instant they release
 * (so it lines up with their hand flick); everyone else plays it when the impact arrives, so it lands
 * together with the ink, the cut and the crater on their screen.
 */
final class ImpactAudio {
    private ImpactAudio() {}

    static void play(ClientLevel level, BangImpact impact) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && me.getId() == impact.shooterId()) return; // already played at release
        level.playLocalSound(impact.origin().x, impact.origin().y, impact.origin().z,
                ModSounds.BANG.get(), SoundSource.PLAYERS, BangAbility.OTHERS_VOLUME, 1.0F, false);
    }
}
