package com.seza.horrormod;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent BREATHE = register("butcher.breathe");
	public static final SoundEvent STEP = register("butcher.step");
	public static final SoundEvent PUNCH = register("butcher.punch");
	public static final SoundEvent SWING = register("butcher.swing");
	public static final SoundEvent ROAR = register("butcher.roar");

	private ModSounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = HorrorMod.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	/** Loads the class so the sounds register at startup. */
	public static void init() {
	}
}
