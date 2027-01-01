package com.seza.bambimod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Bambi, a little deer hybrid: she is met at her tent, grows attached, and in the end is adopted. */
public class BambiEntity extends PathfinderMob implements GeoEntity {
	// What her body is doing (sent to the client for the animations).
	private static final int POSE_NONE = 0;
	private static final int POSE_SIT = 1;
	private static final int POSE_STAND_UP = 2;
	private static final int POSE_SLEEP = 3;
	private static final int POSE_HUG = 4;
	private static final int POSE_PAT = 5;
	private static final int POSE_EAT = 6;
	private static final int POSE_TALK = 7;

	// What she is busy with (server only).
	private enum State { FREE, STANDING, APPROACHING, TALKING, ACTING, SLEEPING, GIFTING, CARRIED, CAGED }

	// Where the player told her to be.
	private static final int TENT = 0;
	private static final int FOLLOW = 1;
	private static final int STAY = 2;
	private static final int HOME = 3;

	private static final int NEED_NONE = 0;
	private static final int NEED_FOOD = 1;
	private static final int NEED_WATER = 2;
	private static final int NEED_HUG = 3;

	public static final int[] LEVELS = {0, 60, 160, 320, 520};
	private static final int MAX_POINTS = 700;
	private static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, BambiMod.id("bambi_food"));
	private static final Item[] FAVORITES = {Items.APPLE, Items.CARROT, Items.SWEET_BERRIES, Items.MELON_SLICE, Items.POPPY, Items.DANDELION, Items.CORNFLOWER};
	private static final Item[] GIFTS = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.PINK_TULIP, Items.OXEYE_DAISY, Items.APPLE, Items.SWEET_BERRIES, Items.MELON_SLICE};

	private static final RawAnimation SIT = loop("sit");
	private static final RawAnimation STAND_UP = once("stand_up");
	private static final RawAnimation SLEEP = loop("sleep");
	private static final RawAnimation HUG = once("hug");
	private static final RawAnimation PAT = once("pat");
	private static final RawAnimation EAT = once("eat");
	private static final RawAnimation TALK = loop("talk");
	private static final RawAnimation IDLE = loop("idle");
	private static final RawAnimation WALK = loop("walk");
	private static final RawAnimation RUN = loop("run");
	private static final RawAnimation SWIM = loop("swim");
	private static final RawAnimation CRAWL = loop("crawl");

	private static final EntityDataAccessor<Integer> POSE = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> CRAWLING = SynchedEntityData.defineId(BambiEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	// Saved.
	private BlockPos tent;
	private BlockPos house;
	private BlockPos bed;
	private UUID friend;
	private boolean met;
	private boolean adopted;
	private int points;
	private int mode = TENT;
	private long sleepDay = -1;
	private long raidDay = -1;
	private boolean bossBeaten;
	private BlockPos camp;
	/** The cage of the base they have already built, so that there is only ever one. */
	private BlockPos base;

	// Not saved: who is carrying her off.
	private HunterEntity captor;
	private long cryAt;

	// Not saved.
	private State state = State.FREE;
	private int time;
	private int actionTicks;
	private String node = "";
	private String pending = "";
	private int need = NEED_NONE;
	private long needSince;
	private long nextNeed;
	private long nextGift;
	private long fedAt;
	private long drankAt;
	private long huggedAt;
	private long pattedAt;
	private long talkedAt;
	private long attentionAt;
	private long askMommyAt;
	private Vec3 friendSpot = Vec3.ZERO;
	private int stillTicks;
	private int walkingTicks;
	private int countedKill = -1;

	public BambiEntity(EntityType<? extends BambiEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
		this.setPathfindingMalus(PathType.WATER, 0.0F);
	}

	private static RawAnimation loop(String name) {
		return RawAnimation.begin().thenLoop("animation.bambi." + name);
	}

	private static RawAnimation once(String name) {
		return RawAnimation.begin().thenPlayAndHold("animation.bambi." + name);
	}

	public static AttributeSupplier.Builder createBambiAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(POSE, POSE_SIT);
		builder.define(RUNNING, false);
		builder.define(CRAWLING, false);
	}

	public void setHome(BlockPos pos) {
		this.tent = pos.immutable();
	}

	public int level_() {
		int result = 0;
		for (int i = 0; i < LEVELS.length; i++) {
			if (this.points >= LEVELS[i]) {
				result = i;
			}
		}
		// The last level only counts once the player has said yes.
		return result == 4 && !this.adopted ? 3 : result;
	}

	private void pose(int pose) {
		if (this.entityData.get(POSE) != pose) {
			this.entityData.set(POSE, pose);
		}
	}

	private void enter(State next) {
		if (this.state == State.SLEEPING) {
			this.setNoGravity(false);
		}
		this.state = next;
		this.time = 0;
		this.getNavigation().stop();
		this.entityData.set(RUNNING, false);
		this.entityData.set(CRAWLING, false);
		this.pose(POSE_NONE);
	}

	private void act(int pose, int ticks) {
		this.enter(State.ACTING);
		this.actionTicks = ticks;
		this.pose(pose);
	}

	private ServerPlayer friendPlayer(ServerLevel level) {
		return this.friend != null && level.getPlayerByUUID(this.friend) instanceof ServerPlayer player ? player : null;
	}

	private boolean isFriend(Player player) {
		return player.getUUID().equals(this.friend);
	}

	private String nameFor(Player player) {
		return this.adopted ? "Mommy" : player.getName().getString();
	}

	private Item favorite() {
		return FAVORITES[(int) (this.level().getGameTime() / 24000 % FAVORITES.length)];
	}

	private void say(Player player, String key, SoundEvent sound) {
		if (player instanceof ServerPlayer server) {
			server.sendSystemMessage(Component.translatable("entity.bambimod.bambi").append(": ")
					.append(Component.translatable("say.bambimod." + key, this.nameFor(player))));
		}
		if (sound != null) {
			this.playSound(sound, 0.8F, 0.95F + this.getRandom().nextFloat() * 0.1F);
		}
	}

	private void hearts(int count) {
		if (this.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.0, this.getZ(), count, 0.25, 0.2, 0.25, 0.0);
		}
	}

	private void addPoints(int amount, Player player) {
		int before = this.level_();
		int floor = this.adopted ? LEVELS[4] : 0;
		this.points = Math.max(floor, Math.min(MAX_POINTS, this.points + amount));
		if (this.level_() > before) {
			this.hearts(8);
			this.say(player, "levelup", ModSounds.HAPPY);
		}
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
		if (this.tent == null) {
			this.tent = this.blockPosition();
		}
		ServerPlayer player = this.friendPlayer(level);
		if (player != null && this.met && this.camp == null && this.state != State.CARRIED) {
			this.watch(level, player);
		}
		switch (this.state) {
			case CARRIED -> this.carried(level, player);
			case CAGED -> {
				this.pose(POSE_SIT);
				if (player != null && this.distanceTo(player) < 10.0F && level.getGameTime() >= this.cryAt) {
					this.cryAt = level.getGameTime() + 200;
					this.say(player, "rescueme", ModSounds.SAD);
				}
			}
			case FREE -> this.free(level, player);
			case STANDING -> {
				this.pose(POSE_STAND_UP);
				if (player != null) {
					this.face(player);
				}
				if (this.time >= 24) {
					this.enter(State.APPROACHING);
				}
			}
			case APPROACHING -> {
				if (player == null || !player.isAlive() || this.distanceTo(player) > 32.0F || this.time > 300) {
					this.enter(State.FREE);
				} else if (this.distanceTo(player) < 2.3F && this.hasLineOfSight(player)) {
					this.enter(State.TALKING);
					this.open(player, this.pending);
					this.met = true;
				} else {
					this.walkTo(player.position(), this.distanceTo(player) > 6.0F);
				}
			}
			case TALKING -> {
				this.pose(POSE_TALK);
				if (player == null || !player.isAlive() || this.distanceTo(player) > 8.0F) {
					this.enter(State.FREE);
				} else {
					this.face(player);
				}
			}
			case ACTING -> {
				if (player != null) {
					this.face(player);
				}
				if (this.time >= this.actionTicks) {
					this.enter(State.FREE);
				}
			}
			case SLEEPING -> {
				this.pose(POSE_SLEEP);
				boolean ownerAsleep = player != null && player.isSleeping();
				if (this.time > 40 && !ownerAsleep && !level.isDarkOutside()) {
					this.enter(State.FREE);
					if (player != null) {
						this.say(player, "morning", ModSounds.HAPPY);
					}
				}
			}
			case GIFTING -> {
				if (player == null || !player.isAlive() || this.time > 400) {
					this.enter(State.FREE);
				} else if (this.distanceTo(player) < 2.2F) {
					this.handOver(level, player, new ItemStack(GIFTS[this.getRandom().nextInt(GIFTS.length)]));
					this.say(player, "gift", ModSounds.HAPPY);
					this.act(POSE_HUG, 40);
				} else {
					this.walkTo(player.position(), this.distanceTo(player) > 6.0F);
				}
			}
		}
	}

	/** At night the hunters sometimes come; once she is adopted their leader comes too. */
	private void tickRaids(ServerLevel level, ServerPlayer player, long now) {
		if (this.level_() < 2 || this.bossBeaten || this.tickCount % 100 != 0) {
			return;
		}
		boolean near = this.distanceTo(player) < 24.0F;
		var hunters = level.getEntitiesOfClass(HunterEntity.class, this.getBoundingBox().inflate(24.0));
		if (!hunters.isEmpty()) {
			if (near && now >= this.cryAt) {
				this.cryAt = now + 300;
				this.say(player, "scared", ModSounds.SAD);
			}
			return;
		}
		long day = now / 24000;
		if (this.raidDay < 0) {
			// First sign: a warning, a few days of peace.
			this.raidDay = day;
			this.say(player, "footprints", ModSounds.SAD);
		} else if (near && day >= this.raidDay + 3 && level.isDarkOutside() && !player.isSleeping()
				&& this.state != State.SLEEPING && this.getRandom().nextInt(6) == 0) {
			this.raidDay = day;
			Raids.attack(level, player, this.adopted);
			this.say(player, this.adopted ? "boss" : "raid", ModSounds.SAD);
		}
	}

	/** Only a Bambi who is attached enough to be raided can be carried off. */
	public boolean canBeTaken() {
		return this.met && this.camp == null && this.state != State.CARRIED && this.level_() >= 2;
	}

	public void takenBy(HunterEntity hunter) {
		this.captor = hunter;
		this.enter(State.CARRIED);
		this.setNoGravity(true);
		if (this.level() instanceof ServerLevel level) {
			ServerPlayer player = this.friendPlayer(level);
			if (player != null) {
				this.say(player, "taken", ModSounds.SAD);
			}
		}
	}

	/** Held by a hunter: stop them within fifteen seconds, or she ends up at their camp. */
	private void carried(ServerLevel level, ServerPlayer player) {
		if (this.captor == null || !this.captor.isAlive()) {
			boolean beaten = this.captor != null && this.captor.isDeadOrDying();
			this.captor = null;
			if (beaten) {
				this.setNoGravity(false);
				this.enter(State.FREE);
				if (player != null) {
					this.say(player, "saved", ModSounds.HAPPY);
				}
			} else {
				this.toCamp(level, player);
			}
			return;
		}
		// Held at the hunter's side while he runs away from her friend.
		double side = Math.toRadians(this.captor.getYRot());
		this.setPos(this.captor.getX() + Math.cos(side) * 0.6, this.captor.getY() + 0.5, this.captor.getZ() + Math.sin(side) * 0.6);
		if (player != null && this.time % 20 == 1) {
			this.captor.getNavigation().moveTo(2 * this.captor.getX() - player.getX(), this.captor.getY(),
					2 * this.captor.getZ() - player.getZ(), 1.0);
		}
		if (this.time > 300) {
			this.captor.discard();
			this.captor = null;
			this.toCamp(level, player);
		}
	}

	private void toCamp(ServerLevel level, ServerPlayer player) {
		this.camp = Raids.buildCamp(level, this.blockPosition(), this.base, this.adopted && !this.bossBeaten);
		this.base = this.camp;
		this.setNoGravity(false);
		this.enter(State.CAGED);
		this.teleportTo(this.camp.getX() + 0.5, this.camp.getY(), this.camp.getZ() + 0.5);
		if (player != null) {
			player.sendSystemMessage(Component.translatable("say.bambimod.camp", this.camp.getX(), this.camp.getY(), this.camp.getZ()));
		}
	}

	/** Her friend reaches her in the camp. */
	private void rescue(ServerLevel level, Player player) {
		if (!level.getEntitiesOfClass(HunterEntity.class, this.getBoundingBox().inflate(12.0), HunterEntity::isAlive).isEmpty()) {
			this.say(player, "behind", ModSounds.SAD);
			return;
		}
		this.camp = null;
		this.mode = FOLLOW;
		this.enter(State.FREE);
		this.teleportTo(player.getX(), player.getY(), player.getZ());
		this.hearts(12);
		this.say(player, "rescued", ModSounds.HAPPY);
		this.addPoints(30, player);
	}

	public void bossDefeated() {
		if (!this.met) {
			return;
		}
		this.bossBeaten = true;
		if (this.level() instanceof ServerLevel level) {
			ServerPlayer player = this.friendPlayer(level);
			if (player != null) {
				this.say(player, "bossdead", ModSounds.HAPPY);
			}
		}
	}

	public BlockPos campPos() {
		return this.camp;
	}

	/** Testing: bring the hunters now. */
	public void testRaid(ServerPlayer player, boolean boss) {
		if (this.isFriend(player) && this.level() instanceof ServerLevel level) {
			this.bossBeaten = false;
			this.points = Math.max(this.points, LEVELS[2]);
			Raids.attack(level, player, boss);
		}
	}

	/** Puts an item in the player's inventory, or on the ground if there is no room. */
	private void handOver(ServerLevel level, Player player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			this.spawnAtLocation(level, stack);
		}
	}

	/** Things she notices about her friend all the time: standing still, fights, needs, time together. */
	private void watch(ServerLevel level, ServerPlayer player) {
		long now = level.getGameTime();
		if (player.position().distanceToSqr(this.friendSpot) < 2.25) {
			this.stillTicks++;
		} else {
			this.friendSpot = player.position();
			this.stillTicks = 0;
		}
		boolean near = this.distanceTo(player) < 16.0F;
		if (near && this.tickCount % 1200 == 0) {
			this.addPoints(1, player);
		}
		LivingEntity target = player.getLastHurtMob();
		if (near && target instanceof Enemy && target.isDeadOrDying() && target.getId() != this.countedKill) {
			this.countedKill = target.getId();
			this.addPoints(4, player);
			this.say(player, "protect", null);
		}
		if (player.isSleeping() && this.state != State.SLEEPING && this.state != State.TALKING
				&& this.level_() >= 2 && this.distanceTo(player) < 48.0F) {
			player.getSleepingPos().ifPresent(head -> {
				this.bed = head.immutable();
				this.lieOnBed(level);
				long day = now / 24000;
				if (day != this.sleepDay) {
					this.sleepDay = day;
					this.addPoints(20, player);
				}
			});
		}
		this.tickRaids(level, player, now);
		if (this.adopted && this.state != State.SLEEPING) {
			this.tickNeeds(player, now);
		} else if (this.points >= LEVELS[4] && !this.adopted && this.state == State.FREE && near && now >= this.askMommyAt) {
			this.askMommyAt = now + 2400;
			this.pending = "mommy";
			this.enter(State.APPROACHING);
		}
	}

	private void tickNeeds(ServerPlayer player, long now) {
		if (this.nextNeed == 0) {
			this.nextNeed = now + 3600;
		}
		if (this.need == NEED_NONE) {
			if (now >= this.nextNeed) {
				this.need = 1 + this.getRandom().nextInt(3);
				this.needSince = now;
				this.askForNeed(player);
			}
		} else if (now - this.needSince > 6000) {
			this.need = NEED_NONE;
			this.nextNeed = now + 4800;
			this.addPoints(-10, player);
			this.say(player, "neglect", ModSounds.SAD);
		} else if ((now - this.needSince) % 1200 == 1199) {
			this.askForNeed(player);
		}
	}

	private void askForNeed(Player player) {
		this.say(player, this.need == NEED_FOOD ? "hungry" : this.need == NEED_WATER ? "thirsty" : "wanthug", ModSounds.SAD);
	}

	private void satisfy(int what, Player player) {
		if (this.need == what) {
			this.need = NEED_NONE;
			this.nextNeed = this.level().getGameTime() + 4800 + this.getRandom().nextInt(2400);
			this.addPoints(8, player);
		}
	}

	private void free(ServerLevel level, ServerPlayer player) {
		long now = level.getGameTime();
		if (!this.met) {
			if (!this.goTo(this.tentSpot())) {
				this.pose(POSE_SIT);
				this.face(0.0F);
				if (this.time % 5 == 0) {
					Player seen = level.getNearestPlayer(this, 10.0);
					if (seen != null && !seen.isSpectator() && this.hasLineOfSight(seen)) {
						this.greet(seen, "start");
					}
				}
			}
			return;
		}
		if (player != null && this.level_() >= 1 && this.distanceTo(player) < 24.0F) {
			if (this.nextGift == 0) {
				this.nextGift = now + 4800;
			} else if (now >= this.nextGift && !player.isSleeping()) {
				this.nextGift = now + 6000 + this.getRandom().nextInt(6000);
				this.enter(State.GIFTING);
				return;
			}
		}
		if (this.mode == STAY) {
			this.pose(POSE_SIT);
			return;
		}
		if (this.mode == HOME && this.bed != null && level.isDarkOutside() && this.bed.closerThan(this.blockPosition(), 24.0)) {
			this.lieOnBed(level);
			return;
		}
		// She sits close by while her friend stays in one place.
		boolean keepClose = player != null && this.level_() >= 1 && this.stillTicks > 400 && this.distanceTo(player) < 16.0F;
		if (this.mode == FOLLOW && player != null) {
			this.follow(level, player);
		} else if (keepClose) {
			if (this.distanceTo(player) > 2.5F) {
				this.pose(POSE_NONE);
				this.walkTo(player.position(), false);
			} else {
				this.rest(player, now);
			}
		} else {
			Vec3 base = this.mode == HOME && this.house != null ? Vec3.atBottomCenterOf(this.house) : this.tentSpot();
			double away = this.position().distanceTo(base);
			if (away > 48.0 && this.mode == HOME) {
				this.teleportTo(base.x, base.y, base.z);
			} else if (this.mode == TENT) {
				if (!this.goTo(base)) {
					this.pose(POSE_SIT);
					this.face(0.0F);
				}
			} else if (away > 8.0) {
				this.pose(POSE_NONE);
				this.walkTo(base, false);
			} else if (this.time % 200 == 0) {
				if (this.getRandom().nextBoolean()) {
					this.pose(POSE_NONE);
					this.getNavigation().moveTo(base.x + this.getRandom().nextInt(9) - 4, base.y, base.z + this.getRandom().nextInt(9) - 4, 0.7);
				} else {
					this.getNavigation().stop();
					this.pose(POSE_SIT);
				}
			}
		}
	}

	private void rest(ServerPlayer player, long now) {
		this.getNavigation().stop();
		this.entityData.set(RUNNING, false);
		if (this.entityData.get(POSE) != POSE_SIT) {
			this.pose(POSE_SIT);
			this.face(player);
			if (this.getRandom().nextInt(3) == 0) {
				this.say(player, "sit", ModSounds.AMBIENT);
			}
		}
		this.getLookControl().setLookAt(player);
		if (this.stillTicks > 1800 && now >= this.attentionAt) {
			this.attentionAt = now + 6000;
			this.say(player, "look", ModSounds.AMBIENT);
		}
	}

	private void follow(ServerLevel level, ServerPlayer player) {
		float distance = this.distanceTo(player);
		boolean sneaky = (player.isCrouching() || player.isVisuallyCrawling()) && distance < 8.0F;
		this.entityData.set(CRAWLING, sneaky);
		if (distance > 16.0F && player.onGround()) {
			this.teleportTo(player.getX(), player.getY(), player.getZ());
		} else if (distance > 3.0F) {
			this.pose(POSE_NONE);
			this.walkTo(player.position(), !sneaky && distance > 7.0F);
		} else if (this.stillTicks > 400 && !sneaky) {
			this.rest(player, level.getGameTime());
		} else {
			this.getNavigation().stop();
			this.entityData.set(RUNNING, false);
			this.pose(POSE_NONE);
			this.getLookControl().setLookAt(player);
		}
	}

	private void walkTo(Vec3 spot, boolean run) {
		this.entityData.set(RUNNING, run);
		if (this.tickCount % 10 == 0 || this.getNavigation().isDone()) {
			double speed = this.entityData.get(CRAWLING) ? 0.5 : run ? 1.5 : 1.0;
			this.getNavigation().moveTo(spot.x, spot.y, spot.z, speed);
		}
	}

	/** Walks to a spot; true while she is still on the way. Far too long on the way, she is put there. */
	private boolean goTo(Vec3 spot) {
		if (this.position().distanceTo(spot) < 0.8) {
			this.getNavigation().stop();
			this.walkingTicks = 0;
			return false;
		}
		this.pose(POSE_NONE);
		if (++this.walkingTicks > 600 || this.position().distanceTo(spot) > 64.0) {
			this.teleportTo(spot.x, spot.y, spot.z);
			this.walkingTicks = 0;
		} else {
			this.walkTo(spot, false);
		}
		return true;
	}

	/** Her sitting place is on the line between two blocks, right in the doorway of the tent. */
	private Vec3 tentSpot() {
		return new Vec3(this.tent.getX(), this.tent.getY(), this.tent.getZ() + 0.5);
	}

	/** Lies down on the foot half of the bed, a little to one side. */
	private void lieOnBed(ServerLevel level) {
		BlockState block = level.getBlockState(this.bed);
		if (!block.hasProperty(BlockStateProperties.HORIZONTAL_FACING) || !block.hasProperty(BlockStateProperties.BED_PART)) {
			this.bed = null;
			return;
		}
		Direction facing = block.getValue(BlockStateProperties.HORIZONTAL_FACING);
		BlockPos foot = this.bed.relative(facing.getOpposite());
		Direction side = facing.getClockWise();
		this.enter(State.SLEEPING);
		this.pose(POSE_SLEEP);
		this.setNoGravity(true);
		this.setDeltaMovement(Vec3.ZERO);
		this.teleportTo(foot.getX() + 0.5 + side.getStepX() * 0.3, foot.getY() + 0.57, foot.getZ() + 0.5 + side.getStepZ() * 0.3);
		this.face(facing.getOpposite().toYRot());
	}

	private void greet(Player player, String first) {
		this.friend = player.getUUID();
		this.pending = first;
		this.enter(State.STANDING);
		this.pose(POSE_STAND_UP);
		this.playSound(ModSounds.AMBIENT, 0.8F, 1.1F);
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
		ServerPlayNetworking.send(player, new OpenDialoguePayload(this.getId(), next, this.nameFor(player),
				this.favorite().getDefaultInstance().getHoverName().getString()));
	}

	/** A reply from the dialogue screen; a negative choice means the screen was closed. */
	public void reply(ServerPlayer player, String from, int choice) {
		if (this.state != State.TALKING || !this.isFriend(player) || !from.equals(this.node)) {
			return;
		}
		String[] next = Dialogue.NODES.get(from);
		if (choice >= 0 && choice < next.length && from.equals("mommy")) {
			this.adopted = true;
			this.points = Math.max(this.points, LEVELS[4]);
			this.hearts(20);
			this.playSound(ModSounds.HAPPY, 1.0F, 1.0F);
		}
		if (choice < 0 || choice >= next.length || next[choice].isEmpty()) {
			this.node = "";
			this.enter(State.FREE);
		} else {
			this.open(player, next[choice]);
		}
	}

	/** The G key: find her near the player and show the menu. */
	public static void openMenu(ServerPlayer player) {
		var found = player.level().getEntitiesOfClass(BambiEntity.class, player.getBoundingBox().inflate(48.0),
				bambi -> bambi.met && bambi.isFriend(player) && bambi.camp == null && bambi.state != State.CARRIED);
		if (found.isEmpty()) {
			player.sendSystemMessage(Component.translatable("menu.bambimod.none"));
			return;
		}
		BambiEntity bambi = found.get(0);
		ServerPlayNetworking.send(player, new OpenMenuPayload(bambi.getId(), bambi.points, bambi.level_(), bambi.need));
	}

	/** A button of the menu: 0-6 are commands, 10-14 are things to talk about. */
	public void command(ServerPlayer player, int command) {
		if (!this.met || !this.isFriend(player) || this.distanceTo(player) > 56.0F
				|| this.camp != null || this.state == State.CARRIED) {
			return;
		}
		if (command >= 10) {
			this.pending = this.topic(command - 10);
			this.enter(State.APPROACHING);
			return;
		}
		int level = this.level_();
		if (command == 4 && level < 1 || command == 2 && level < 2) {
			this.say(player, "shy", ModSounds.AMBIENT);
			return;
		}
		switch (command) {
			case 0 -> this.order(player, FOLLOW, "follow");
			case 1 -> this.order(player, STAY, "stay");
			case 2 -> {
				if (this.house == null) {
					this.addPoints(60, player);
				}
				this.house = player.blockPosition().immutable();
				this.order(player, HOME, "home");
				this.hearts(10);
			}
			case 3 -> {
				// Coming here also means staying with the player, until told otherwise.
				this.teleportTo(player.getX(), player.getY(), player.getZ());
				this.order(player, FOLLOW, "come");
			}
			case 4 -> this.hug(player);
			case 5 -> this.pat(player);
			case 6 -> this.order(player, TENT, "tent");
			default -> {
			}
		}
	}

	private void order(Player player, int newMode, String line) {
		this.mode = newMode;
		this.enter(State.FREE);
		this.say(player, line, newMode == STAY || newMode == TENT ? ModSounds.AMBIENT : ModSounds.HAPPY);
	}

	private String topic(int topic) {
		int level = this.level_();
		long now = this.level().getGameTime();
		if (now - this.talkedAt > 6000 || this.talkedAt == 0) {
			this.talkedAt = now;
			ServerPlayer player = this.friendPlayer((ServerLevel) this.level());
			if (player != null) {
				this.addPoints(5, player);
			}
		}
		return switch (topic) {
			case 1 -> "food";
			case 2 -> level >= 2 ? "family" : "family_locked";
			case 3 -> this.mode == HOME ? "home_ours" : "home_tent";
			case 4 -> this.adopted ? "love_mommy" : level >= 2 ? "love_high" : "love_low";
			default -> this.need == NEED_FOOD ? "how_hungry" : this.need == NEED_WATER ? "how_thirsty"
					: this.need == NEED_HUG ? "how_hug" : this.adopted ? "how_mommy" : level >= 1 ? "how_good" : "how_shy";
		};
	}

	private void hug(Player player) {
		long now = this.level().getGameTime();
		this.act(POSE_HUG, 40);
		this.hearts(5);
		this.say(player, "hug", ModSounds.HAPPY);
		if (this.huggedAt == 0 || now - this.huggedAt > 2400) {
			this.huggedAt = now;
			this.addPoints(6, player);
		}
		this.satisfy(NEED_HUG, player);
	}

	private void pat(Player player) {
		long now = this.level().getGameTime();
		this.act(POSE_PAT, 32);
		this.hearts(2);
		this.say(player, "pat", ModSounds.HAPPY);
		if (this.pattedAt == 0 || now - this.pattedAt > 1200) {
			this.pattedAt = now;
			this.addPoints(3, player);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer)) {
			return InteractionResult.SUCCESS;
		}
		if (!this.met) {
			if (this.state == State.FREE) {
				this.greet(player, "start");
			}
		} else if (this.state == State.CARRIED) {
			return InteractionResult.SUCCESS;
		} else if (this.camp != null && this.isFriend(player) && this.level() instanceof ServerLevel level) {
			this.rescue(level, player);
		} else if (!this.isFriend(player)) {
			this.say(player, "stranger", ModSounds.AMBIENT);
		} else if (this.state == State.SLEEPING) {
			this.say(player, "sleepy", null);
		} else if (this.state != State.TALKING) {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(FOOD)) {
				this.feed(player, stack);
			} else if (stack.is(ItemTags.MEAT)) {
				this.say(player, "meat", ModSounds.SAD);
			} else if (stack.is(Items.POTION)
					&& stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER)) {
				this.drink(player, stack);
			} else if (player.isShiftKeyDown() && this.level_() >= 1) {
				this.hug(player);
			} else {
				this.pat(player);
			}
		}
		return InteractionResult.SUCCESS;
	}

	private void feed(Player player, ItemStack stack) {
		long now = this.level().getGameTime();
		boolean ready = this.fedAt == 0 || now - this.fedAt > 1200;
		if (!ready && this.need != NEED_FOOD) {
			this.say(player, "full", ModSounds.AMBIENT);
			return;
		}
		boolean favorite = stack.is(this.favorite());
		stack.consume(1, player);
		this.fedAt = now;
		this.act(POSE_EAT, 32);
		this.playSound(SoundEvents.GENERIC_EAT.value(), 0.7F, 1.4F);
		this.say(player, favorite ? "favorite" : "yum", ModSounds.HAPPY);
		this.hearts(favorite ? 7 : 3);
		this.addPoints(favorite ? 20 : 8, player);
		this.satisfy(NEED_FOOD, player);
	}

	private void drink(Player player, ItemStack stack) {
		long now = this.level().getGameTime();
		if (this.need != NEED_WATER && this.drankAt != 0 && now - this.drankAt < 2400) {
			this.say(player, "notthirsty", ModSounds.AMBIENT);
			return;
		}
		stack.consume(1, player);
		this.handOver((ServerLevel) this.level(), player, new ItemStack(Items.GLASS_BOTTLE));
		this.drankAt = now;
		this.act(POSE_EAT, 32);
		this.playSound(SoundEvents.GENERIC_DRINK.value(), 0.7F, 1.4F);
		this.say(player, "water", ModSounds.HAPPY);
		this.addPoints(4, player);
		this.satisfy(NEED_WATER, player);
	}

	/** Testing: back to the very first meeting. */
	public void reset() {
		this.met = false;
		this.adopted = false;
		this.friend = null;
		this.house = null;
		this.bed = null;
		this.points = 0;
		this.mode = TENT;
		this.need = NEED_NONE;
		this.camp = null;
		this.captor = null;
		this.raidDay = -1;
		this.bossBeaten = false;
		this.setNoGravity(false);
		this.enter(State.FREE);
	}

	/** Testing: jump to a level (4 makes her ask the question). */
	public void testLevel(int level) {
		this.adopted = false;
		this.askMommyAt = 0;
		this.points = LEVELS[Math.max(0, Math.min(4, level))];
	}

	/** Testing: ask for something now. */
	public void testNeed() {
		this.adopted = true;
		this.points = Math.max(this.points, LEVELS[4]);
		this.need = NEED_NONE;
		this.nextNeed = 1;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Met", this.met);
		output.putBoolean("Adopted", this.adopted);
		output.putInt("Points", this.points);
		output.putInt("Mode", this.mode);
		output.putLong("SleepDay", this.sleepDay);
		output.putLong("RaidDay", this.raidDay);
		output.putBoolean("BossBeaten", this.bossBeaten);
		output.putBoolean("Carried", this.state == State.CARRIED);
		if (this.camp != null) {
			output.store("Camp", BlockPos.CODEC, this.camp);
		}
		if (this.base != null) {
			output.store("Base", BlockPos.CODEC, this.base);
		}
		if (this.friend != null) {
			output.store("Friend", UUIDUtil.CODEC, this.friend);
		}
		if (this.tent != null) {
			output.store("Home", BlockPos.CODEC, this.tent);
		}
		if (this.house != null) {
			output.store("House", BlockPos.CODEC, this.house);
		}
		if (this.bed != null) {
			output.store("Bed", BlockPos.CODEC, this.bed);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.met = input.getBooleanOr("Met", false);
		this.adopted = input.getBooleanOr("Adopted", false);
		this.points = input.getIntOr("Points", 0);
		this.mode = input.getIntOr("Mode", TENT);
		this.sleepDay = input.getLongOr("SleepDay", -1);
		this.friend = input.read("Friend", UUIDUtil.CODEC).orElse(null);
		this.tent = input.read("Home", BlockPos.CODEC).orElse(null);
		this.house = input.read("House", BlockPos.CODEC).orElse(null);
		this.bed = input.read("Bed", BlockPos.CODEC).orElse(null);
		this.raidDay = input.getLongOr("RaidDay", -1);
		this.bossBeaten = input.getBooleanOr("BossBeaten", false);
		this.camp = input.read("Camp", BlockPos.CODEC).orElse(null);
		this.base = input.read("Base", BlockPos.CODEC).orElse(null);
		this.setNoGravity(false);
		if (this.camp != null) {
			this.state = State.CAGED;
		} else if (input.getBooleanOr("Carried", false)) {
			// Saved while being carried off: finish the journey on the next tick.
			this.state = State.CARRIED;
		}
	}

	/** Nothing can hurt her (only /kill and the void), but being hit by her friend hurts her feelings. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, amount);
		}
		if (source.getEntity() instanceof ServerPlayer player && this.met && this.isFriend(player)) {
			this.addPoints(-15, player);
			this.say(player, "hurt", ModSounds.SAD);
		}
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return this.state == State.SLEEPING ? null : ModSounds.AMBIENT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 400;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<BambiEntity>("main", 4, test -> {
			BambiEntity bambi = test.animatable();
			switch (bambi.entityData.get(POSE)) {
				case POSE_SIT:
					if (!test.isMoving()) {
						return test.setAndContinue(SIT);
					}
					break;
				case POSE_STAND_UP:
					return test.setAndContinue(STAND_UP);
				case POSE_SLEEP:
					return test.setAndContinue(SLEEP);
				case POSE_HUG:
					return test.setAndContinue(HUG);
				case POSE_PAT:
					return test.setAndContinue(PAT);
				case POSE_EAT:
					return test.setAndContinue(EAT);
				default:
					break;
			}
			if (bambi.isInWater() && !bambi.onGround()) {
				return test.setAndContinue(SWIM);
			}
			if (bambi.entityData.get(CRAWLING)) {
				return test.setAndContinue(CRAWL);
			}
			if (test.isMoving()) {
				return test.setAndContinue(bambi.entityData.get(RUNNING) ? RUN : WALK);
			}
			return test.setAndContinue(bambi.entityData.get(POSE) == POSE_TALK ? TALK : IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.cache;
	}
}
