package com.seza.bambimod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Where the hunters appear, and the camp they carry Bambi to. */
public final class Raids {
	private Raids() {
	}

	private static BlockPos ground(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	private static HunterEntity spawn(ServerLevel level, EntityType<HunterEntity> type, BlockPos pos) {
		return type.spawn(level, pos, EntitySpawnReason.EVENT);
	}

	/** A small party (or the leader and his archer) walks in from about twenty blocks away. */
	public static void attack(ServerLevel level, ServerPlayer player, boolean boss) {
		double angle = level.getRandom().nextDouble() * Math.PI * 2;
		int x = player.blockPosition().getX() + (int) (Math.cos(angle) * 20);
		int z = player.blockPosition().getZ() + (int) (Math.sin(angle) * 20);
		HunterEntity first = spawn(level, boss ? BambiMod.BOSS : BambiMod.TRAPPER, ground(level, x, z));
		HunterEntity second = spawn(level, BambiMod.ARCHER, ground(level, x + 2, z + 2));
		for (HunterEntity hunter : new HunterEntity[] {first, second}) {
			if (hunter != null) {
				hunter.setTarget(player);
				if (boss) {
					hunter.setPersistenceRequired();
				}
			}
		}
		BambiMod.LOGGER.info("hunters attack near {} (boss: {})", player.blockPosition(), boss);
	}

	/** Builds the hunters' camp some way off and returns the cell where she is kept. */
	public static BlockPos buildCamp(ServerLevel level, BlockPos from) {
		double angle = level.getRandom().nextDouble() * Math.PI * 2;
		int cx = from.getX() + (int) (Math.cos(angle) * 90);
		int cz = from.getZ() + (int) (Math.sin(angle) * 90);
		BlockPos center = ground(level, cx, cz);
		int y = center.getY();
		// A flat patch with a fence of bars around the cell, a fire and a tent.
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				level.getChunk((cx + dx) >> 4, (cz + dz) >> 4);
				level.setBlock(new BlockPos(cx + dx, y - 1, cz + dz), Blocks.COARSE_DIRT.defaultBlockState(), 2);
				level.setBlock(new BlockPos(cx + dx, y - 2, cz + dz), Blocks.DIRT.defaultBlockState(), 2);
				for (int up = 0; up < 5; up++) {
					level.setBlock(new BlockPos(cx + dx, y + up, cz + dz), Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx != 0 || dz != 0) {
					level.setBlock(new BlockPos(cx + dx, y, cz + dz), Blocks.IRON_BARS.defaultBlockState(), 3);
					level.setBlock(new BlockPos(cx + dx, y + 1, cz + dz), Blocks.IRON_BARS.defaultBlockState(), 3);
				}
				level.setBlock(new BlockPos(cx + dx, y + 2, cz + dz), Blocks.SPRUCE_SLAB.defaultBlockState(), 2);
			}
		}
		level.setBlock(new BlockPos(cx, y, cz + 4), Blocks.CAMPFIRE.defaultBlockState(), 3);
		for (int dz = -1; dz <= 1; dz++) {
			level.setBlock(new BlockPos(cx - 5, y, cz + dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
			level.setBlock(new BlockPos(cx - 4, y + 1, cz + dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
			level.setBlock(new BlockPos(cx - 3, y, cz + dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
		}
		for (HunterEntity guard : new HunterEntity[] {
				spawn(level, BambiMod.ARCHER, new BlockPos(cx + 4, y, cz + 3)),
				spawn(level, BambiMod.TRAPPER, new BlockPos(cx - 2, y, cz + 5))}) {
			if (guard != null) {
				guard.makeGuard();
			}
		}
		BambiMod.LOGGER.info("hunter camp built at {}", center);
		return center;
	}
}
