package com.quietneighbor;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class NeighborEntity extends PathAwareEntity {
    private int watched;

    public NeighborEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setAiDisabled(true);
        setInvulnerable(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) return;

        PlayerEntity near = world.getClosestPlayer(this, 64);
        if (near == null || age > 600) {
            discard();
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(near.getZ() - getZ(), near.getX() - getX())) - 90f;
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);

        for (PlayerEntity p : world.getPlayers()) {
            if (p.isSpectator()) continue;
            Vec3d toMe = getEyePos().subtract(p.getEyePos()).normalize();
            if (p.getRotationVec(1f).dotProduct(toMe) > 0.96 && p.canSee(this)) watched++;
        }
        if (watched >= 25 || near.distanceTo(this) < 4) {
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 0.3, 0.6, 0.3, 0.01);
            world.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.6f, 0.5f);
            discard();
        }
    }
}
