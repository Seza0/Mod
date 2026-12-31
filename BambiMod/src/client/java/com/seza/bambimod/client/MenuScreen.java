package com.seza.bambimod.client;

import com.seza.bambimod.BambiEntity;
import com.seza.bambimod.CommandPayload;
import com.seza.bambimod.OpenMenuPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The G menu: her level on top, then two tabs, commands and talking. */
public class MenuScreen extends Screen {
	private static final int WIDTH = 220;
	private static final int[] NEEDS_LEVEL = {1, 0, 2, 0, 1, 0, 0};

	private final OpenMenuPayload info;
	private boolean talk;

	public MenuScreen(OpenMenuPayload info) {
		super(Component.translatable("screen.bambimod.menu"));
		this.info = info;
	}

	private int left() {
		return (this.width - WIDTH) / 2;
	}

	private int top() {
		return Math.max(8, (this.height - 236) / 2);
	}

	@Override
	protected void init() {
		int half = WIDTH / 2 - 2;
		Button commands = this.addRenderableWidget(Button.builder(Component.translatable("menu.bambimod.commands"), b -> this.tab(false))
				.bounds(this.left(), this.top() + 44, half, 20).build());
		Button talking = this.addRenderableWidget(Button.builder(Component.translatable("menu.bambimod.talk"), b -> this.tab(true))
				.bounds(this.left() + WIDTH - half, this.top() + 44, half, 20).build());
		commands.active = this.talk;
		talking.active = !this.talk;

		int count = this.talk ? 5 : 7;
		for (int i = 0; i < count; i++) {
			int id = this.talk ? 10 + i : i;
			Component label = Component.translatable((this.talk ? "topic.bambimod." : "command.bambimod.") + i);
			boolean locked = !this.talk && this.info.level() < NEEDS_LEVEL[i];
			if (locked) {
				label = Component.translatable("menu.bambimod.locked", label, NEEDS_LEVEL[i]);
			}
			Button button = this.addRenderableWidget(Button.builder(label, b -> this.choose(id))
					.bounds(this.left(), this.top() + 70 + i * 23, WIDTH, 20).build());
			button.active = !locked;
		}
	}

	private void tab(boolean toTalk) {
		this.talk = toTalk;
		this.rebuildWidgets();
	}

	private void choose(int command) {
		this.minecraft.gui.setScreen(null);
		ClientPlayNetworking.send(new CommandPayload(this.info.entityId(), command));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int left = this.left();
		int top = this.top();
		graphics.fill(left - 8, top - 6, left + WIDTH + 8, top + 234, 0xD0201820);
		graphics.fill(left - 8, top - 6, left + WIDTH + 8, top - 5, 0xFFE8A0B8);
		int level = this.info.level();
		graphics.centeredText(this.font, Component.translatable("menu.bambimod.status", this.title,
				Component.translatable("level.bambimod." + level)), this.width / 2, top + 4, 0xFFF0A8C0);
		// Progress towards the next level.
		int from = BambiEntity.LEVELS[level];
		int to = level < 4 ? BambiEntity.LEVELS[level + 1] : 700;
		int filled = Math.max(0, Math.min(WIDTH, (this.info.points() - from) * WIDTH / (to - from)));
		graphics.fill(left, top + 20, left + WIDTH, top + 26, 0xFF4A3A44);
		graphics.fill(left, top + 20, left + filled, top + 26, 0xFFF080A8);
		graphics.centeredText(this.font, Component.literal(this.info.points() + " / " + to), this.width / 2, top + 30, 0xFFD0C0C8);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
