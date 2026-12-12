package com.bangmod.impact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * One Bang activation, worked out once on the server. Every system (target separation, wall crater,
 * ink, particles, audio) reads the same values from here, so they all agree on where and which way it hit.
 *
 * @param seed        random seed shared by the server and every client, so shapes (crater, cracks) match exactly
 * @param shooterId   entity id of the player who fired
 * @param gameTime    server tick of the release (time zero for all effects, see ImpactTiming)
 * @param origin      the shooter's eye position
 * @param direction   unit vector of the shot
 * @param kind        what was hit
 * @param targetId    entity id of the target, or -1
 * @param point       where the force landed (on the target, or on the wall)
 * @param split       how the target is drawn
 * @param cutPoint    centre of the cut, relative to the target's position
 * @param cutNormal   unit normal of the cut plane; the half on the positive side is the one that flies away
 * @param cutGap      width of the gap between the halves
 * @param bandRx      (BAND fallback) horizontal radius of the erased band
 * @param bandRy      (BAND fallback) vertical radius of the erased band
 * @param doomTicks   how long the target takes to be consumed (0 = not applicable)
 * @param hasWall     whether a wall was reached (directly, or behind the target)
 * @param wallPos     block at the centre of the crater
 * @param wallFace    face of that block the force came through (the crater's orientation)
 * @param craterRx    crater radius across the wall
 * @param craterRy    crater radius up the wall (taller than wide)
 * @param craterDepth how deep the crater is at its centre
 * @param carve       whether the server actually removes blocks (false when terrain destruction is off)
 */
public record BangImpact(
        long seed, int shooterId, long gameTime,
        Vec3 origin, Vec3 direction,
        ImpactKind kind, int targetId, Vec3 point,
        SplitMode split, Vec3 cutPoint, Vec3 cutNormal, float cutGap, float bandRx, float bandRy,
        int doomTicks,
        boolean hasWall, BlockPos wallPos, Direction wallFace,
        float craterRx, float craterRy, float craterDepth, boolean carve) {

    public boolean hasTarget() {
        return targetId >= 0 && (kind == ImpactKind.MOB || kind == ImpactKind.ENTITY);
    }

    // ---- network ----

    public void write(FriendlyByteBuf buf) {
        buf.writeLong(seed);
        buf.writeVarInt(shooterId);
        buf.writeLong(gameTime);
        writeVec(buf, origin);
        writeVec(buf, direction);
        buf.writeEnum(kind);
        buf.writeVarInt(targetId + 1);
        writeVec(buf, point);
        buf.writeEnum(split);
        writeVec(buf, cutPoint);
        writeVec(buf, cutNormal);
        buf.writeFloat(cutGap);
        buf.writeFloat(bandRx);
        buf.writeFloat(bandRy);
        buf.writeVarInt(doomTicks);
        buf.writeBoolean(hasWall);
        if (hasWall) {
            buf.writeBlockPos(wallPos);
            buf.writeEnum(wallFace);
            buf.writeFloat(craterRx);
            buf.writeFloat(craterRy);
            buf.writeFloat(craterDepth);
            buf.writeBoolean(carve);
        }
    }

    public static BangImpact read(FriendlyByteBuf buf) {
        long seed = buf.readLong();
        int shooterId = buf.readVarInt();
        long gameTime = buf.readLong();
        Vec3 origin = readVec(buf);
        Vec3 direction = readVec(buf);
        ImpactKind kind = buf.readEnum(ImpactKind.class);
        int targetId = buf.readVarInt() - 1;
        Vec3 point = readVec(buf);
        SplitMode split = buf.readEnum(SplitMode.class);
        Vec3 cutPoint = readVec(buf);
        Vec3 cutNormal = readVec(buf);
        float cutGap = buf.readFloat();
        float bandRx = buf.readFloat();
        float bandRy = buf.readFloat();
        int doomTicks = buf.readVarInt();
        boolean hasWall = buf.readBoolean();
        BlockPos wallPos = BlockPos.ZERO;
        Direction wallFace = Direction.NORTH;
        float rx = 0, ry = 0, depth = 0;
        boolean carve = false;
        if (hasWall) {
            wallPos = buf.readBlockPos();
            wallFace = buf.readEnum(Direction.class);
            rx = buf.readFloat();
            ry = buf.readFloat();
            depth = buf.readFloat();
            carve = buf.readBoolean();
        }
        return new BangImpact(seed, shooterId, gameTime, origin, direction, kind, targetId, point,
                split, cutPoint, cutNormal, cutGap, bandRx, bandRy, doomTicks,
                hasWall, wallPos, wallFace, rx, ry, depth, carve);
    }

    private static void writeVec(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 readVec(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }
}
