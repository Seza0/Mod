package com.seza.horrormod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The butcher. In stage 1 he wanders, looks at the player and can play every animation. */
public class ButcherEntity extends PathfinderMob implements GeoEntity {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.butcher.idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.butcher.walk");
	private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.butcher.run");
	private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.butcher.swim");
	private static final RawAnimation PUNCH = RawAnimation.begin().thenPlay("animation.butcher.attack_punch");
	private static final RawAnimation WEAPON = RawAnimation.begin().thenPlay("animation.butcher.attack_weapon");

	private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	/** Beyond this distance he moves up behind the player, before his chunk can stop ticking. */
	private static final double CATCH_UP_DISTANCE = 32.0;

	private Player followTarget;

	public ButcherEntity(EntityType<? extends ButcherEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createButcherAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 100.0)
				.add(Attributes.MOVEMENT_SPEED, 0.23)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(RUNNING, false);
	}

	/** Go after a player until told to stop. Running also makes him roar. */
	public void follow(Player player, boolean running) {
		this.followTarget = player;
		this.entityData.set(RUNNING, running);
		if (running) {
			this.playSound(ModSounds.ROAR, 1.5F, 1.0F);
		}
	}

	public void stopFollowing() {
		this.followTarget = null;
		this.entityData.set(RUNNING, false);
		this.getNavigation().stop();
	}

	public void punch() {
		this.triggerAnim("attack", "punch");
		this.playSound(ModSounds.PUNCH, 1.0F, 1.0F);
	}

	public void swingWeapon() {
		this.triggerAnim("attack", "weapon");
		this.playSound(ModSounds.SWING, 1.0F, 1.0F);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (!this.level().isClientSide() && this.isInWater()) {
			this.swim();
		}
		if (this.level() instanceof ServerLevel level && this.followTarget != null) {
			if (!this.followTarget.isAlive() || this.followTarget.level() != level) {
				this.stopFollowing();
				return;
			}
			double distance = this.distanceTo(this.followTarget);
			if (distance > CATCH_UP_DISTANCE) {
				this.catchUp(level, this.followTarget);
			} else if (this.isDeepInWater()) {
				this.getNavigation().stop();
			} else if (distance < 2.0) {
				this.getNavigation().stop();
			} else if (this.tickCount % 5 == 0) {
				this.getNavigation().moveTo(this.followTarget, this.entityData.get(RUNNING) ? 1.5 : 1.0);
			}
		}
	}

	/** True where the water is at least two blocks deep around him, so he has to swim. */
	private boolean isDeepInWater() {
		if (!this.isInWater()) {
			return false;
		}
		BlockPos pos = this.blockPosition();
		return !this.level().getFluidState(pos.above()).isEmpty() || !this.level().getFluidState(pos.below()).isEmpty();
	}

	/** His own swimming: much faster than a normal mob, and he can dive after the player. */
	private void swim() {
		boolean headUnder = !this.level().getFluidState(this.blockPosition().above()).isEmpty();
		Player target = this.followTarget;
		if (target == null || this.distanceTo(target) < 2.0F) {
			// Tread water with the upper body above the surface.
			Vec3 motion = this.getDeltaMovement();
			this.setDeltaMovement(motion.x * 0.8, headUnder ? 0.08 : motion.y, motion.z * 0.8);
			return;
		}
		double speed = this.entityData.get(RUNNING) ? 0.28 : 0.18;
		Vec3 direction = new Vec3(target.getX() - this.getX(), target.getY() - 1.0 - this.getY(), target.getZ() - this.getZ()).normalize();
		Vec3 motion = this.getDeltaMovement().lerp(direction.scale(speed), 0.4);
		// Hop up when pressing against a bank or a wall.
		double lift = this.horizontalCollision ? 0.3 : motion.y;
		this.setDeltaMovement(motion.x, lift, motion.z);
		float yaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
		this.setYRot(yaw);
		this.setYBodyRot(yaw);
	}

	/** Reappears behind the player, out of view, on solid ground with room to stand. */
	private void catchUp(ServerLevel level, Player player) {
		for (int attempt = 0; attempt < 24; attempt++) {
			double angle = Math.toRadians(player.getYRot() + 180.0F + (this.random.nextFloat() - 0.5F) * 120.0F);
			double range = 18.0 + this.random.nextDouble() * 8.0;
			int x = Mth.floor(player.getX() - Math.sin(angle) * range);
			int z = Mth.floor(player.getZ() + Math.cos(angle) * range);
			for (int dy = 8; dy >= -8; dy--) {
				BlockPos pos = new BlockPos(x, player.getBlockY() + dy, z);
				if (!level.getBlockState(pos.below()).isSolid() || !level.getFluidState(pos).isEmpty()) {
					continue;
				}
				if (level.noCollision(this, this.getDimensions(this.getPose()).makeBoundingBox(x + 0.5, pos.getY(), z + 0.5))) {
					this.getNavigation().stop();
					this.teleportTo(x + 0.5, pos.getY(), z + 0.5);
					return;
				}
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.BREATHE;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 60;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(ModSounds.STEP, this.entityData.get(RUNNING) ? 0.8F : 0.4F, 1.0F);
	}

	/** He cannot be killed. Only /kill and the void still work. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<ButcherEntity>("move", 5, test -> {
			if (test.animatable().isDeepInWater()) {
				return test.setAndContinue(SWIM);
			}
			if (!test.isMoving()) {
				return test.setAndContinue(IDLE);
			}
			return test.setAndContinue(test.animatable().entityData.get(RUNNING) ? RUN : WALK);
		}));
		controllers.add(new AnimationController<ButcherEntity>("attack", 2, test -> PlayState.STOP)
				.triggerableAnim("punch", PUNCH)
				.triggerableAnim("weapon", WEAPON));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
