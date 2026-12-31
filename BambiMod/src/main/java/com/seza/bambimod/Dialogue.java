package com.seza.bambimod;

import java.util.Map;

/** The shape of the talk. Each entry lists where every reply leads ("" ends it). The words are in the lang file. */
public final class Dialogue {
	public static final Map<String, String[]> NODES = Map.ofEntries(
			Map.entry("start", new String[]{"kind", "who", "house"}),
			Map.entry("kind", new String[]{"who", "who"}),
			Map.entry("house", new String[]{"who", "who"}),
			Map.entry("who", new String[]{"mama", "nice"}),
			Map.entry("mama", new String[]{"friend", "friend"}),
			Map.entry("nice", new String[]{"friend", "bye"}),
			Map.entry("friend", new String[]{"promise", "maybe"}),
			Map.entry("promise", new String[]{""}),
			Map.entry("maybe", new String[]{""}),
			Map.entry("bye", new String[]{""}),
			Map.entry("again", new String[]{"fine", "hi"}),
			Map.entry("fine", new String[]{""}),
			Map.entry("hi", new String[]{""}));

	private Dialogue() {
	}
}
