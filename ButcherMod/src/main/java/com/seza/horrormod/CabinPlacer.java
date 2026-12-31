package com.seza.horrormod;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
		flatten(level, origin);
	}

	/** Level ground this wide on every side of the structure. */
	private static final int FLAT_MARGIN = 4;
	/** Past the flat ring, the land may rise or fall one block per block for this far. */
	private static final int SLOPE_WIDTH = 10;

	/** Makes a flat ring around the cabin and steps the land beyond it, so there is no sharp wall or drop. */
	public static void flatten(ServerLevel level, BlockPos origin) {
		int ground = origin.getY() + GROUND_LAYER;
		int reach = FLAT_MARGIN + SLOPE_WIDTH;
		int uneven = 0;
		for (int dx = -reach; dx < SIZE_X + reach; dx++) {
			for (int dz = -reach; dz < SIZE_Z + reach; dz++) {
				// How many blocks this column is outside the structure (0 = inside, leave it alone).
				int outX = Math.max(0, Math.max(-dx, dx - (SIZE_X - 1)));
				int outZ = Math.max(0, Math.max(-dz, dz - (SIZE_Z - 1)));
				int out = Math.max(outX, outZ);
				if (out == 0) {
					continue;
				}
				int x = origin.getX() + dx;
				int z = origin.getZ() + dz;
				level.getChunk(x >> 4, z >> 4);
				int allowed = Math.max(0, out - FLAT_MARGIN);
				int land = terrainY(level, x, z);
				int target = Math.max(ground - allowed, Math.min(ground + allowed, land));
				// Clear hills, trees and plants above the new ground.
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = top; y > target; y--) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.getBlockState(pos).isAir()) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
					}
				}
				// Fill holes and water up to the new ground.
				for (int y = Math.min(land, target) + 1; y < target; y++) {
					level.setBlock(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), 2);
				}
				level.setBlock(new BlockPos(x, target, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				if (out <= FLAT_MARGIN && terrainY(level, x, z) != ground) {
					uneven++;
				}
			}
		}
		HorrorMod.LOGGER.info("cabin ground check: {} uneven columns in the flat ring", uneven);
	}

	/** Height of the highest real ground block, ignoring trees, huge mushrooms, plants and water. */
	private static int terrainY(ServerLevel level, int x, int z) {
		int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		while (y > level.getMinY()) {
			BlockState state = level.getBlockState(new BlockPos(x, y, z));
			boolean skip = state.isAir() || state.canBeReplaced() || !state.isSolid()
					|| state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
					|| state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM);
			if (!skip) {
				break;
			}
			y--;
		}
		return y;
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
