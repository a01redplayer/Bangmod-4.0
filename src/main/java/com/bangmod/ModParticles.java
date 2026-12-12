package com.bangmod;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The ink droplet particle (sprites in assets/bangmod/textures/particle, listed in assets/bangmod/particles/ink_drop.json). */
public class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, BangMod.MODID);

    public static final RegistryObject<SimpleParticleType> INK_DROP =
            PARTICLES.register("ink_drop", () -> new SimpleParticleType(false));
}
