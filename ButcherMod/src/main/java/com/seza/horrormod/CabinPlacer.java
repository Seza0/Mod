package com.seza.horrormod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Finds a dark forest and builds the single cabin there. */
public final class CabinPlacer {
	/** How far the house floor layer sits above the lowest layer of the saved structure. */
	private static final int GROUND_LAYER = 18;
	private static final int SIZE_X = 32;
	private static final int SIZE_Z = 26;

	private CabinPlacer() {
	}

	public static void placeOnce(MinecraftServer server) {
		ServerLevel level = server.overworld();
		CabinData data = level.getDataStorage().computeIfAbsent(CabinData.TYPE);
		if (data.placed()) {
			return;
		}

		StructureTemplate template = server.getStructureTemplateManager().get(HorrorMod.id("cabin")).orElse(null);
		if (template == null) {
			HorrorMod.LOGGER.error("The cabin structure file is missing");
			return;
		}

		BlockPos spawn = level.getRespawnData().pos();
		var found = level.findClosestBiome3d(biome -> biome.is(Biomes.DARK_FOREST), spawn, 6400, 32, 64);
		if (found == null) {
			HorrorMod.LOGGER.warn("No dark forest within 6400 blocks of spawn, no cabin in this world");
			return;
		}

		BlockPos origin = flattestSpot(level, found.getFirst());

		// Make sure the chunks exist before writing into them.
		for (int cx = origin.getX() >> 4; cx <= (origin.getX() + SIZE_X) >> 4; cx++) {
			for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + SIZE_Z) >> 4; cz++) {
				level.getChunk(cx, cz);
			}
		}

		template.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), 2);
		data.markPlaced(origin);
		HorrorMod.LOGGER.info("The butcher's cabin was built at {}", origin);
		// Lets the log show whether the house sits level with the land around it.
		int houseGround = origin.getY() + GROUND_LAYER;
		for (int[] offset : new int[][] {{-3, 13}, {SIZE_X + 2, 13}, {16, -3}, {16, SIZE_Z + 2}}) {
			int x = origin.getX() + offset[0];
			int z = origin.getZ() + offset[1];
			level.getChunk(x >> 4, z >> 4);
			int land = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
			HorrorMod.LOGGER.info("cabin ground check: house ground y={}, land beside it y={}", houseGround, land);
		}
	}

	/** Tries spots around the found biome position and keeps the flattest dry one that is still dark forest. */
	private static BlockPos flattestSpot(ServerLevel level, BlockPos center) {
		BlockPos best = null;
		int bestScore = Integer.MAX_VALUE;
		for (int dx = -192; dx <= 192; dx += 16) {
			for (int dz = -192; dz <= 192; dz += 16) {
				int x = center.getX() + dx - SIZE_X / 2;
				int z = center.getZ() + dz - SIZE_Z / 2;
				int min = Integer.MAX_VALUE;
				int max = Integer.MIN_VALUE;
				int sum = 0;
				int samples = 0;
				int outside = 0;
				for (int sx = -4; sx <= SIZE_X + 4; sx += 8) {
					for (int sz = -4; sz <= SIZE_Z + 4; sz += 8) {
						int height = surface(level, x + sx, z + sz);
						min = Math.min(min, height);
						max = Math.max(max, height);
						sum += height;
						samples++;
						if (!level.getBiome(new BlockPos(x + sx, height, z + sz)).is(Biomes.DARK_FOREST)) {
							outside++;
						}
					}
				}
				int ground = Math.round((float) sum / samples);
				int score = (max - min) * 4 + outside * 3 + (min < level.getSeaLevel() ? 500 : 0);
				if (score < bestScore) {
					bestScore = score;
					best = new BlockPos(x, ground - 1 - GROUND_LAYER, z);
				}
			}
		}
		return best;
	}

	/** Height of the first free block above the terrain, without generating the chunk. */
	private static int surface(ServerLevel level, int x, int z) {
		return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level,
				level.getChunkSource().randomState());
	}
}
