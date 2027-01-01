package com.seza.bambimod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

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

	/** Where the cage is inside the saved base. */
	private static final BlockPos CELL = new BlockPos(15, 1, 17);
	private static final int SIZE = 31;

	/**
	 * Builds the hunters' base (or repairs the one already built) and posts the guards.
	 * Returns the cell where she is kept.
	 */
	public static BlockPos buildCamp(ServerLevel level, BlockPos from, BlockPos known, boolean boss) {
		BlockPos origin = known != null ? known.subtract(CELL) : findSpot(level, from);
		StructureTemplate template = level.getServer().getStructureTemplateManager().get(BambiMod.id("hunter_camp")).orElse(null);
		if (template == null) {
			BambiMod.LOGGER.error("The hunter camp structure file is missing");
			return from;
		}
		for (int cx = (origin.getX() - 3) >> 4; cx <= (origin.getX() + SIZE + 3) >> 4; cx++) {
			for (int cz = (origin.getZ() - 3) >> 4; cz <= (origin.getZ() + SIZE + 3) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		level.getEntitiesOfClass(HunterEntity.class, new AABB(origin).inflate(48.0)).forEach(HunterEntity::discard);
		prepareGround(level, origin);
		template.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), 2);

		post(level, BambiMod.TRAPPER, origin.offset(12, 1, 20));
		post(level, BambiMod.ARCHER, origin.offset(19, 1, 20));
		post(level, BambiMod.ARCHER, origin.offset(4, 6, 26));
		post(level, BambiMod.ARCHER, origin.offset(26, 6, 26));
		if (boss) {
			post(level, BambiMod.BOSS, origin.offset(15, 1, 8));
		}
		BambiMod.LOGGER.info("hunter camp built at {}", origin);
		return origin.offset(CELL);
	}

	private static void post(ServerLevel level, EntityType<HunterEntity> type, BlockPos pos) {
		HunterEntity guard = spawn(level, type, pos);
		if (guard != null) {
			guard.makeGuard();
		}
	}

	/** About ninety blocks away, on the flattest dry land of a handful of tries. */
	private static BlockPos findSpot(ServerLevel level, BlockPos from) {
		double start = level.getRandom().nextDouble() * Math.PI * 2;
		BlockPos best = from.offset(90, 0, 0);
		int bestScore = Integer.MAX_VALUE;
		for (int i = 0; i < 12; i++) {
			double angle = start + i * Math.PI / 6;
			int x = from.getX() + (int) (Math.cos(angle) * 96) - SIZE / 2;
			int z = from.getZ() + (int) (Math.sin(angle) * 96) - SIZE / 2;
			int min = Integer.MAX_VALUE;
			int max = Integer.MIN_VALUE;
			int sum = 0;
			for (int sx = 0; sx <= 30; sx += 10) {
				for (int sz = 0; sz <= 30; sz += 10) {
					int height = level.getChunkSource().getGenerator().getBaseHeight(x + sx, z + sz,
							Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
					min = Math.min(min, height);
					max = Math.max(max, height);
					sum += height;
				}
			}
			int score = max - min + (min < level.getSeaLevel() ? 1000 : 0);
			if (score < bestScore) {
				bestScore = score;
				// The saved base has its own ground as the lowest layer.
				best = new BlockPos(x, Math.max(level.getSeaLevel(), sum / 16) - 1, z);
			}
		}
		return best;
	}

	private static void prepareGround(ServerLevel level, BlockPos origin) {
		for (int dx = -2; dx < SIZE + 2; dx++) {
			for (int dz = -2; dz < SIZE + 2; dz++) {
				int x = origin.getX() + dx;
				int z = origin.getZ() + dz;
				level.getChunk(x >> 4, z >> 4);
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = Math.max(top, origin.getY() + 16); y > origin.getY(); y--) {
					level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
				for (int y = origin.getY() - 6; y <= origin.getY(); y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.getBlockState(pos).isSolid()) {
						level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
					}
				}
			}
		}
	}
}
