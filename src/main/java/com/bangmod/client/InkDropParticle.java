package com.bangmod.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import javax.annotation.Nullable;

/** A flung droplet of blood (dark red, sometimes brighter): a small hand-drawn blot that arcs and falls. */
public class InkDropParticle extends TextureSheetParticle {

    protected InkDropParticle(ClientLevel level, double x, double y, double z,
                              double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.gravity = 0.8F;
        this.friction = 0.97F;
        this.hasPhysics = true;
        this.lifetime = 22 + this.random.nextInt(22);
        this.quadSize = 0.05F + this.random.nextFloat() * 0.09F;
        float[] c = this.random.nextFloat() < 0.25F ? BloodPalette.accent() : BloodPalette.main();
        this.setColor(c[0], c[1], c[2]);
        this.roll = this.oRoll = this.random.nextFloat() * 6.2832F;
        this.pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        int fadeTicks = 8;
        if (this.age > this.lifetime - fadeTicks) {
            this.alpha = Math.max(0.0F, (this.lifetime - this.age) / (float) fadeTicks);
        }
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new InkDropParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
