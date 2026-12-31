package com.seza.bambimod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Bambi sits in front of her tent; when she sees someone she jumps up, walks over and talks. */
public class BambiEntity extends PathfinderMob implements GeoEntity {
	public static final int SITTING = 0;
	public static final int STANDING_UP = 1;
	public static final int APPROACHING = 2;
	public static final int TALKING = 3;
	public static final int GOING_HOME = 4;

	private static final int STAND_TICKS = 24;
	private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.bambi.sit");
	private static final RawAnimation STAND_UP = RawAnimation.begin().thenPlayAndHold("animation.bambi.stand_up");
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.bambi.idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.bambi.walk");
	private static final RawAnimation TALK = RawAnimation.begin().thenLoop("animation.bambi.talk");

	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	private BlockPos home;
	private boolean met;
	private UUID friend;
	private String node = "";
	private int time;

	public BambiEntity(EntityType<? extends BambiEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createBambiAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, SITTING);
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	private void setState(int state) {
		this.entityData.set(STATE, state);
		this.time = 0;
		this.getNavigation().stop();
		BambiMod.LOGGER.debug("bambi state {}", state);
	}

	public void setHome(BlockPos pos) {
		this.home = pos.immutable();
	}

	/** Back to the very first meeting. */
	public void reset() {
		this.met = false;
		this.friend = null;
		this.setState(this.home == null ? SITTING : GOING_HOME);
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level() instanceof ServerLevel level) {
			this.think(level);
		}
	}

	private void think(ServerLevel level) {
		this.time++;
		if (this.home == null) {
			this.home = this.blockPosition();
		}
		Player other = this.friend == null ? null : level.getPlayerByUUID(this.friend);
		switch (this.state()) {
			case SITTING -> {
				this.face(0.0F);
				if (!this.met && this.time % 5 == 0) {
					Player seen = level.getNearestPlayer(this, 10.0);
					if (seen != null && !seen.isSpectator() && this.hasLineOfSight(seen)) {
						this.notice(seen);
					}
				}
			}
			case STANDING_UP -> {
				if (other != null) {
					this.face(other);
				}
				if (this.time >= STAND_TICKS) {
					this.setState(APPROACHING);
				}
			}
			case APPROACHING -> {
				if (other == null || !other.isAlive() || this.distanceTo(other) > 24.0F || this.time > 300) {
					this.setState(GOING_HOME);
				} else if (this.distanceTo(other) < 2.3F && this.hasLineOfSight(other)) {
					this.setState(TALKING);
					this.open((ServerPlayer) other, this.met ? "again" : "start");
					this.met = true;
				} else if (this.time % 10 == 1) {
					this.getNavigation().moveTo(other, 1.0);
				}
			}
			case TALKING -> {
				if (other == null || !other.isAlive() || this.distanceTo(other) > 8.0F) {
					this.setState(GOING_HOME);
				} else {
					this.face(other);
				}
			}
			case GOING_HOME -> {
				Vec3 spot = this.homeSpot();
				if (this.position().distanceTo(spot) < 0.7) {
					this.sitDown(spot);
				} else if (this.time > 400) {
					this.teleportTo(spot.x, spot.y, spot.z);
					this.sitDown(spot);
				} else if (this.time % 20 == 1) {
					this.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.9);
				}
			}
			default -> this.setState(GOING_HOME);
		}
	}

	/** Her sitting place is on the line between two blocks, right in the doorway. */
	private Vec3 homeSpot() {
		return new Vec3(this.home.getX(), this.home.getY(), this.home.getZ() + 0.5);
	}

	private void sitDown(Vec3 spot) {
		this.setState(SITTING);
		this.setPos(spot.x, this.getY(), spot.z);
		this.friend = null;
	}

	private void notice(Player player) {
		this.friend = player.getUUID();
		this.setState(STANDING_UP);
	}

	private void face(Player player) {
		this.getLookControl().setLookAt(player);
		this.face((float) (Math.toDegrees(Math.atan2(player.getZ() - this.getZ(), player.getX() - this.getX()))) - 90.0F);
	}

	private void face(float yaw) {
		this.setYRot(yaw);
		this.setYBodyRot(yaw);
		this.setYHeadRot(yaw);
	}

	private void open(ServerPlayer player, String next) {
		this.node = next;
		ServerPlayNetworking.send(player, new OpenDialoguePayload(this.getId(), next));
	}

	/** A reply from the dialogue screen; a negative choice means the screen was closed. */
	public void reply(ServerPlayer player, String from, int choice) {
		if (this.state() != TALKING || !player.getUUID().equals(this.friend) || !from.equals(this.node)) {
			return;
		}
		String[] next = Dialogue.NODES.get(from);
		if (choice < 0 || choice >= next.length || next[choice].isEmpty()) {
			this.node = "";
			this.setState(GOING_HOME);
		} else {
			this.open(player, next[choice]);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer) {
			if (this.state() == SITTING) {
				this.notice(player);
			} else if (this.state() == GOING_HOME) {
				this.friend = player.getUUID();
				this.setState(APPROACHING);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Met", this.met);
		if (this.home != null) {
			output.store("Home", BlockPos.CODEC, this.home);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.met = input.getBooleanOr("Met", false);
		this.home = input.read("Home", BlockPos.CODEC).orElse(null);
		this.entityData.set(STATE, GOING_HOME);
	}

	/** Nothing can hurt her. Only /kill and the void still work. */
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
		controllers.add(new AnimationController<BambiEntity>("main", 3, test -> {
			int state = test.animatable().state();
			if (state == SITTING) {
				return test.setAndContinue(SIT);
			}
			if (state == STANDING_UP) {
				return test.setAndContinue(STAND_UP);
			}
			if (test.isMoving()) {
				return test.setAndContinue(WALK);
			}
			return test.setAndContinue(state == TALKING ? TALK : IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
