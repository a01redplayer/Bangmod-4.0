package com.bangmod.impact;

import com.bangmod.config.BangConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;

/**
 * Server side: removes the blocks of the crater, carefully.
 * Skips anything protected or unbreakable, never touches containers or other block entities,
 * asks other mods' protection (via the normal block-break event), and drops nothing by default.
 */
public final class TerrainEffects {

    /** Only this many blocks get the break sound and debris; the rest vanish quietly (keeps packets and noise down). */
    private static final int MAX_BREAK_EFFECTS = 10;

    private TerrainEffects() {}

    public static void carve(ServerLevel level, ServerPlayer player, BangImpact impact) {
        if (!impact.hasWall() || !BangConfig.TERRAIN_DESTRUCTION.get()) return;
        if (!player.mayBuild()) return; // adventure / spectator style modes
        if (BangConfig.RESPECT_MOB_GRIEFING.get() && !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;

        int cap = BangConfig.MAX_BLOCKS.get();
        double maxHardness = BangConfig.MAX_HARDNESS.get();
        double dropChance = BangConfig.BLOCK_DROP_CHANCE.get();

        int removed = 0;
        int effects = 0;
        for (BlockPos pos : CraterShape.of(impact).blocks()) {
            if (removed >= cap) break;
            BlockState state = level.getBlockState(pos);
            if (!canRemove(level, player, pos, state, maxHardness)) continue;

            if (effects < MAX_BREAK_EFFECTS) {
                level.levelEvent(2001, pos, Block.getId(state)); // vanilla break particles and sound
                effects++;
            }
            if (dropChance > 0.0 && level.random.nextDouble() < dropChance) {
                Block.dropResources(state, level, pos, null, player, ItemStack.EMPTY);
            }
            // Update clients only: no neighbour updates, so sand doesn't rain down and water doesn't flood in
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            removed++;
        }
    }

    private static boolean canRemove(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, double maxHardness) {
        if (state.isAir()) return false;
        if (!state.getFluidState().isEmpty()) return false;   // water, lava, waterlogged blocks
        if (state.hasBlockEntity()) return false;              // chests, furnaces, signs, spawners...
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0.0F || hardness > maxHardness) return false; // bedrock, barriers, obsidian-class blocks
        if (!level.mayInteract(player, pos)) return false;     // spawn protection, world border
        // Let protection/claim mods veto it, exactly like a player breaking the block
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
    }
}
