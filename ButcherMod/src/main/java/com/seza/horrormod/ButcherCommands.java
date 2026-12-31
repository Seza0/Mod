package com.seza.horrormod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.List;
import java.util.function.BiConsumer;

/** Testing commands: /butcher cabin | flatten | spawn | follow | chase | stop | punch | weapon */
public final class ButcherCommands {
	private ButcherCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("butcher")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("cabin").executes(ButcherCommands::cabin))
				.then(Commands.literal("spawn").executes(ButcherCommands::spawn))
				.then(Commands.literal("flatten").executes(ButcherCommands::flatten))
				.then(Commands.literal("follow").executes(context -> forNearby(context, (butcher, player) -> butcher.follow(player, false))))
				.then(Commands.literal("chase").executes(context -> forNearby(context, (butcher, player) -> butcher.follow(player, true))))
				.then(Commands.literal("stop").executes(context -> forNearby(context, (butcher, player) -> butcher.stopFollowing())))
				.then(Commands.literal("punch").executes(context -> forNearby(context, (butcher, player) -> butcher.punch())))
				.then(Commands.literal("weapon").executes(context -> forNearby(context, (butcher, player) -> butcher.swingWeapon()))));
	}

	private static int flatten(CommandContext<CommandSourceStack> context) {
		ServerLevel level = context.getSource().getServer().overworld();
		CabinData data = level.getDataStorage().computeIfAbsent(CabinData.TYPE);
		if (!data.placed()) {
			context.getSource().sendFailure(Component.literal("There is no cabin in this world."));
			return 0;
		}
		CabinPlacer.flatten(level, data.origin());
		context.getSource().sendSuccess(() -> Component.literal("Flattened the ground around the cabin."), true);
		return 1;
	}

	private static int cabin(CommandContext<CommandSourceStack> context) {
		CabinData data = context.getSource().getServer().overworld().getDataStorage().computeIfAbsent(CabinData.TYPE);
		if (!data.placed()) {
			context.getSource().sendFailure(Component.literal("There is no cabin in this world."));
			return 0;
		}
		// The front door, relative to the structure origin.
		BlockPos door = data.origin().offset(0, 20, 17);
		context.getSource().sendSuccess(() -> Component.literal("Cabin door: " + door.getX() + " " + door.getY() + " " + door.getZ()), false);
		return 1;
	}

	private static int spawn(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockPos pos = player.blockPosition().relative(player.getDirection(), 4);
		return HorrorMod.BUTCHER.spawn(context.getSource().getLevel(), pos, EntitySpawnReason.COMMAND) == null ? 0 : 1;
	}

	private static int forNearby(CommandContext<CommandSourceStack> context, BiConsumer<ButcherEntity, ServerPlayer> action) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		List<ButcherEntity> butchers = context.getSource().getLevel()
				.getEntitiesOfClass(ButcherEntity.class, player.getBoundingBox().inflate(48.0));
		butchers.forEach(butcher -> action.accept(butcher, player));
		if (butchers.isEmpty()) {
			context.getSource().sendFailure(Component.literal("No butcher nearby. Use /butcher spawn first."));
		}
		return butchers.size();
	}
}
