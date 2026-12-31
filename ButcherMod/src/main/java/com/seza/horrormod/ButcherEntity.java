package com.seza.horrormod;

import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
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
	private static final RawAnimation CRAWL = RawAnimation.begin().thenLoop("animation.butcher.crawl");
	private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.butcher.sit");
	private static final RawAnimation MINE = RawAnimation.begin().thenLoop("animation.butcher.mine");
	private static final RawAnimation OPEN = RawAnimation.begin().thenPlay("animation.butcher.open");
	private static final RawAnimation PUNCH = RawAnimation.begin().thenPlay("animation.butcher.attack_punch");
	private static final RawAnimation WEAPON = RawAnimation.begin().thenPlay("animation.butcher.attack_weapon");

	private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private static final EntityDataAccessor<Boolean> CRAWLING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> MINING = SynchedEntityData.defineId(ButcherEntity.class, EntityDataSerializers.BOOLEAN);
	private static final int MINE_TICKS = 40;

	/** Things he opened and will close again, with the game tick to close them. */
	private final Map<BlockPos, Long> opened = new HashMap<>();
	private BlockPos miningPos;
	private int miningProgress;
	private Vec3 lastCheck = Vec3.ZERO;

	/** Beyond this distance he moves up behind the player, before his chunk can stop ticking. */
	private static final double CATCH_UP_DISTANCE = 32.0;

	private Player followTarget;

	public ButcherEntity(EntityType<? extends ButcherEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
		this.getNavigation().setCanOpenDoors(true);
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
		builder.define(CRAWLING, false);
		builder.define(SITTING, false);
		builder.define(MINING, false);
	}

	/** Go after a player until told to stop. Running also makes him roar. */
	public void follow(Player player, boolean running) {
		this.followTarget = player;
		this.entityData.set(SITTING, false);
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
		if (this.level() instanceof ServerLevel serverLevel) {
			this.tickActions(serverLevel);
		}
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
			} else if (this.isCrawling()) {
				this.getNavigation().stop();
				this.getMoveControl().setWantedPosition(this.followTarget.getX(), this.getY(), this.followTarget.getZ(), 0.8);
			} else if (this.miningPos != null) {
				this.getNavigation().stop();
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

	// ---- sitting, crawling, opening and mining

	public boolean isCrawling() {
		return this.entityData.get(CRAWLING);
	}

	public boolean isSitting() {
		return this.entityData.get(SITTING);
	}

	public void setSitting(boolean sitting) {
		if (sitting) {
			this.stopFollowing();
		}
		this.entityData.set(SITTING, sitting);
	}

	public void setCrawling(boolean crawling) {
		this.entityData.set(CRAWLING, crawling);
		this.refreshDimensions();
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (CRAWLING.equals(key)) {
			this.refreshDimensions();
		}
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		if (this.isCrawling()) {
			return EntityDimensions.scalable(0.8F, 0.9F).withEyeHeight(0.6F);
		}
		return super.getDefaultDimensions(pose);
	}

	private boolean canStandUp() {
		return this.level().noCollision(this, this.getType().getDimensions().makeBoundingBox(this.position()));
	}

	private void tickActions(ServerLevel level) {
		this.closeBehind(level);
		if (this.miningPos != null) {
			this.tickMining(level);
		}
		if (this.isSitting()) {
			this.getNavigation().stop();
			return;
		}
		boolean busy = this.followTarget != null || this.miningPos != null;
		if (busy && this.tickCount % 4 == 0) {
			this.openInTheWay(level);
		}
		// Now and then, while he has nothing to do, he rummages in a chest or barrel.
		if (!busy && this.random.nextInt(600) == 0) {
			this.openNearby(level, true);
		}
		if (this.tickCount % 15 != 0) {
			return;
		}
		if (this.isCrawling() && this.canStandUp()) {
			this.setCrawling(false);
		}
		boolean stuck = this.position().distanceToSqr(this.lastCheck) < 0.1;
		this.lastCheck = this.position();
		Player target = this.followTarget;
		if (stuck && target != null && this.distanceTo(target) > 2.5F && this.miningPos == null && !this.isDeepInWater()) {
			this.getPastObstacle(level, target);
		}
	}

	/** He is stuck on the way to the player: crawl under it, or break through it. */
	private void getPastObstacle(ServerLevel level, Player target) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		Direction side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
		BlockPos ahead = this.blockPosition().relative(side);
		boolean feetFree = level.getBlockState(ahead).getCollisionShape(level, ahead).isEmpty();
		boolean headBlocked = !level.getBlockState(ahead.above()).getCollisionShape(level, ahead.above()).isEmpty();
		if (feetFree && headBlocked) {
			this.setCrawling(true);
			return;
		}
		for (int up = 0; up <= 2; up++) {
			if (isMinable(level.getBlockState(ahead.above(up)))) {
				this.mine(ahead.above(up));
				return;
			}
		}
		this.getJumpControl().jump();
	}

	/** Only natural things: trees and stone. He never breaks chests, beds or other builds on his own. */
	private static boolean isMinable(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.BASE_STONE_OVERWORLD)
				|| state.is(Blocks.COBBLESTONE) || state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK);
	}

	public void mine(BlockPos pos) {
		this.entityData.set(SITTING, false);
		this.miningPos = pos.immutable();
		this.miningProgress = 0;
	}

	private void tickMining(ServerLevel level) {
		BlockState state = level.getBlockState(this.miningPos);
		if (state.isAir() || state.getDestroySpeed(level, this.miningPos) < 0) {
			this.stopMining(level);
			return;
		}
		Vec3 centre = Vec3.atCenterOf(this.miningPos);
		if (this.position().distanceTo(centre) > 3.5) {
			this.entityData.set(MINING, false);
			if (this.tickCount % 10 == 0) {
				this.getNavigation().moveTo(centre.x, centre.y, centre.z, 1.0);
			}
			return;
		}
		this.getNavigation().stop();
		this.entityData.set(MINING, true);
		this.getLookControl().setLookAt(centre);
		this.miningProgress++;
		level.destroyBlockProgress(this.getId(), this.miningPos, this.miningProgress * 10 / MINE_TICKS);
		if (this.miningProgress % 8 == 0) {
			level.playSound(null, this.miningPos, state.getSoundType().getHitSound(), SoundSource.HOSTILE, 1.0F, 0.8F);
		}
		if (this.miningProgress >= MINE_TICKS) {
			level.destroyBlock(this.miningPos, true, this);
			this.stopMining(level);
		}
	}

	private void stopMining(ServerLevel level) {
		level.destroyBlockProgress(this.getId(), this.miningPos, -1);
		this.miningPos = null;
		this.entityData.set(MINING, false);
	}

	/** Opens doors, trapdoors and gates right around and in front of him. */
	private void openInTheWay(ServerLevel level) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, this.getYRot()).scale(0.9);
		BlockPos here = this.blockPosition();
		BlockPos front = BlockPos.containing(this.position().add(forward));
		for (BlockPos base : new BlockPos[] {here, front}) {
			for (int up = 0; up <= 2; up++) {
				BlockPos pos = base.above(up);
				Block block = level.getBlockState(pos).getBlock();
				if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) {
					this.open(level, pos);
				}
			}
		}
	}

	/** Opens the closest openable thing within a few blocks. */
	public boolean openNearby(ServerLevel level, boolean containersOnly) {
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(this.blockPosition().offset(-3, -1, -3), this.blockPosition().offset(3, 2, 3))) {
			Block block = level.getBlockState(pos).getBlock();
			boolean container = block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock
					|| block instanceof EnderChestBlock;
			boolean passage = block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock;
			double distance = pos.distSqr(this.blockPosition());
			if ((container || (!containersOnly && passage)) && distance < bestDistance) {
				best = pos.immutable();
				bestDistance = distance;
			}
		}
		if (best == null) {
			return false;
		}
		this.getLookControl().setLookAt(Vec3.atCenterOf(best));
		this.open(level, best);
		return true;
	}

	private void open(ServerLevel level, BlockPos pos) {
		if (this.setOpen(level, pos, true)) {
			this.triggerAnim("attack", "open");
			this.opened.put(pos.immutable(), level.getGameTime() + 40);
		}
	}

	private boolean setOpen(ServerLevel level, BlockPos pos, boolean open) {
		BlockState state = level.getBlockState(pos);
		Block block = state.getBlock();
		SoundEvent sound;
		if (block instanceof DoorBlock door) {
			if (state.getValue(BlockStateProperties.OPEN) == open) {
				return false;
			}
			door.setOpen(this, level, state, pos, open);
			return true;
		} else if (block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock) {
			// Lid animation only; the contents are not touched.
			level.blockEvent(pos, block, 1, open ? 1 : 0);
			sound = open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
		} else if (block instanceof TrapDoorBlock || block instanceof FenceGateBlock || block instanceof BarrelBlock) {
			if (state.getValue(BlockStateProperties.OPEN) == open) {
				return false;
			}
			level.setBlock(pos, state.setValue(BlockStateProperties.OPEN, open), 3);
			if (block instanceof BarrelBlock) {
				sound = open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
			} else if (block instanceof FenceGateBlock) {
				sound = open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE;
			} else {
				sound = open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE;
			}
		} else {
			return false;
		}
		level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 0.9F);
		return true;
	}

	/** Closes what he opened once he has moved away. */
	private void closeBehind(ServerLevel level) {
		Iterator<Map.Entry<BlockPos, Long>> iterator = this.opened.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<BlockPos, Long> entry = iterator.next();
			if (level.getGameTime() >= entry.getValue() && this.position().distanceTo(Vec3.atCenterOf(entry.getKey())) > 2.0) {
				this.setOpen(level, entry.getKey(), false);
				iterator.remove();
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
			if (test.animatable().isCrawling()) {
				return test.setAndContinue(CRAWL);
			}
			if (test.animatable().isSitting()) {
				return test.setAndContinue(SIT);
			}
			if (test.animatable().isDeepInWater()) {
				return test.setAndContinue(SWIM);
			}
			if (!test.isMoving()) {
				return test.setAndContinue(IDLE);
			}
			return test.setAndContinue(test.animatable().entityData.get(RUNNING) ? RUN : WALK);
		}));
		controllers.add(new AnimationController<ButcherEntity>("attack", 2,
				test -> test.animatable().entityData.get(MINING) ? test.setAndContinue(MINE) : PlayState.STOP)
				.triggerableAnim("open", OPEN)
				.triggerableAnim("punch", PUNCH)
				.triggerableAnim("weapon", WEAPON));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
