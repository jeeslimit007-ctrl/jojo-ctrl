package desa;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.Block;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class WorkerGoals {
	private WorkerGoals() {
	}

	// =====================================================================
	// Pulang ke titik rumah kalau terlalu jauh
	// =====================================================================
	public static class ReturnHomeGoal extends Goal {
		private final WorkerEntity mob;
		private int timer;

		public ReturnHomeGoal(WorkerEntity mob) {
			this.mob = mob;
			this.timer = mob.getRandom().nextInt(40);
			setControls(EnumSet.of(Control.MOVE));
		}

		@Override
		public boolean canStart() {
			if (mob.getTarget() != null) {
				return false;
			}
			if (--timer > 0) {
				return false;
			}
			timer = 40;
			double r = mob.role.leash;
			return mob.getHome().getSquaredDistance(mob.getBlockPos()) > r * r;
		}

		@Override
		public boolean shouldContinue() {
			return mob.getTarget() == null && !mob.getNavigation().isIdle();
		}

		@Override
		public void start() {
			BlockPos h = mob.getHome();
			mob.getNavigation().startMovingTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, 1.0);
		}

		@Override
		public void stop() {
			mob.getNavigation().stop();
		}
	}

	// =====================================================================
	// Simpan hasil kerja ke peti / barrel di dekat rumah
	// =====================================================================
	public static class DepositGoal extends Goal {
		private final WorkerEntity mob;
		private BlockPos chest;
		private int timer;
		private int giveUp;

		public DepositGoal(WorkerEntity mob) {
			this.mob = mob;
			this.timer = mob.getRandom().nextInt(100);
			setControls(EnumSet.of(Control.MOVE));
		}

		@Override
		public boolean canStart() {
			if (mob.getTarget() != null) {
				return false;
			}
			if (--timer > 0) {
				return false;
			}
			timer = 100;
			if (mob.filledSlots() < 3) {
				return false;
			}
			chest = findChest();
			return chest != null;
		}

		private BlockPos findChest() {
			World w = mob.getWorld();
			BlockPos h = mob.getHome();
			BlockPos best = null;
			double bestDist = Double.MAX_VALUE;
			for (BlockPos p : BlockPos.iterate(h.add(-12, -4, -12), h.add(12, 4, 12))) {
				BlockState s = w.getBlockState(p);
				if (s.getBlock() instanceof ChestBlock || s.isOf(Blocks.BARREL)) {
					double d = p.getSquaredDistance(mob.getBlockPos());
					if (d < bestDist) {
						bestDist = d;
						best = p.toImmutable();
					}
				}
			}
			return best;
		}

		@Override
		public boolean shouldContinue() {
			return chest != null && giveUp > 0 && mob.getTarget() == null;
		}

		@Override
		public void start() {
			giveUp = 400;
			walk();
		}

		private void walk() {
			mob.getNavigation().startMovingTo(chest.getX() + 0.5, chest.getY(), chest.getZ() + 0.5, 1.0);
		}

		@Override
		public void tick() {
			giveUp--;
			if (mob.squaredDistanceTo(Vec3d.ofCenter(chest)) <= 6.25) {
				mob.getNavigation().stop();
				deposit();
				chest = null;
			} else if (mob.getNavigation().isIdle()) {
				walk();
			}
		}

		private void deposit() {
			Inventory target = HopperBlockEntity.getInventoryAt(mob.getWorld(), chest);
			if (target == null) {
				return;
			}
			SimpleInventory inv = mob.inventory;
			for (int i = 0; i < inv.size(); i++) {
				ItemStack stack = inv.getStack(i);
				if (!stack.isEmpty()) {
					inv.setStack(i, HopperBlockEntity.transfer(null, target, stack, null));
				}
			}
			mob.swingHand(Hand.MAIN_HAND);
		}

		@Override
		public void stop() {
			mob.getNavigation().stop();
			chest = null;
		}
	}

	// =====================================================================
	// Dasar semua pekerjaan: cari target -> jalan ke sana -> kerjakan
	// =====================================================================
	public abstract static class WorkGoal extends Goal {
		protected final WorkerEntity mob;
		/** Blok target (dipakai untuk daftar hitam kalau gagal dicapai). */
		protected BlockPos block;
		/** Titik yang harus dijangkau untuk mengerjakan. */
		protected Vec3d reachPoint;
		/** Titik tujuan berjalan. */
		protected Vec3d walkPoint;

		private int scanTimer;
		private int workTimer;
		private int giveUp;
		private boolean done;

		protected WorkGoal(WorkerEntity mob) {
			this.mob = mob;
			this.scanTimer = mob.getRandom().nextInt(40);
			setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		protected abstract boolean find();

		protected abstract boolean valid();

		protected abstract void work();

		protected double reach() {
			return 2.5;
		}

		protected int interval() {
			return 40;
		}

		protected int delay() {
			return 10;
		}

		protected void refresh() {
		}

		@Override
		public boolean canStart() {
			if (mob.getTarget() != null) {
				return false;
			}
			if (--scanTimer > 0) {
				return false;
			}
			scanTimer = interval() + mob.getRandom().nextInt(20);
			return find();
		}

		@Override
		public boolean shouldContinue() {
			return giveUp > 0 && mob.getTarget() == null && valid();
		}

		@Override
		public void start() {
			giveUp = 300;
			workTimer = 0;
			done = false;
			walk();
		}

		private void walk() {
			mob.getNavigation().startMovingTo(walkPoint.x, walkPoint.y, walkPoint.z, 1.0);
		}

		@Override
		public void tick() {
			giveUp--;
			refresh();
			double r = reach();
			if (mob.squaredDistanceTo(reachPoint) <= r * r) {
				mob.getNavigation().stop();
				mob.getLookControl().lookAt(reachPoint);
				if (++workTimer >= delay()) {
					mob.swingHand(Hand.MAIN_HAND);
					work();
					done = true;
					giveUp = 0;
					scanTimer = 10;
				}
			} else if (mob.getNavigation().isIdle()) {
				walk();
			}
		}

		@Override
		public void stop() {
			mob.getNavigation().stop();
			if (!done && giveUp <= 0 && block != null) {
				mob.blacklist(block);
			}
			done = false;
		}
	}

	// =====================================================================
	// PETANI: panen tanaman matang lalu tanam ulang
	// =====================================================================
	public static class FarmGoal extends WorkGoal {
		public FarmGoal(WorkerEntity mob) {
			super(mob);
		}

		@Override
		protected boolean find() {
			World w = mob.getWorld();
			BlockPos origin = mob.getBlockPos();
			BlockPos best = null;
			double bestDist = Double.MAX_VALUE;
			for (BlockPos p : BlockPos.iterate(origin.add(-10, -2, -10), origin.add(10, 2, 10))) {
				BlockState s = w.getBlockState(p);
				if (s.getBlock() instanceof CropBlock crop && crop.isMature(s)
						&& !mob.isBlacklisted(p) && mob.inLeash(p)) {
					double d = p.getSquaredDistance(origin);
					if (d < bestDist) {
						bestDist = d;
						best = p.toImmutable();
					}
				}
			}
			if (best == null) {
				return false;
			}
			block = best;
			reachPoint = Vec3d.ofCenter(best);
			walkPoint = reachPoint;
			return true;
		}

		@Override
		protected boolean valid() {
			BlockState s = mob.getWorld().getBlockState(block);
			return s.getBlock() instanceof CropBlock crop && crop.isMature(s);
		}

		@Override
		protected void work() {
			World w = mob.getWorld();
			BlockState s = w.getBlockState(block);
			if (s.getBlock() instanceof CropBlock crop && crop.isMature(s)) {
				w.breakBlock(block, true, mob);
				w.setBlockState(block, crop.withAge(0), Block.NOTIFY_ALL);
			}
		}
	}

	// =====================================================================
	// PETERNAK: cukur bulu domba, kawinkan ternak (jumlah dibatasi)
	// =====================================================================
	public static class RanchGoal extends WorkGoal {
		private AnimalEntity animal;
		private boolean shear;

		public RanchGoal(WorkerEntity mob) {
			super(mob);
		}

		private static boolean isLivestock(AnimalEntity a) {
			return a instanceof CowEntity || a instanceof SheepEntity
				|| a instanceof PigEntity || a instanceof ChickenEntity;
		}

		@Override
		protected boolean find() {
			List<AnimalEntity> all = mob.getWorld().getEntitiesByClass(AnimalEntity.class,
				mob.getBoundingBox().expand(12, 4, 12),
				a -> a.isAlive() && isLivestock(a) && mob.inLeash(a.getBlockPos()));

			for (AnimalEntity a : all) {
				if (a instanceof SheepEntity sheep && sheep.isShearable() && !mob.isBlacklisted(a.getBlockPos())) {
					return pick(a, true);
				}
			}
			for (AnimalEntity a : all) {
				if (a.isBaby() || a.isInLove() || a.getBreedingAge() != 0 || mob.isBlacklisted(a.getBlockPos())) {
					continue;
				}
				int total = 0;
				int adults = 0;
				for (AnimalEntity o : all) {
					if (o.getType() == a.getType()) {
						total++;
						if (!o.isBaby()) {
							adults++;
						}
					}
				}
				if (total < 10 && adults >= 2) {
					return pick(a, false);
				}
			}
			return false;
		}

		private boolean pick(AnimalEntity a, boolean doShear) {
			animal = a;
			shear = doShear;
			block = a.getBlockPos();
			reachPoint = a.getPos();
			walkPoint = reachPoint;
			return true;
		}

		@Override
		protected void refresh() {
			if (animal != null && animal.isAlive()) {
				reachPoint = animal.getPos();
				walkPoint = reachPoint;
				block = animal.getBlockPos();
			}
		}

		@Override
		protected boolean valid() {
			if (animal == null || !animal.isAlive()) {
				return false;
			}
			if (shear) {
				return animal instanceof SheepEntity sheep && sheep.isShearable();
			}
			return !animal.isInLove();
		}

		@Override
		protected void work() {
			if (animal == null || !animal.isAlive()) {
				return;
			}
			if (shear && animal instanceof SheepEntity sheep) {
				sheep.sheared(SoundCategory.NEUTRAL);
			} else {
				animal.lovePlayer(null);
			}
		}
	}

	// =====================================================================
	// PENAMBANG: cari bijih yang terlihat (ada sisi udara) lalu tambang
	// =====================================================================
	public static class MineGoal extends WorkGoal {
		private static final TagKey<Block> ORES = TagKey.of(RegistryKeys.BLOCK, new Identifier("c", "ores"));

		public MineGoal(WorkerEntity mob) {
			super(mob);
		}

		private static boolean standable(World w, BlockPos n) {
			return w.getBlockState(n).getCollisionShape(w, n).isEmpty()
				&& w.getFluidState(n).isEmpty()
				&& w.getBlockState(n.up()).getCollisionShape(w, n.up()).isEmpty()
				&& w.getBlockState(n.down()).isSolidBlock(w, n.down());
		}

		@Override
		protected int interval() {
			return 60;
		}

		@Override
		protected double reach() {
			return 3.5;
		}

		@Override
		protected boolean find() {
			World w = mob.getWorld();
			BlockPos origin = mob.getBlockPos();
			BlockPos bestOre = null;
			BlockPos bestStand = null;
			double bestDist = Double.MAX_VALUE;
			for (BlockPos p : BlockPos.iterate(origin.add(-12, -6, -12), origin.add(12, 6, 12))) {
				BlockState s = w.getBlockState(p);
				if (!s.isIn(ORES) || mob.isBlacklisted(p) || !mob.inLeash(p)) {
					continue;
				}
				double d = p.getSquaredDistance(origin);
				if (d >= bestDist) {
					continue;
				}
				for (Direction dir : Direction.values()) {
					BlockPos n = p.offset(dir);
					if (standable(w, n)) {
						bestDist = d;
						bestOre = p.toImmutable();
						bestStand = n.toImmutable();
						break;
					}
				}
			}
			if (bestOre == null) {
				return false;
			}
			block = bestOre;
			reachPoint = Vec3d.ofCenter(bestOre);
			walkPoint = Vec3d.ofBottomCenter(bestStand);
			return true;
		}

		@Override
		protected boolean valid() {
			return mob.getWorld().getBlockState(block).isIn(ORES);
		}

		@Override
		protected void work() {
			World w = mob.getWorld();
			if (w.getBlockState(block).isIn(ORES)) {
				w.breakBlock(block, true, mob);
			}
		}
	}

	// =====================================================================
	// Memungut item (hasil panen / tambang / buruan) di sekitar
	// =====================================================================
	public static class LootGoal extends WorkGoal {
		private ItemEntity item;

		public LootGoal(WorkerEntity mob) {
			super(mob);
		}

		@Override
		protected int interval() {
			return 20;
		}

		@Override
		protected double reach() {
			return 1.6;
		}

		@Override
		protected int delay() {
			return 1;
		}

		@Override
		protected boolean find() {
			List<ItemEntity> list = mob.getWorld().getEntitiesByClass(ItemEntity.class,
				mob.getBoundingBox().expand(12, 4, 12),
				i -> i.isAlive() && mob.inventory.canInsert(i.getStack())
					&& mob.inLeash(i.getBlockPos()) && !mob.isBlacklisted(i.getBlockPos()));
			ItemEntity best = null;
			double bestDist = Double.MAX_VALUE;
			for (ItemEntity i : list) {
				double d = mob.squaredDistanceTo(i);
				if (d < bestDist) {
					bestDist = d;
					best = i;
				}
			}
			if (best == null) {
				return false;
			}
			item = best;
			block = best.getBlockPos();
			reachPoint = best.getPos();
			walkPoint = reachPoint;
			return true;
		}

		@Override
		protected void refresh() {
			if (item != null && item.isAlive()) {
				reachPoint = item.getPos();
				walkPoint = reachPoint;
			}
		}

		@Override
		protected boolean valid() {
			return item != null && item.isAlive();
		}

		@Override
		protected void work() {
			if (item != null && item.isAlive()) {
				mob.collect(item);
			}
		}
	}
}
