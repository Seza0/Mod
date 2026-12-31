package com.seza.bambimod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers, per world, where the tent is and whether Bambi has moved in. */
public class HouseData extends SavedData {
	private static final Codec<HouseData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.fieldOf("placed").forGetter(data -> data.placed),
			Codec.BOOL.fieldOf("moved_in").forGetter(data -> data.movedIn),
			BlockPos.CODEC.fieldOf("origin").forGetter(data -> data.origin)
	).apply(instance, HouseData::new));

	public static final SavedDataType<HouseData> TYPE =
			new SavedDataType<>(BambiMod.id("house"), HouseData::new, CODEC, DataFixTypes.LEVEL);

	boolean placed;
	boolean movedIn;
	BlockPos origin;

	public HouseData() {
		this(false, false, BlockPos.ZERO);
	}

	private HouseData(boolean placed, boolean movedIn, BlockPos origin) {
		this.placed = placed;
		this.movedIn = movedIn;
		this.origin = origin;
	}
}
