package com.seza.bambimod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Builds the one tent of this world in an open meadow, ground and all. */
public final class HousePlacer {
	private static final int SIZE = 13;
	private static final int MARGIN = 6;
	/** The wheat plot, relative to the structure: four plants around one water block. */
	private static final int[][] WHEAT = {{2, 8}, {1, 9}, {3, 9}, {2, 10}};
	private static final int[] WATER = {2, 9};
	/** Where Bambi sits (x is the edge between two blocks). */
	private static final BlockPos SEAT = new BlockPos(5, 0, 6);

	private HousePlacer() {
	}

	public static void placeOnce(MinecraftServer server) {
		ServerLevel level = server.overworld();
		HouseData data = level.getDataStorage().computeIfAbsent(HouseData.TYPE);
		if (data.placed) {
			return;
		}
		BlockPos origin = findSpot(level, level.getRespawnData().pos());
		if (origin == null) {
			BambiMod.LOGGER.warn("No meadow or plains near spawn; use /bambi house");
			return;
		}
		build(level, origin);
	}

	/** Builds the tent with its lowest saved layer at origin; the ground goes one block below. */
	public static boolean build(ServerLevel level, BlockPos origin) {
		StructureTemplate template = level.getServer().getStructureTemplateManager().get(BambiMod.id("bambi_house")).orElse(null);
		if (template == null) {
			BambiMod.LOGGER.error("The house structure file is missing");
			return false;
		}
		for (int cx = (origin.getX() - MARGIN) >> 4; cx <= (origin.getX() + SIZE + MARGIN) >> 4; cx++) {
			for (int cz = (origin.getZ() - MARGIN) >> 4; cz <= (origin.getZ() + SIZE + MARGIN) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}
		level.getEntitiesOfClass(BambiEntity.class, new net.minecraft.world.phys.AABB(origin).inflate(64.0))
				.forEach(BambiEntity::discard);
		prepareGround(level, origin);
		template.placeInWorld(level, origin, origin, new StructurePlaceSettings().setKnownShape(true), level.getRandom(), 2);

		HouseData data = level.getServer().overworld().getDataStorage().computeIfAbsent(HouseData.TYPE);
		data.placed = true;
		data.movedIn = false;
		data.origin = origin.immutable();
		data.setDirty();
		BambiMod.LOGGER.info("Bambi's house was built at {}", origin);
		return true;
	}

	private static void prepareGround(ServerLevel level, BlockPos origin) {
		for (int dx = -MARGIN; dx < SIZE + MARGIN; dx++) {
			for (int dz = -MARGIN; dz < SIZE + MARGIN; dz++) {
				boolean inside = dx >= 0 && dx < SIZE && dz >= 0 && dz < SIZE;
				int out = Math.max(Math.max(-dx, dx - (SIZE - 1)), Math.max(-dz, dz - (SIZE - 1)));
				int x = origin.getX() + dx;
				int z = origin.getZ() + dz;
				int ground = origin.getY() - 1;
				int land = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
				// Flat next to the tent, then one block of slope per block further out.
				int allowed = inside ? 0 : Math.max(0, out - 2);
				int target = Math.max(ground - allowed, Math.min(ground + allowed, land));
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				if (!inside && out > 2 && target == land) {
					continue;
				}
				for (int y = Math.max(top, target + 4); y > target; y--) {
					level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
				for (int y = target - 4; y < target; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.getBlockState(pos).isSolid()) {
						level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
					}
				}
				level.setBlock(new BlockPos(x, target, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			}
		}
		BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
		for (int[] spot : WHEAT) {
			level.setBlock(origin.offset(spot[0], -1, spot[1]), farmland, 2);
		}
		level.setBlock(origin.offset(WATER[0], -1, WATER[1]), Blocks.WATER.defaultBlockState(), 2);
	}

	/** Moves Bambi in once the tent's chunk is really running. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		ServerLevel level = server.overworld();
		HouseData data = level.getDataStorage().computeIfAbsent(HouseData.TYPE);
		if (!data.placed || data.movedIn) {
			return;
		}
		BlockPos seat = data.origin.offset(SEAT);
		if (!level.isPositionEntityTicking(seat)) {
			return;
		}
		BambiEntity bambi = BambiMod.BAMBI.create(level, EntitySpawnReason.STRUCTURE);
		if (bambi != null) {
			bambi.setPos(seat.getX(), seat.getY(), seat.getZ() + 0.5);
			bambi.setHome(seat);
			level.addFreshEntity(bambi);
			data.movedIn = true;
			data.setDirty();
			BambiMod.LOGGER.info("Bambi moved in at {}", seat);
		}
	}

	private static BlockPos findSpot(ServerLevel level, BlockPos spawn) {
		var found = level.findClosestBiome3d(biome -> biome.is(Biomes.MEADOW) || biome.is(Biomes.SUNFLOWER_PLAINS)
				|| biome.is(Biomes.PLAINS), spawn, 6400, 32, 64);
		if (found == null) {
			return null;
		}
		BlockPos center = found.getFirst();
		BlockPos best = null;
		int bestScore = Integer.MAX_VALUE;
		// Not right on top of spawn, so that it has to be found; flat and dry.
		for (int dx = -160; dx <= 160; dx += 16) {
			for (int dz = -160; dz <= 160; dz += 16) {
				int x = center.getX() + dx;
				int z = center.getZ() + dz;
				int min = Integer.MAX_VALUE;
				int max = Integer.MIN_VALUE;
				for (int sx = 0; sx <= SIZE; sx += 6) {
					for (int sz = 0; sz <= SIZE; sz += 6) {
						int height = level.getChunkSource().getGenerator().getBaseHeight(x + sx, z + sz,
								Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
						min = Math.min(min, height);
						max = Math.max(max, height);
					}
				}
				int near = (int) Math.sqrt(spawn.distSqr(new BlockPos(x, spawn.getY(), z)));
				int score = (max - min) * 100 + (min <= level.getSeaLevel() ? 10000 : 0) + Math.abs(near - 96);
				if (score < bestScore) {
					bestScore = score;
					best = new BlockPos(x, max, z);
				}
			}
		}
		return best;
	}
}
