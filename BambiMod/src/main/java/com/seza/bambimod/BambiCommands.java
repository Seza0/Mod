package com.seza.bambimod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Testing commands: /bambi house | where | reset | level <0-4> | need */
public final class BambiCommands {
	private BambiCommands() {
	}

	private static int raid(ServerPlayer player, boolean boss) {
		var found = player.level().getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(64.0));
		found.forEach(bambi -> bambi.testRaid(player, boss));
		return found.size();
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("bambi")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("house").executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					// The tent's doorway ends up a few blocks in front of a player looking north.
					BlockPos origin = player.blockPosition().offset(-5, 0, -12);
					return HousePlacer.build(context.getSource().getLevel(), origin) ? 1 : 0;
				}))
				.then(Commands.literal("where").executes(context -> {
					HouseData data = context.getSource().getServer().overworld().getDataStorage().computeIfAbsent(HouseData.TYPE);
					String text = data.placed ? "Bambi's house: " + data.origin.toShortString() : "No house yet";
					context.getSource().sendSuccess(() -> Component.literal(text), false);
					return data.placed ? 1 : 0;
				}))
				.then(Commands.literal("level").then(Commands.argument("level", IntegerArgumentType.integer(0, 4)).executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					var found = context.getSource().getLevel()
							.getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(64.0));
					found.forEach(bambi -> bambi.testLevel(IntegerArgumentType.getInteger(context, "level")));
					return found.size();
				})))
				.then(Commands.literal("need").executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					var found = context.getSource().getLevel()
							.getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(64.0));
					found.forEach(BambiEntity::testNeed);
					return found.size();
				}))
				.then(Commands.literal("base").executes(context -> {
					BlockPos cell = Raids.buildCamp(context.getSource().getLevel(),
							BlockPos.containing(context.getSource().getPosition()), null, true);
					context.getSource().sendSuccess(() -> Component.literal("Hunter base: " + cell.toShortString()), false);
					return 1;
				}))
				.then(Commands.literal("raid").executes(context -> raid(context.getSource().getPlayerOrException(), false)))
				.then(Commands.literal("boss").executes(context -> raid(context.getSource().getPlayerOrException(), true)))
				.then(Commands.literal("reset").executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					var found = context.getSource().getLevel()
							.getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(64.0));
					found.forEach(BambiEntity::reset);
					return found.size();
				})));
	}
}
