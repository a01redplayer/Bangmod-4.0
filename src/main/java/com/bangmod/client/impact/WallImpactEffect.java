package com.bangmod.client.impact;

import com.bangmod.BangMod;
import com.bangmod.client.BangTextures;
import com.bangmod.client.InkShapes;
import com.bangmod.impact.BangImpact;
import com.bangmod.impact.CraterShape;
import com.bangmod.impact.ImpactTiming;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The wall half of a Bang impact. The server removes the blocks (TerrainEffects); this draws what goes with it,
 * from the same BangImpact and the same CraterShape, so everything lines up with the real hole:
 *  - cracks in the blocks around the rim, with long cracks running outward
 *  - a ring of shattered edge and black streaks painted on the wall around the crater
 *  - a dark ink splat on the floor of the cavity (the dark centre of the impact)
 *  - ink droplets spraying across the wall
 */
@Mod.EventBusSubscriber(modid = BangMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class WallImpactEffect {

    /** A flat ink mark lying on the wall (or the cavity floor). */
    private static final class Decal {
        final Vec3 center, u, v, n;
        final float halfU, halfV;
        final ResourceLocation texture;
        final long start;

        Decal(Vec3 center, Vec3 u, Vec3 v, Vec3 n, float halfU, float halfV, ResourceLocation texture, long start) {
            this.center = center;
            this.u = u;
            this.v = v;
            this.n = n;
            this.halfU = halfU;
            this.halfV = halfV;
            this.texture = texture;
            this.start = start;
        }
    }

    /** A cracked block that fades back to normal. */
    private static final class Crack {
        final int id;
        final BlockPos pos;
        final int stage;
        final long start;
        int shown = -2;

        Crack(int id, BlockPos pos, int stage, long start) {
            this.id = id;
            this.pos = pos;
            this.stage = stage;
            this.start = start;
        }
    }

    private static final List<Decal> DECALS = new ArrayList<>();
    private static final List<Crack> CRACKS = new ArrayList<>();
    /** Fake "breaker" ids for crack overlays; negative so they never clash with real players. */
    private static int nextCrackId = -100000;
    private static ClientLevel lastLevel;

    private static final double RENDER_DISTANCE_SQ = 128.0 * 128.0;

    private WallImpactEffect() {}

    // ===== Start =====

    static void start(ClientLevel level, BangImpact impact) {
        CraterShape shape = CraterShape.of(impact);
        long now = level.getGameTime();

        // Cracks around the rim and running outward
        for (Map.Entry<BlockPos, Integer> e : shape.crackStages().entrySet()) {
            if (level.getBlockState(e.getKey()).isAir()) continue;
            CRACKS.add(new Crack(nextCrackId--, e.getKey(), e.getValue(), now));
        }

        Vec3 n = shape.normal();
        Vec3 u = shape.uAxis();
        Vec3 v = shape.vAxis();
        Vec3 faceCenter = Vec3.atCenterOf(shape.center()).add(n.scale(0.5));
        float rx = impact.craterRx() + 0.5F;
        float ry = impact.craterRy() + 0.5F;

        if (impact.carve()) {
            // Shattered rim and long streaks around the hole (the middle of this mark is empty)
            DECALS.add(new Decal(faceCenter.add(n.scale(0.012)), u, v, n,
                    (float) (rx / InkShapes.RING_INNER), (float) (ry / InkShapes.RING_INNER), BangTextures.CRATER_RING, now));
            // Dark impact splat on the floor of the cavity
            Vec3 floor = faceCenter.subtract(n.scale(shape.centerDepth())).add(n.scale(0.012));
            DECALS.add(new Decal(floor, u, v, n, rx * 1.2F, rx * 1.2F, BangTextures.CAP, now));
        } else {
            // Nothing is removed: leave a dark scorch of ink on the wall instead
            DECALS.add(new Decal(faceCenter.add(n.scale(0.012)), u, v, n, rx * 2.2F, rx * 2.2F, BangTextures.INK, now));
        }

        ImpactParticles.wallImpact(level, faceCenter, n);
    }

    // ===== Per tick: cracks fade out =====

    public static void clientTick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level != lastLevel) {
            CRACKS.clear();
            DECALS.clear();
            lastLevel = level;
        }
        if (level == null || CRACKS.isEmpty()) return;

        long now = level.getGameTime();
        Iterator<Crack> it = CRACKS.iterator();
        while (it.hasNext()) {
            Crack c = it.next();
            long age = now - c.start;
            int stage = age < ImpactTiming.CRACK_HOLD
                    ? c.stage
                    : c.stage - (int) ((age - ImpactTiming.CRACK_HOLD) / ImpactTiming.CRACK_FADE_STEP);
            if (stage < 0) {
                level.destroyBlockProgress(c.id, c.pos, -1);
                it.remove();
            } else if (stage != c.shown) {
                level.destroyBlockProgress(c.id, c.pos, stage);
                c.shown = stage;
            }
        }
    }

    // ===== Drawing the ink marks =====

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || DECALS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        BangTextures.ensureCreated();
        long now = level.getGameTime();
        float pt = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        Iterator<Decal> it = DECALS.iterator();
        while (it.hasNext()) {
            Decal d = it.next();
            float age = (now - d.start) + pt;
            if (age > ImpactTiming.DECAL_LIFE + ImpactTiming.DECAL_FADE) {
                it.remove();
                continue;
            }
            if (cam.distanceToSqr(d.center) > RENDER_DISTANCE_SQ) continue;
            float alpha = 1.0F - smoothstep(ImpactTiming.DECAL_LIFE, ImpactTiming.DECAL_LIFE + ImpactTiming.DECAL_FADE, age);

            int light = LevelRenderer.getLightColor(level, BlockPos.containing(d.center.add(d.n.scale(0.5))));
            ps.pushPose();
            ps.translate(d.center.x - cam.x, d.center.y - cam.y, d.center.z - cam.z);
            Matrix4f m = ps.last().pose();
            Matrix3f nm = ps.last().normal();
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(d.texture));
            float[][] corner = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
            for (float[] c : corner) {
                Vec3 p = d.u.scale(c[0] * d.halfU).add(d.v.scale(c[1] * d.halfV));
                vc.vertex(m, (float) p.x, (float) p.y, (float) p.z)
                        .color(1.0F, 1.0F, 1.0F, alpha)
                        .uv(c[2], c[3])
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(nm, (float) d.n.x, (float) d.n.y, (float) d.n.z)
                        .endVertex();
            }
            ps.popPose();
        }
        buffers.endBatch(RenderType.entityTranslucent(BangTextures.CRATER_RING));
        buffers.endBatch(RenderType.entityTranslucent(BangTextures.CAP));
        buffers.endBatch(RenderType.entityTranslucent(BangTextures.INK));
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
