package com.quietneighbor;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Haunting {
    private static final Map<UUID, Integer> WAIT = new HashMap<>();
    private static final Map<UUID, Integer> STEPS = new HashMap<>();
    private static final String[] WHISPERS = {
            "I like what you did with the place.", "You sleep very quietly.", "Don't turn around.",
            "I was here before you.", "You forgot to say goodnight."
    };

    static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.isSpectator()) continue;
            footsteps(p);
            if (server.getTicks() % 20 != 0) continue;
            poppies(p);
            int left = WAIT.getOrDefault(p.getUuid(), 60) - 1;
            if (left <= 0) {
                event(p);
                left = 40 + p.getRandom().nextInt(61);
            }
            WAIT.put(p.getUuid(), left);
        }
    }

    private static int trust(ServerPlayerEntity p) {
        if (p.getCommandTags().contains("qn_3")) return 3;
        if (p.getCommandTags().contains("qn_2")) return 2;
        return p.getCommandTags().contains("qn_1") ? 1 : 0;
    }

    private static void event(ServerPlayerEntity p) {
        Random random = p.getRandom();
        if (trust(p) == 3) {
            switch (random.nextInt(3)) {
                case 0 -> {
                    p.getInventory().offerOrDrop(new ItemStack(Items.BREAD, 3));
                    say(p, "Eat something.", Formatting.GOLD);
                }
                case 1 -> {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 600));
                    say(p, "I'm watching your back.", Formatting.GOLD);
                }
                default -> appear(p);
            }
            return;
        }
        switch (random.nextInt(10)) {
            case 0, 1 -> STEPS.put(p.getUuid(), 0);
            case 2 -> {
                sound(p, SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, behind(p, 6), 0.6f, 0.7f);
                p.sendMessage(Text.literal("Someone knocked.").formatted(Formatting.GRAY, Formatting.ITALIC), true);
            }
            case 3 -> {
                say(p, WHISPERS[random.nextInt(WHISPERS.length)], Formatting.DARK_GRAY);
                sound(p, SoundEvents.ENTITY_VEX_AMBIENT, p.getPos(), 0.5f, 0.5f);
            }
            case 4 -> {
                sound(p, SoundEvents.BLOCK_WOODEN_DOOR_OPEN, behind(p, 5), 1f, 0.6f);
                sound(p, SoundEvents.AMBIENT_CAVE.value(), p.getPos(), 1f, 0.8f);
            }
            case 5 -> {
                if (p.getServerWorld().isNight()) jumpscare(p);
            }
            default -> appear(p);
        }
    }

    private static void footsteps(ServerPlayerEntity p) {
        Integer t = STEPS.get(p.getUuid());
        if (t == null) return;
        if (t % 8 == 0) sound(p, SoundEvents.BLOCK_WOOD_STEP, behind(p, 5 - t / 8 * 1.5), 1f, 0.6f);
        if (t >= 16) STEPS.remove(p.getUuid());
        else STEPS.put(p.getUuid(), t + 1);
    }

    static void jumpscare(ServerPlayerEntity p) {
        p.getServerWorld().spawnParticles(p, ParticleTypes.ELDER_GUARDIAN, true, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0);
        sound(p, SoundEvents.ENTITY_WARDEN_ROAR, p.getPos(), 1f, 1.4f);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("FOUND YOU").formatted(Formatting.DARK_RED, Formatting.BOLD)));
    }

    static void appear(ServerPlayerEntity p) {
        ServerWorld world = p.getServerWorld();
        List<NeighborEntity> old = new ArrayList<>();
        world.collectEntitiesByType(QuietNeighbor.NEIGHBOR, e -> e.squaredDistanceTo(p) < 64 * 64, old);
        old.forEach(NeighborEntity::discard);

        for (int turn : new int[]{180, 140, -140, 90, -90}) {
            for (int distance : new int[]{14, 9}) {
                double angle = Math.toRadians(p.getYaw() + turn);
                BlockPos base = BlockPos.ofFloored(p.getX() - Math.sin(angle) * distance, p.getY(), p.getZ() + Math.cos(angle) * distance);
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    BlockPos pos = base.up(dy);
                    if (!open(world, pos) || !open(world, pos.up()) || world.getBlockState(pos.down()).isReplaceable()) continue;
                    NeighborEntity n = QuietNeighbor.NEIGHBOR.create(world);
                    if (n == null) return;
                    n.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                    world.spawnEntity(n);
                    return;
                }
            }
        }
    }

    private static boolean open(ServerWorld world, BlockPos pos) {
        return world.getBlockState(pos).isReplaceable() && world.getFluidState(pos).isEmpty();
    }

    // A poppy left lying for 30 seconds, away from the player, is taken.
    private static void poppies(ServerPlayerEntity p) {
        if (trust(p) == 3) return;
        List<ItemEntity> flowers = p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(32),
                e -> e.getStack().isOf(Items.POPPY) && e.getItemAge() >= 600 && e.squaredDistanceTo(p) > 25);
        if (flowers.isEmpty()) return;
        flowers.get(0).discard();
        int next = trust(p) + 1;
        p.addCommandTag("qn_" + next);
        if (next == 1) say(p, "...for me?", Formatting.GRAY);
        else if (next == 2) say(p, "Nobody has ever left me anything twice.", Formatting.GRAY);
        else say(p, "Then I'll keep watch for you.", Formatting.GOLD);
    }

    private static void say(ServerPlayerEntity p, String line, Formatting color) {
        p.sendMessage(Text.literal("<???> " + line).formatted(color, Formatting.ITALIC), false);
    }

    private static Vec3d behind(ServerPlayerEntity p, double distance) {
        double angle = Math.toRadians(p.getYaw());
        return p.getPos().add(Math.sin(angle) * distance, 0, -Math.cos(angle) * distance);
    }

    private static void sound(ServerPlayerEntity p, SoundEvent event, Vec3d at, float volume, float pitch) {
        p.networkHandler.sendPacket(new PlaySoundS2CPacket(Registries.SOUND_EVENT.getEntry(event), SoundCategory.HOSTILE,
                at.x, at.y, at.z, volume, pitch, p.getRandom().nextLong()));
    }
}
