package com.bangmod.client.impact;

import com.bangmod.BangMod;
import com.bangmod.client.BangTextures;
import com.bangmod.client.DissolveVertexConsumer;
import com.bangmod.impact.BangImpact;
import com.bangmod.impact.ImpactKind;
import com.bangmod.impact.ImpactTiming;
import com.bangmod.impact.SplitMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The target half of a Bang impact. A hit mob is drawn in two pieces: cut across the body at the impact point,
 * the half further along the shot knocked away, the other half leaning, a black inked face on each cut, and ink
 * bursting out of the wound. (Huge mobs get an erased band instead, tiny ones just the ink.)
 * After that the slow consume from before carries on: darkness creeping, then dissolving away.
 * Everything is placed from the BangImpact's cut point, cut normal and shot direction.
 */
@Mod.EventBusSubscriber(modid = BangMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TargetSplitEffect {

    private static final class Mark {
        final long start;
        final int duration;
        final boolean doom;
        final boolean hasWall;    // a wall behind the target takes the big splatter, so the gap stays empty
        final SplitMode split;
        final Vec3 impactPoint;   // relative to the entity
        final Vec3 cutPoint;      // relative to the entity
        final Vec3 normal;        // unit; the positive-side half is the one that flies
        final Vec3 direction;     // unit, the shot
        final float gap, bandRx, bandRy;
        final float width, height;
        final float spin;         // random rotation so every ink burst looks different

        Mark(long start, BangImpact impact, Entity e) {
            this.start = start;
            this.doom = impact.kind() == ImpactKind.MOB;
            this.hasWall = impact.hasWall();
            this.duration = doom ? Math.max(1, impact.doomTicks()) : ImpactTiming.BURST_END;
            this.split = doom ? impact.split() : SplitMode.NONE;
            this.impactPoint = impact.point().subtract(e.position());
            this.cutPoint = doom ? impact.cutPoint() : this.impactPoint;
            this.normal = impact.cutNormal();
            this.direction = impact.direction();
            this.gap = impact.cutGap();
            this.bandRx = impact.bandRx();
            this.bandRy = impact.bandRy();
            this.width = e.getBbWidth();
            this.height = e.getBbHeight();
            this.spin = (float) ((impact.seed() & 0xFFFF) % 360);
        }

        float age(long now, float pt) {
            return (now - start) + pt;
        }
    }

    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static ClientLevel lastLevel;
    private static boolean innerRender;
    private static boolean suppressNameTag;

    private static final DustParticleOptions INK_SPECK = new DustParticleOptions(new Vector3f(0.02F, 0.02F, 0.025F), 1.0F);

    private TargetSplitEffect() {}

    // ===== Start =====

    static void start(ClientLevel level, BangImpact impact, Entity entity) {
        Mark mark = new Mark(level.getGameTime(), impact, entity);
        MARKS.put(entity.getId(), mark);
        // Droplets burst out of the wound, in the direction of the shot
        ImpactParticles.targetImpact(level, entity.position().add(mark.cutPoint), mark.direction);
    }

    // ===== Per tick =====

    public static void clientTick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level != lastLevel) {
            MARKS.clear();
            lastLevel = level;
        }
        if (level == null || MARKS.isEmpty()) return;

        long now = level.getGameTime();
        RandomSource rand = level.random;
        Iterator<Map.Entry<Integer, Mark>> it = MARKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Mark> entry = it.next();
            Mark mark = entry.getValue();
            Entity entity = level.getEntity(entry.getKey());
            float t = mark.age(now, 0.0F) / mark.duration;

            if (entity == null || t > (mark.doom ? 1.6F : 1.0F)) {
                it.remove();
                continue;
            }
            if (!mark.doom) continue;

            // Ink drips from the wound while the mob is still being consumed
            if (t < 0.5F && now % 5 == 0 && mark.split != SplitMode.NONE) {
                ImpactParticles.drip(level, entity.position().add(mark.cutPoint).add(
                        (rand.nextDouble() - 0.5) * mark.width * 0.5, 0.0, (rand.nextDouble() - 0.5) * mark.width * 0.5));
            }
            // While dissolving: specks drifting off what's left, building up toward the end
            if (t >= 0.5F && t <= 1.0F) {
                int count = 1 + (int) ((t - 0.5F) * 6.0F);
                for (int i = 0; i < count; i++) {
                    level.addParticle(INK_SPECK,
                            entity.getX() + (rand.nextFloat() - 0.5F) * mark.width,
                            entity.getY() + rand.nextFloat() * mark.height,
                            entity.getZ() + (rand.nextFloat() - 0.5F) * mark.width,
                            0.0, 0.04, 0.0);
                }
            }
        }
    }

    // ===== Drawing a doomed mob =====

    @SubscribeEvent
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (innerRender) return;
        LivingEntity entity = event.getEntity();
        Mark mark = MARKS.get(entity.getId());
        if (mark == null || !mark.doom) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float pt = event.getPartialTick();
        float age = mark.age(mc.level.getGameTime(), pt);
        float t = age / mark.duration;

        float maxR = Mth.sqrt(2.0F * mark.width * mark.width + mark.height * mark.height);
        float spread = Mth.clamp(t / 0.5F, 0.0F, 1.0F) * 1.3F;
        // Only a faint tint at first, so the two pieces stay easy to read; the ink deepens as the dissolve begins
        float darkMax = 0.2F + 0.7F * smoothstep(0.5F, 0.85F, t);
        float dissolve = smoothstep(0.5F, 1.0F, t);
        float front = -0.25F + dissolve * 1.5F + smoothstep(0.85F, 1.0F, t) * 1.5F; // last stretch also eats far-out parts
        boolean dissolving = t >= 0.5F;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource real = event.getMultiBufferSource();
        LivingEntityRenderer renderer = event.getRenderer();
        float yaw = Mth.lerp(pt, entity.yRotO, entity.getYRot());
        // A hit mob stays readable in caves and at night: lit to at least a dim daylight level
        int rawLight = event.getPackedLight();
        int light = LightTexture.pack(Math.max(LightTexture.block(rawLight), 10), Math.max(LightTexture.sky(rawLight), 10));

        event.setCanceled(true);
        innerRender = true;
        try {
            switch (mark.split) {
                case SPLIT -> {
                    // The staying half first (no name tag), then the half that was knocked away
                    suppressNameTag = true;
                    drawHalf(renderer, entity, mark, -1, age, t, maxR, spread, darkMax, front, dissolving, ps, real, yaw, pt, light);
                    suppressNameTag = false;
                    drawHalf(renderer, entity, mark, +1, age, t, maxR, spread, darkMax, front, dissolving, ps, real, yaw, pt, light);
                }
                case BAND -> {
                    DissolveVertexConsumer.Params params = DissolveVertexConsumer.Params.band(
                            mark.impactPoint, (float) mark.cutPoint.y, mark.bandRx, mark.bandRy, maxR, spread, darkMax, front, dissolving);
                    drawPass(renderer, entity, params, ps, real, yaw, pt, light);
                }
                default -> {
                    DissolveVertexConsumer.Params params = DissolveVertexConsumer.Params.none(
                            mark.impactPoint, maxR, spread, darkMax, front, dissolving);
                    drawPass(renderer, entity, params, ps, real, yaw, pt, light);
                }
            }
        } finally {
            innerRender = false;
            suppressNameTag = false;
        }

        // The gap between the halves stays empty and see-through. The big splatter goes on the wall behind
        // (WallImpactEffect); only when there is no wall does it hang in the air behind the target instead.
        if (!mark.hasWall) {
            drawBurst(ps, real, mark, age);
        }
    }

    /** Non-doomed targets (players...) aren't cut; they just get the ink burst. */
    @SubscribeEvent
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        if (innerRender) return;
        Mark mark = MARKS.get(event.getEntity().getId());
        if (mark == null || mark.doom) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        drawBurst(event.getPoseStack(), event.getMultiBufferSource(), mark, mark.age(mc.level.getGameTime(), event.getPartialTick()));
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (suppressNameTag) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void drawHalf(LivingEntityRenderer renderer, LivingEntity entity, Mark mark, int side,
                                 float age, float t, float maxR, float spread, float darkMax, float front, boolean dissolving,
                                 PoseStack ps, MultiBufferSource real, float yaw, float pt, int light) {
        ps.pushPose();
        moveHalf(ps, mark, side, age);

        DissolveVertexConsumer.Params params = DissolveVertexConsumer.Params.plane(
                mark.impactPoint, mark.cutPoint, mark.normal, side, mark.gap, maxR, spread, darkMax, front, dissolving);
        drawPass(renderer, entity, params, ps, real, yaw, pt, light);

        // Black inked face where it was cut, fading out with the final dissolve
        float fade = 1.0F - smoothstep(0.6F, 0.95F, t);
        if (fade > 0.01F) {
            drawCap(ps, real, mark, side, fade, light);
        }
        ps.popPose();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void drawPass(LivingEntityRenderer renderer, LivingEntity entity, DissolveVertexConsumer.Params params,
                                 PoseStack ps, MultiBufferSource real, float yaw, float pt, int light) {
        // The wrapper reads positions back in the mob's own, unmoved frame, so each half is clipped correctly
        // no matter how it has been moved
        Matrix4f toLocal = new Matrix4f(ps.last().pose()).invert();
        MultiBufferSource wrapped = type -> new DissolveVertexConsumer(real.getBuffer(type), toLocal, params);
        renderer.render(entity, yaw, pt, ps, wrapped, light);
    }

    /**
     * Moves one half. The flying half is knocked along the shot and tips toward it; the staying half leans a little.
     * Everything is relative to the cut point and the shot direction from the impact.
     */
    private static void moveHalf(PoseStack ps, Mark mark, int side, float age) {
        float ease = easeOutCubic(Mth.clamp(age / ImpactTiming.SEPARATION_TICKS, 0.0F, 1.0F));
        boolean horizontalCut = Math.abs(mark.normal.y) > 0.9;
        // Keeps drifting very slowly after the knock, like it is hanging in the air
        float drift = Math.min(age * 0.004F, 0.15F);

        Vector3f dh = new Vector3f((float) mark.direction.x, 0.0F, (float) mark.direction.z);
        if (dh.lengthSquared() < 1.0E-4F) dh.set(0.0F, 0.0F, 1.0F);
        dh.normalize();
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f tip = up.cross(dh, new Vector3f()); // axis that tips the top toward the shot
        tip.normalize();

        Vector3f pivot;
        Quaternionf rot;
        if (side > 0) {
            // The piece that is knocked away: thrown along the shot, lifted a little, tipped back
            float push = (horizontalCut ? 0.8F : 0.8F) * ease + drift;
            ps.translate(dh.x * push, horizontalCut ? 0.5F * ease : 0.0F, dh.z * push);
            pivot = new Vector3f((float) mark.cutPoint.x, (float) mark.cutPoint.y, (float) mark.cutPoint.z);
            rot = horizontalCut
                    ? new Quaternionf().fromAxisAngleRad(tip, (float) Math.toRadians(20.0) * ease)
                    : new Quaternionf().fromAxisAngleRad(up, (float) Math.toRadians(20.0) * ease);
        } else {
            // The piece that stays: shoved back slightly and leaning
            ps.translate(dh.x * 0.08F * ease, 0.0F, dh.z * 0.08F * ease);
            if (horizontalCut) {
                pivot = new Vector3f(0.0F, 0.0F, 0.0F); // legs lean about the feet
                rot = new Quaternionf().fromAxisAngleRad(tip, (float) Math.toRadians(9.0) * ease);
            } else {
                pivot = new Vector3f((float) mark.cutPoint.x, (float) mark.cutPoint.y, (float) mark.cutPoint.z);
                rot = new Quaternionf().fromAxisAngleRad(up, (float) Math.toRadians(-8.0) * ease);
            }
        }
        ps.translate(pivot.x, pivot.y, pivot.z);
        ps.mulPose(rot);
        ps.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    /** The solid black face of a cut, drawn in the half's own frame. */
    private static void drawCap(PoseStack ps, MultiBufferSource real, Mark mark, int side, float alpha, int light) {
        BangTextures.ensureCreated();
        Vec3 n = mark.normal;
        double offset = side * mark.gap * 0.5;
        Vec3 c = mark.cutPoint.add(n.scale(offset));

        // Two axes lying in the cut plane
        Vec3 t1 = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(n).normalize();
        Vec3 t2 = n.cross(t1).normalize();
        double crossRadius = Math.abs(n.y) > 0.9 ? mark.width * 0.5 : Math.max(mark.width, mark.height) * 0.5;
        double half = Math.max(0.2, crossRadius / 0.55 * 1.3); // black core just covers the cut face

        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        VertexConsumer vc = real.getBuffer(RenderType.entityTranslucent(BangTextures.CAP));
        float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        double[][] sx = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int pass = 0; pass < 2; pass++) { // both sides
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                Vec3 p = c.add(t1.scale(sx[i][0] * half)).add(t2.scale(sx[i][1] * half));
                vc.vertex(m, (float) p.x, (float) p.y, (float) p.z)
                        .color(1.0F, 1.0F, 1.0F, alpha)
                        .uv(uv[i][0], uv[i][1])
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(nm, (float) n.x, (float) n.y, (float) n.z)
                        .endVertex();
            }
        }
    }

    /** The splatter at the instant of impact: snaps in, holds a beat, fades. Camera-facing. */
    private static void drawBurst(PoseStack ps, MultiBufferSource buffers, Mark mark, float age) {
        float alpha = 1.0F - smoothstep(ImpactTiming.BURST_HOLD, ImpactTiming.BURST_END, age);
        if (alpha <= 0.01F) return;
        float grow = (0.85F + 0.15F * smoothstep(0.0F, 1.5F, age)) * (1.0F + 0.08F * smoothstep(ImpactTiming.BURST_HOLD, ImpactTiming.BURST_END, age));
        float half = (mark.doom ? Math.max(0.8F, mark.height * 0.45F) : 0.6F) * grow;

        BangTextures.ensureCreated();
        Minecraft mc = Minecraft.getInstance();
        ps.pushPose();
        // Behind the target along the shot (never in the gap between the halves)
        double behind = mark.doom ? 1.0 : 0.15;
        ps.translate(mark.cutPoint.x + mark.direction.x * behind, mark.cutPoint.y + mark.direction.y * behind, mark.cutPoint.z + mark.direction.z * behind);
        ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        ps.mulPose(Axis.ZP.rotationDegrees(mark.spin));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(BangTextures.INK));
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        float[][] c = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                float[] v = c[pass == 0 ? k : 3 - k];
                vc.vertex(m, v[0] * half, v[1] * half, 0.0F)
                        .color(1.0F, 1.0F, 1.0F, alpha)
                        .uv(v[2], v[3])
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT)
                        .normal(nm, 0.0F, 0.0F, 1.0F)
                        .endVertex();
            }
        }
        ps.popPose();
    }

    private static float easeOutCubic(float x) {
        float i = 1.0F - x;
        return 1.0F - i * i * i;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
