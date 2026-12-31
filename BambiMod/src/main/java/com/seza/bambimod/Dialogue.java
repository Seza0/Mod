package com.seza.bambimod;

import java.util.Map;

/** The shape of every talk. Each entry lists where each reply leads ("" ends it). The words are in the lang file. */
public final class Dialogue {
	public static final Map<String, String[]> NODES = Map.ofEntries(
			Map.entry("start", new String[]{"kind", "who", "house"}),
			Map.entry("kind", new String[]{"who", "who"}),
			Map.entry("house", new String[]{"who", "who"}),
			Map.entry("who", new String[]{"mama", "nice"}),
			Map.entry("mama", new String[]{"safe", "safe"}),
			Map.entry("safe", new String[]{"friend", "friend"}),
			Map.entry("nice", new String[]{"friend", "bye"}),
			Map.entry("friend", new String[]{"promise", "maybe"}),
			Map.entry("promise", new String[]{""}),
			Map.entry("maybe", new String[]{""}),
			Map.entry("bye", new String[]{""}),
			Map.entry("how_shy", new String[]{""}),
			Map.entry("how_good", new String[]{""}),
			Map.entry("how_mommy", new String[]{""}),
			Map.entry("how_hungry", new String[]{""}),
			Map.entry("how_thirsty", new String[]{""}),
			Map.entry("how_hug", new String[]{""}),
			Map.entry("food", new String[]{""}),
			Map.entry("family_locked", new String[]{""}),
			Map.entry("family", new String[]{"proud", "proud"}),
			Map.entry("proud", new String[]{""}),
			Map.entry("home_tent", new String[]{""}),
			Map.entry("home_ours", new String[]{""}),
			Map.entry("love_low", new String[]{""}),
			Map.entry("love_high", new String[]{""}),
			Map.entry("love_mommy", new String[]{""}),
			Map.entry("mommy", new String[]{"adopted", "adopted"}),
			Map.entry("adopted", new String[]{""}));

	private Dialogue() {
	}
}
