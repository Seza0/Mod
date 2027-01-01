package com.seza.bambimod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The people who took Bambi's parents: an archer, a trapper and their masked leader. */
public class HunterEntity extends Monster implements GeoEntity {
	private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(HunterEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> SWINGS = SynchedEntityData.defineId(HunterEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	/** Guards stay at the camp; raiders leave when the sun comes up. */
	private boolean guard;
	private int cooldown = 40;
	private int swingTicks;
	private int seenSwings;
	private BlockPos web;
	private int webTicks;

	public HunterEntity(EntityType<? extends HunterEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder attributes(double health, double damage, double speed) {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, health)
				.add(Attributes.ATTACK_DAMAGE, damage)
				.add(Attributes.MOVEMENT_SPEED, speed)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.0);
	}

	public boolean isArcher() {
		return this.getType() == BambiMod.ARCHER;
	}

	public boolean isTrapper() {
		return this.getType() == BambiMod.TRAPPER;
	}

	public boolean isBoss() {
		return this.getType() == BambiMod.BOSS;
	}

	public void makeGuard() {
		this.guard = true;
		this.setPersistenceRequired();
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(AIMING, false);
		builder.define(SWINGS, 0);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
			return;
		}
		if (this.web != null && --this.webTicks <= 0) {
			this.removeWeb(level);
		}
		if (!this.guard && this.tickCount > 600 && level.isBrightOutside()) {
			this.removeWeb(level);
			this.discard();
			return;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
		}
		// A raider who can reach Bambi before her friend stops them takes her away.
		if (!this.isArcher() && !this.guard && this.tickCount % 10 == 0) {
			this.huntBambi(level);
		}
		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			this.entityData.set(AIMING, false);
			return;
		}
		double distance = this.distanceTo(target);
		this.getLookControl().setLookAt(target);
		if (this.isArcher()) {
			this.shoot(level, target, distance);
		} else {
			this.melee(level, target, distance);
			if (this.isTrapper() && this.web == null && this.cooldown == 0 && distance > 3.0 && distance < 10.0) {
				this.throwTrap(level, target);
			}
		}
	}

	private void melee(ServerLevel level, LivingEntity target, double distance) {
		if (distance > 1.8) {
			if (this.tickCount % 10 == 0) {
				this.getNavigation().moveTo(target, 1.0);
			}
		} else if (this.swingTicks == 0) {
			this.swingTicks = 20;
			this.entityData.set(SWINGS, this.entityData.get(SWINGS) + 1);
		}
		if (this.swingTicks > 0) {
			this.swingTicks--;
			if (this.swingTicks == 13 && distance < 2.4) {
				this.doHurtTarget(level, target);
			}
		}
	}

	private void shoot(ServerLevel level, LivingEntity target, double distance) {
		boolean sees = this.hasLineOfSight(target);
		if (distance > 14.0 || !sees) {
			this.entityData.set(AIMING, false);
			if (this.tickCount % 10 == 0) {
				this.getNavigation().moveTo(target, 1.0);
			}
			return;
		}
		this.getNavigation().stop();
		this.entityData.set(AIMING, true);
		float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - this.getZ(), target.getX() - this.getX())) - 90.0F;
		this.setYRot(yaw);
		this.setYBodyRot(yaw);
		if (this.cooldown == 0) {
			this.cooldown = 50;
			Arrow arrow = new Arrow(level, this, new ItemStack(Items.ARROW), null);
			double dx = target.getX() - this.getX();
			double dz = target.getZ() - this.getZ();
			double dy = target.getY(0.33) - arrow.getY();
			arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.5F, 8.0F);
			level.addFreshEntity(arrow);
			this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 0.9F);
		}
	}

	/** A rope snare at the target's feet; it can be broken and fades by itself. */
	private void throwTrap(ServerLevel level, LivingEntity target) {
		BlockPos pos = target.blockPosition();
		this.cooldown = 160;
		if (level.getBlockState(pos).isAir()) {
			level.setBlock(pos, Blocks.COBWEB.defaultBlockState(), 3);
			this.web = pos;
			this.webTicks = 100;
			this.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 0.6F);
		}
	}

	private void removeWeb(ServerLevel level) {
		if (this.web != null && level.getBlockState(this.web).is(Blocks.COBWEB)) {
			level.setBlock(this.web, Blocks.AIR.defaultBlockState(), 3);
		}
		this.web = null;
	}

	private void huntBambi(ServerLevel level) {
		var found = level.getEntitiesOfClass(BambiEntity.class, this.getBoundingBox().inflate(16.0), BambiEntity::canBeTaken);
		if (found.isEmpty()) {
			return;
		}
		BambiEntity bambi = found.get(0);
		LivingEntity target = this.getTarget();
		if (target != null && this.distanceTo(target) < 5.0F) {
			return;
		}
		if (this.distanceTo(bambi) < 1.6F) {
			bambi.takenBy(this);
		} else {
			this.getNavigation().moveTo(bambi, 1.05);
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			this.removeWeb(level);
			if (this.isBoss()) {
				level.getEntitiesOfClass(BambiEntity.class, this.getBoundingBox().inflate(64.0)).forEach(BambiEntity::bossDefeated);
				this.spawnAtLocation(level, new ItemStack(Items.EMERALD, 8));
			}
		}
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return !this.guard && !this.isBoss();
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.PILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PILLAGER_DEATH;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Guard", this.guard);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.guard = input.getBooleanOr("Guard", false);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<HunterEntity>("main", 4, test -> {
			HunterEntity hunter = test.animatable();
			String prefix = "animation." + EntityType.getKey(hunter.getType()).getPath() + ".";
			if (hunter.entityData.get(AIMING)) {
				return test.setAndContinue(RawAnimation.begin().thenLoop(prefix + "aim"));
			}
			return test.setAndContinue(RawAnimation.begin().thenLoop(prefix + (test.isMoving() ? "walk" : "idle")));
		}));
		controllers.add(new AnimationController<HunterEntity>("swing", 0, test -> {
			HunterEntity hunter = test.animatable();
			int swings = hunter.entityData.get(SWINGS);
			if (swings != hunter.seenSwings) {
				hunter.seenSwings = swings;
				test.controller().reset();
			}
			if (swings == 0) {
				return com.geckolib.animation.object.PlayState.STOP;
			}
			String prefix = "animation." + EntityType.getKey(hunter.getType()).getPath() + ".";
			return test.setAndContinue(RawAnimation.begin().thenPlay(prefix + "attack"));
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
