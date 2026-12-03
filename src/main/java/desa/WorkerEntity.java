package desa;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.RangedAttackMob;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.ProjectileAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;

public class WorkerEntity extends PathAwareEntity implements RangedAttackMob {
	public final Role role;
	public final SimpleInventory inventory = new SimpleInventory(9);

	private final Map<BlockPos, Long> blocked = new HashMap<>();
	private BlockPos home = BlockPos.ORIGIN;
	private boolean homeSet = false;

	public WorkerEntity(EntityType<? extends PathAwareEntity> type, World world, Role role) {
		super(type, world);
		this.role = role;
		this.setPersistent();
		this.setupGoals();
		this.setCustomName(Text.translatable("entity.desa." + role.id));
		this.setCustomNameVisible(true);
	}

	public static DefaultAttributeContainer.Builder createAttributes(Role role) {
		double health = 20.0;
		double attack = 1.0;
		switch (role) {
			case GUARD -> { health = 40.0; attack = 2.0; }
			case ROYAL_GUARD -> { health = 60.0; attack = 3.0; }
			case HUNTER -> health = 24.0;
			case KING -> health = 60.0;
			default -> { }
		}
		return MobEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, health)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
			.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, attack)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
	}

	/** Dikosongkan: goal dipasang di setupGoals() setelah role terisi. */
	@Override
	protected void initGoals() {
	}

	private void setupGoals() {
		goalSelector.add(0, new SwimGoal(this));

		if (role == Role.KING) {
			goalSelector.add(3, new WorkerGoals.ReturnHomeGoal(this));
			goalSelector.add(6, new WanderAroundFarGoal(this, 0.5));
			goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
			goalSelector.add(8, new LookAroundGoal(this));
			return;
		}

		if (role == Role.HUNTER) {
			goalSelector.add(1, new ProjectileAttackGoal(this, 1.0, 20, 15.0f));
		} else {
			goalSelector.add(1, new MeleeAttackGoal(this, 1.2, true));
		}

		if (role.gathers) {
			goalSelector.add(2, new WorkerGoals.DepositGoal(this));
			goalSelector.add(4, new WorkerGoals.LootGoal(this));
		}
		goalSelector.add(3, new WorkerGoals.ReturnHomeGoal(this));

		switch (role) {
			case FARMER -> goalSelector.add(5, new WorkerGoals.FarmGoal(this));
			case RANCHER -> goalSelector.add(5, new WorkerGoals.RanchGoal(this));
			case MINER -> goalSelector.add(5, new WorkerGoals.MineGoal(this));
			default -> { }
		}

		goalSelector.add(6, new WanderAroundFarGoal(this, 0.6));
		goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		goalSelector.add(8, new LookAroundGoal(this));

		targetSelector.add(1, new RevengeGoal(this).setGroupRevenge());
		if (role.isGuard() || role == Role.HUNTER) {
			targetSelector.add(2, new ActiveTargetGoal<>(this, HostileEntity.class, 10, true, false,
				e -> !(e instanceof EndermanEntity)));
		}
		if (role == Role.HUNTER) {
			targetSelector.add(3, new ActiveTargetGoal<>(this, MobEntity.class, 40, true, false, this::isWildGame));
		}
	}

	/** Hewan ternak yang berada jauh dari desa dianggap buruan. */
	private boolean isWildGame(LivingEntity e) {
		boolean game = e instanceof CowEntity || e instanceof SheepEntity || e instanceof PigEntity
			|| e instanceof ChickenEntity || e instanceof RabbitEntity;
		return game && !e.isBaby() && e.squaredDistanceTo(Vec3d.ofCenter(getHome())) > 400.0;
	}

	// ---------- rumah / batas wilayah ----------

	public BlockPos getHome() {
		if (!homeSet) {
			home = getBlockPos();
			homeSet = true;
		}
		return home;
	}

	public boolean inLeash(BlockPos pos) {
		double r = role.leash;
		return getHome().getSquaredDistance(pos) <= r * r;
	}

	public boolean isBlacklisted(BlockPos pos) {
		Long until = blocked.get(pos);
		if (until == null) {
			return false;
		}
		if (getWorld().getTime() > until) {
			blocked.remove(pos);
			return false;
		}
		return true;
	}

	public void blacklist(BlockPos pos) {
		blocked.put(pos.toImmutable(), getWorld().getTime() + 2400L);
	}

	// ---------- perlengkapan ----------

	@Override
	public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason spawnReason,
			@Nullable EntityData entityData, @Nullable NbtCompound entityNbt) {
		home = getBlockPos();
		homeSet = true;
		equipForRole();
		return super.initialize(world, difficulty, spawnReason, entityData, entityNbt);
	}

	private void equipForRole() {
		switch (role) {
			case FARMER -> equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_HOE));
			case RANCHER -> equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.WHEAT));
			case MINER -> {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
				equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			}
			case HUNTER -> {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
				equipStack(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
				equipStack(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
			}
			case GUARD -> {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
				equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			}
			case ROYAL_GUARD -> {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
				equipStack(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
				equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				equipStack(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
				equipStack(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
			}
			case KING -> {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
				equipStack(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				equipStack(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
				equipStack(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
				equipStack(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
			}
		}
	}

	// ---------- panah pemburu ----------

	@Override
	public void attack(LivingEntity target, float pullProgress) {
		PersistentProjectileEntity arrow = ProjectileUtil.createArrowProjectile(this, new ItemStack(Items.ARROW), pullProgress);
		double dx = target.getX() - getX();
		double dy = target.getBodyY(0.3333333333333333) - arrow.getY();
		double dz = target.getZ() - getZ();
		double h = Math.sqrt(dx * dx + dz * dz);
		arrow.setVelocity(dx, dy + h * 0.2, dz, 1.6f, (float) (14 - getWorld().getDifficulty().getId() * 4));
		playSound(SoundEvents.ENTITY_SKELETON_SHOOT, 1.0f, 1.0f / (getRandom().nextFloat() * 0.4f + 0.8f));
		getWorld().spawnEntity(arrow);
	}

	// ---------- inventaris ----------

	public int filledSlots() {
		int n = 0;
		for (int i = 0; i < inventory.size(); i++) {
			if (!inventory.getStack(i).isEmpty()) {
				n++;
			}
		}
		return n;
	}

	public void collect(ItemEntity item) {
		ItemStack rest = inventory.addStack(item.getStack().copy());
		if (rest.isEmpty()) {
			item.discard();
		} else {
			item.setStack(rest);
		}
	}

	@Override
	public void tickMovement() {
		super.tickMovement();
		if (!getWorld().isClient && isAlive() && role.gathers && age % 10 == 0) {
			for (ItemEntity item : getWorld().getEntitiesByClass(ItemEntity.class,
					getBoundingBox().expand(1.5, 0.5, 1.5), i -> i.isAlive() && inventory.canInsert(i.getStack()))) {
				collect(item);
			}
		}
	}

	@Override
	public void onDeath(DamageSource damageSource) {
		if (!getWorld().isClient) {
			ItemScatterer.spawn(getWorld(), getBlockPos(), inventory);
		}
		super.onDeath(damageSource);
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	// ---------- simpan / muat ----------

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("HomeSet", homeSet);
		nbt.putInt("HomeX", home.getX());
		nbt.putInt("HomeY", home.getY());
		nbt.putInt("HomeZ", home.getZ());
		nbt.put("WorkerInv", inventory.toNbtList());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.getBoolean("HomeSet")) {
			home = new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ"));
			homeSet = true;
		}
		inventory.readNbtList(nbt.getList("WorkerInv", NbtElement.COMPOUND_TYPE));
	}
}
