package com.seza.horrormod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers, per world, where the cabin was built so it is never built twice. */
public class CabinData extends SavedData {
	private static final Codec<CabinData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.fieldOf("placed").forGetter(data -> data.placed),
			BlockPos.CODEC.fieldOf("origin").forGetter(data -> data.origin)
	).apply(instance, CabinData::new));

	public static final SavedDataType<CabinData> TYPE =
			new SavedDataType<>(HorrorMod.id("cabin"), CabinData::new, CODEC, DataFixTypes.LEVEL);

	private boolean placed;
	private BlockPos origin;

	public CabinData() {
		this(false, BlockPos.ZERO);
	}

	private CabinData(boolean placed, BlockPos origin) {
		this.placed = placed;
		this.origin = origin;
	}

	public boolean placed() {
		return placed;
	}

	public BlockPos origin() {
		return origin;
	}

	public void markPlaced(BlockPos pos) {
		this.placed = true;
		this.origin = pos;
		this.setDirty();
	}
}
