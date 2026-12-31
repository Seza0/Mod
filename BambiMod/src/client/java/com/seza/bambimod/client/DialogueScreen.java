package com.seza.bambimod.client;

import com.seza.bambimod.Dialogue;
import com.seza.bambimod.OpenDialoguePayload;
import com.seza.bambimod.ReplyPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** A story box at the bottom of the screen: her line types itself out, then the replies appear. */
public class DialogueScreen extends Screen {
	private static final int CHARS_PER_TICK = 2;

	private final int entityId;
	private final String node;
	private final String line;
	private int ticks;
	private boolean showingReplies;
	private boolean answered;

	public DialogueScreen(OpenDialoguePayload payload) {
		super(Component.translatable("screen.bambimod.dialogue"));
		this.entityId = payload.entityId();
		this.node = payload.node();
		this.line = Component.translatable("dialogue.bambimod." + this.node, payload.name(), payload.favorite()).getString();
	}

	private int boxWidth() {
		return Math.min(320, this.width - 20);
	}

	private int boxTop() {
		return this.height - 62 - Dialogue.NODES.get(this.node).length * 22;
	}

	@Override
	protected void init() {
		this.showingReplies = false;
		if (this.ticks * CHARS_PER_TICK >= this.line.length()) {
			this.showReplies();
		}
	}

	private void showReplies() {
		this.showingReplies = true;
		int count = Dialogue.NODES.get(this.node).length;
		for (int i = 0; i < count; i++) {
			int choice = i;
			this.addRenderableWidget(Button.builder(Component.translatable("dialogue.bambimod." + this.node + "." + i),
							button -> this.answer(choice))
					.bounds((this.width - this.boxWidth()) / 2, this.boxTop() + 50 + i * 22, this.boxWidth(), 20)
					.build());
		}
	}

	private void answer(int choice) {
		this.answered = true;
		ClientPlayNetworking.send(new ReplyPayload(this.entityId, this.node, choice));
		if (Dialogue.NODES.get(this.node)[choice].isEmpty()) {
			this.minecraft.gui.setScreen(null);
		}
	}

	@Override
	public void tick() {
		this.ticks++;
		if (!this.showingReplies && this.ticks * CHARS_PER_TICK >= this.line.length()) {
			this.showReplies();
		}
		// Turn the player's eyes gently towards her.
		Entity bambi = this.minecraft.level == null ? null : this.minecraft.level.getEntity(this.entityId);
		if (bambi != null && this.minecraft.player != null) {
			var player = this.minecraft.player;
			double dx = bambi.getX() - player.getX();
			double dy = bambi.getEyeY() - player.getEyeY();
			double dz = bambi.getZ() - player.getZ();
			float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))) + 8.0F;
			player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.3F);
			player.setXRot(player.getXRot() + (pitch - player.getXRot()) * 0.3F);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int left = (this.width - this.boxWidth()) / 2;
		int top = this.boxTop();
		graphics.fill(left - 4, top - 4, left + this.boxWidth() + 4, top + 44, 0xC0201820);
		graphics.fill(left - 4, top - 4, left + this.boxWidth() + 4, top - 3, 0xFFE8A0B8);
		graphics.text(this.font, "Bambi", left + 4, top + 2, 0xFFF0A8C0, true);
		String shown = this.line.substring(0, Math.min(this.line.length(), this.ticks * CHARS_PER_TICK));
		int y = top + 15;
		for (var part : this.font.split(Component.literal(shown), this.boxWidth() - 8)) {
			graphics.text(this.font, part, left + 4, y, 0xFFF4ECF0, true);
			y += 11;
		}
		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	/** No blur or darkening: she should stay clearly visible. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void onClose() {
		if (!this.answered) {
			ClientPlayNetworking.send(new ReplyPayload(this.entityId, this.node, -1));
		}
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
