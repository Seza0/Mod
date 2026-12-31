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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.function.BiConsumer;

/** Testing commands: /butcher cabin | flatten | spawn | follow | chase | stop | sit | crawl | open | mine | punch | weapon | bambi spawn/sit/rescue */
public final class ButcherCommands {
	private ButcherCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("butcher")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("bambi")
						.then(Commands.literal("spawn").executes(ButcherCommands::spawnBambi))
						.then(Commands.literal("sit").executes(ButcherCommands::sitBambi))
						.then(Commands.literal("rescue").executes(ButcherCommands::rescue)))
				.then(Commands.literal("cabin").executes(ButcherCommands::cabin))
				.then(Commands.literal("spawn").executes(ButcherCommands::spawn))
				.then(Commands.literal("flatten").executes(ButcherCommands::flatten))
				.then(Commands.literal("follow").executes(context -> forNearby(context, (butcher, player) -> butcher.follow(player, false))))
				.then(Commands.literal("chase").executes(context -> forNearby(context, (butcher, player) -> butcher.follow(player, true))))
				.then(Commands.literal("stop").executes(context -> forNearby(context, (butcher, player) -> butcher.stopFollowing())))
				.then(Commands.literal("sit").executes(context -> forNearby(context, (butcher, player) -> butcher.setSitting(!butcher.isSitting()))))
				.then(Commands.literal("crawl").executes(context -> forNearby(context, (butcher, player) -> butcher.setCrawling(!butcher.isCrawling()))))
				.then(Commands.literal("open").executes(context -> forNearby(context, (butcher, player) -> butcher.openNearby(context.getSource().getLevel(), false))))
				.then(Commands.literal("mine").executes(context -> forNearby(context, (butcher, player) -> {
					// Mine the block the player is looking at.
					if (player.pick(24.0, 0.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
						butcher.mine(hit.getBlockPos());
					}
				})))
				.then(Commands.literal("punch").executes(context -> forNearby(context, (butcher, player) -> butcher.punch())))
				.then(Commands.literal("weapon").executes(context -> forNearby(context, (butcher, player) -> butcher.swingWeapon()))));
	}

	private static int spawnBambi(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockPos pos = player.blockPosition().relative(player.getDirection(), 2);
		return HorrorMod.BAMBI.spawn(context.getSource().getLevel(), pos, EntitySpawnReason.COMMAND) == null ? 0 : 1;
	}

	private static int sitBambi(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		List<BambiEntity> found = context.getSource().getLevel()
				.getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(32.0));
		found.forEach(bambi -> bambi.setSitting(!bambi.isSitting()));
		return found.size();
	}

	/** Test of the cage rescue: you are put in the cage and Bambi comes down. */
	private static int rescue(CommandContext<CommandSourceStack> context) {
		ServerLevel level = context.getSource().getServer().overworld();
		CabinData data = level.getDataStorage().computeIfAbsent(CabinData.TYPE);
		if (!data.placed()) {
			context.getSource().sendFailure(Component.literal("There is no cabin in this world."));
			return 0;
		}
		ServerPlayer player = context.getSource().getPlayer();
		if (player != null && player.level() != level) {
			context.getSource().sendFailure(Component.literal("Go to the overworld first."));
			return 0;
		}
		return BambiEntity.startRescue(level, data.origin(), player) ? 1 : 0;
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
