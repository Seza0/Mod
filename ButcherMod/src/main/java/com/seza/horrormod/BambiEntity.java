package com.seza.horrormod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Bambi, the little hybrid girl who lives with the butcher and lets the player out of his cage. */
public class BambiEntity extends PathfinderMob implements GeoEntity {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.bambi.idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.bambi.walk");
	private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.bambi.sit");
	private static final RawAnimation MINE = RawAnimation.begin().thenLoop("animation.bambi.mine");
	private static final RawAnimation OPEN = RawAnimation.begin().thenPlay("animation.bambi.open");
	private static final RawAnimation WAVE = RawAnimation.begin().thenPlay("animation.bambi.wave");
	private static final RawAnimation HOLD = RawAnimation.begin().thenLoop("animation.bambi.hold");
	private static final RawAnimation EMPTY = RawAnimation.begin().thenLoop("animation.bambi.empty");

	private static final EntityDataAccessor<Boolean> HOLDING = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> MINING = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.BOOLEAN);

	/** Places in the basement, relative to the cabin's origin. */
	private static final BlockPos START = new BlockPos(17, 11, 8);
	private static final BlockPos STAIRS_FOOT = new BlockPos(23, 6, 8);
	private static final BlockPos AT_CAGE = new BlockPos(28, 6, 11);
	private static final BlockPos AT_CHEST = new BlockPos(26, 6, 6);
	private static final BlockPos CHEST = new BlockPos(26, 7, 4);
	private static final BlockPos[] BARS = {new BlockPos(29, 7, 11), new BlockPos(29, 6, 11)};
	private static final int MINE_TICKS = 45;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	// The rescue scene. It is not saved: after a reload she just stays where she is.
	private BlockPos cabin;
	private UUID prisoner;
	private int step = -1;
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
	protected void registerGoals() {
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HOLDING, false);
		builder.define(MINING, false);
		builder.define(SITTING, false);
	}

	/** Puts the cage back together, locks the player in it (if there is one) and sends Bambi down. */
	public static boolean startRescue(ServerLevel level, BlockPos cabin, ServerPlayer player) {
		for (BlockPos bar : BARS) {
			level.setBlock(cabin.offset(bar), Blocks.IRON_BARS.defaultBlockState(), 3);
		}
		if (player != null) {
			BlockPos cell = cabin.offset(30, 6, 11);
			player.teleportTo(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
		}
		level.getEntitiesOfClass(BambiEntity.class, new net.minecraft.world.phys.AABB(cabin).expandTowards(32, 28, 26))
				.forEach(BambiEntity::discard);
		BambiEntity bambi = HorrorMod.BAMBI.spawn(level, cabin.offset(START), EntitySpawnReason.EVENT);
		if (bambi == null) {
			return false;
		}
		bambi.cabin = cabin.immutable();
		bambi.prisoner = player == null ? null : player.getUUID();
		bambi.next(0);
		// The butcher leaves: his front door closes above.
		level.playSound(null, cabin.offset(1, 20, 17), SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 3.0F, 0.6F);
		return true;
	}

	private void next(int newStep) {
		this.step = newStep;
		this.time = 0;
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level() instanceof ServerLevel level && this.step >= 0) {
			this.tickRescue(level);
		}
	}

	private void tickRescue(ServerLevel level) {
		this.time++;
		switch (this.step) {
			case 0 -> {
				if (this.time >= 60) {
					this.next(1);
				}
			}
			case 1 -> this.walkTo(STAIRS_FOOT, 2);
			case 2 -> this.walkTo(AT_CAGE, 3);
			case 3 -> {
				this.lookAtCell(level);
				if (this.time == 10) {
					this.triggerAnim("act", "wave");
					this.say(level, "..Hi i'm Bambi... don't worry, I'll help you!");
				}
				if (this.time >= 70) {
					this.next(4);
				}
			}
			case 4 -> this.walkTo(AT_CHEST, 5);
			case 5 -> {
				BlockPos chest = this.cabin.offset(CHEST);
				this.getLookControl().setLookAt(Vec3.atCenterOf(chest));
				if (this.time == 5) {
					this.triggerAnim("act", "open");
					level.blockEvent(chest, level.getBlockState(chest).getBlock(), 1, 1);
					level.playSound(null, chest, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 1.1F);
				}
				if (this.time == 20) {
					this.entityData.set(HOLDING, true);
					level.playSound(null, chest, SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 1.0F, 1.2F);
				}
				if (this.time >= 30) {
					level.blockEvent(chest, level.getBlockState(chest).getBlock(), 1, 0);
					level.playSound(null, chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 1.0F, 1.1F);
					this.next(6);
				}
			}
			case 6 -> this.walkTo(AT_CAGE, 7);
			case 7, 8 -> this.breakBar(level, this.cabin.offset(BARS[this.step - 7]));
			case 9 -> {
				this.lookAtCell(level);
				if (this.time == 10) {
					this.entityData.set(HOLDING, false);
					this.triggerAnim("act", "wave");
					HorrorMod.LOGGER.info("bambi: rescue finished, cage open");
					this.next(-1);
				}
			}
			default -> this.next(-1);
		}
	}

	/** Walks to a spot in the basement; if she cannot find the way in time, she is moved there. */
	private void walkTo(BlockPos relative, int then) {
		BlockPos goal = this.cabin.offset(relative);
		Vec3 spot = Vec3.atBottomCenterOf(goal);
		double dx = spot.x - this.getX();
		double dz = spot.z - this.getZ();
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 1.2 && Math.abs(spot.y - this.getY()) < 1.2) {
			this.getNavigation().stop();
			this.next(then);
		} else if (this.time > 240) {
			HorrorMod.LOGGER.warn("bambi: could not walk to {}, moved there from {}", goal, this.position());
			this.getNavigation().stop();
			this.teleportTo(spot.x, spot.y, spot.z);
			this.next(then);
		} else if (flat < 2.0 && this.getNavigation().isDone()) {
			// The path ends a little short: take the last step directly.
			this.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, 0.8);
		} else if (this.time % 10 == 1) {
			this.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.8);
		}
	}

	private void breakBar(ServerLevel level, BlockPos bar) {
		this.getLookControl().setLookAt(Vec3.atCenterOf(bar));
		this.setYRot(-90.0F);
		this.setYBodyRot(-90.0F);
		this.entityData.set(MINING, true);
		if (this.time % 14 == 7) {
			level.playSound(null, bar, SoundEvents.IRON_HIT, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
		level.destroyBlockProgress(this.getId(), bar, Math.min(9, this.time * 10 / MINE_TICKS));
		if (this.time >= MINE_TICKS) {
			level.destroyBlockProgress(this.getId(), bar, -1);
			level.destroyBlock(bar, false);
			this.entityData.set(MINING, false);
			this.next(this.step + 1);
		}
	}

	private Player prisoner(ServerLevel level) {
		return this.prisoner == null ? null : level.getPlayerByUUID(this.prisoner);
	}

	private void lookAtCell(ServerLevel level) {
		Player player = this.prisoner(level);
		if (player != null) {
			this.getLookControl().setLookAt(player);
		}
	}

	private void say(ServerLevel level, String line) {
		if (this.prisoner(level) instanceof ServerPlayer player) {
			player.sendSystemMessage(Component.literal("Bambi: " + line));
		}
	}

	public void setSitting(boolean sitting) {
		this.entityData.set(SITTING, sitting);
	}

	public boolean isSitting() {
		return this.entityData.get(SITTING);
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
		controllers.add(new AnimationController<BambiEntity>("move", 4, test -> {
			if (test.animatable().entityData.get(MINING)) {
				return test.setAndContinue(MINE);
			}
			if (test.animatable().isSitting()) {
				return test.setAndContinue(SIT);
			}
			return test.setAndContinue(test.isMoving() ? WALK : IDLE);
		}));
		controllers.add(new AnimationController<BambiEntity>("item", 0,
				test -> test.setAndContinue(test.animatable().entityData.get(HOLDING) ? HOLD : EMPTY)));
		controllers.add(new AnimationController<BambiEntity>("act", 2, test -> com.geckolib.animation.object.PlayState.STOP)
				.triggerableAnim("open", OPEN)
				.triggerableAnim("wave", WAVE));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
