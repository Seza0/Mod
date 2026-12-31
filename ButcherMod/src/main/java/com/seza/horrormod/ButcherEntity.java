package com.seza.horrormod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The butcher. In stage 1 he wanders, looks at the player and can play every animation. */
public class ButcherEntity extends PathfinderMob implements GeoEntity {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.butcher.idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.butcher.walk");
	private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.butcher.run");
	private static final RawAnimation PUNCH = RawAnimation.begin().thenPlay("animation.butcher.attack_punch");
	private static final RawAnimation WEAPON = RawAnimation.begin().thenPlay("animation.butcher.attack_weapon");

	private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private Player chaseTarget;
	private int chaseTicks;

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
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(RUNNING, false);
	}

	/** Test helper: run at a player for a few seconds (no damage yet). */
	public void chase(Player player, int ticks) {
		this.chaseTarget = player;
		this.chaseTicks = ticks;
		this.entityData.set(RUNNING, true);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (!this.level().isClientSide() && this.chaseTicks > 0) {
			this.chaseTicks--;
			if (this.chaseTicks == 0 || this.chaseTarget == null || !this.chaseTarget.isAlive()) {
				this.chaseTicks = 0;
				this.entityData.set(RUNNING, false);
				this.getNavigation().stop();
			} else if (this.distanceTo(this.chaseTarget) < 2.0F) {
				this.getNavigation().stop();
			} else {
				this.getNavigation().moveTo(this.chaseTarget, 1.5);
			}
		}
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
