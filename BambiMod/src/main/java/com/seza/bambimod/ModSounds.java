package com.seza.bambimod;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent AMBIENT = register("bambi.ambient");
	public static final SoundEvent HAPPY = register("bambi.happy");
	public static final SoundEvent SAD = register("bambi.sad");

	private ModSounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = BambiMod.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	/** Loads the class so the sounds register at startup. */
	public static void init() {
	}
}
