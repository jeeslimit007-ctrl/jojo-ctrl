package desa;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Membangun kastil batu 33x33 lengkap dengan 4 menara, benteng, aula raja,
 * lalu memunculkan raja dan penjaga kerajaan. Gerbang menghadap ke pemain.
 */
public final class CastleBuilder {
	private CastleBuilder() {
	}

	private static BlockPos at(BlockPos c, Direction d, int x, int y, int z) {
		int wx;
		int wz;
		switch (d) {
			case SOUTH -> { wx = -x; wz = -z; }
			case EAST -> { wx = -z; wz = x; }
			case WEST -> { wx = z; wz = -x; }
			default -> { wx = x; wz = z; }
		}
		return c.add(wx, y, wz);
	}

	private static void set(ServerWorld w, BlockPos c, Direction d, int x, int y, int z, Block b) {
		w.setBlockState(at(c, d, x, y, z), b.getDefaultState(), Block.NOTIFY_LISTENERS);
	}

	private static boolean merlon(int a, int b) {
		return (a + b) % 2 == 0;
	}

	public static void build(ServerWorld w, BlockPos c, Direction d) {
		// 1. bersihkan area dan buat fondasi
		for (int x = -16; x <= 16; x++) {
			for (int z = -16; z <= 16; z++) {
				for (int y = 0; y <= 16; y++) {
					set(w, c, d, x, y, z, Blocks.AIR);
				}
				for (int y = -4; y <= -2; y++) {
					set(w, c, d, x, y, z, Blocks.COBBLESTONE);
				}
				int edge = Math.max(Math.abs(x), Math.abs(z));
				if (edge >= 14) {
					set(w, c, d, x, -1, z, Blocks.STONE_BRICKS);
				} else if (Math.abs(x) <= 5 && Math.abs(z) <= 5) {
					set(w, c, d, x, -1, z, Blocks.SPRUCE_PLANKS);
				} else {
					set(w, c, d, x, -1, z, Blocks.GRASS_BLOCK);
				}
			}
		}

		// 2. tembok keliling + benteng
		for (int x = -14; x <= 14; x++) {
			for (int z = -14; z <= 14; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) == 14) {
					for (int y = 0; y <= 6; y++) {
						set(w, c, d, x, y, z, Blocks.STONE_BRICKS);
					}
					if (merlon(x, z)) {
						set(w, c, d, x, 7, z, Blocks.STONE_BRICKS);
					}
				}
			}
		}

		// gerbang (sisi +z, menghadap pemain)
		for (int x = -2; x <= 2; x++) {
			for (int y = 0; y <= 4; y++) {
				set(w, c, d, x, y, 14, Blocks.AIR);
			}
		}

		// 3. empat menara sudut
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				int cx = 14 * sx;
				int cz = 14 * sz;
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						boolean border = Math.max(Math.abs(dx), Math.abs(dz)) == 2;
						if (border) {
							for (int y = 0; y <= 10; y++) {
								set(w, c, d, cx + dx, y, cz + dz, Blocks.STONE_BRICKS);
							}
							if (merlon(dx, dz)) {
								set(w, c, d, cx + dx, 11, cz + dz, Blocks.STONE_BRICKS);
							}
						} else {
							for (int y = 0; y <= 9; y++) {
								set(w, c, d, cx + dx, y, cz + dz, Blocks.AIR);
							}
							set(w, c, d, cx + dx, 10, cz + dz, Blocks.STONE_BRICKS);
						}
					}
				}
				// pintu menara ke halaman
				set(w, c, d, cx - 2 * sx, 0, cz, Blocks.AIR);
				set(w, c, d, cx - 2 * sx, 1, cz, Blocks.AIR);
			}
		}

		// 4. istana (keep) di tengah
		for (int x = -5; x <= 5; x++) {
			for (int z = -5; z <= 5; z++) {
				boolean border = Math.max(Math.abs(x), Math.abs(z)) == 5;
				if (border) {
					for (int y = 0; y <= 9; y++) {
						set(w, c, d, x, y, z, Blocks.STONE_BRICKS);
					}
					if (merlon(x, z)) {
						set(w, c, d, x, 10, z, Blocks.STONE_BRICKS);
					}
				} else {
					for (int y = 0; y <= 8; y++) {
						set(w, c, d, x, y, z, Blocks.AIR);
					}
					set(w, c, d, x, 9, z, Blocks.STONE_BRICKS);
				}
			}
		}
		// pintu istana
		for (int x = -1; x <= 1; x++) {
			for (int y = 0; y <= 2; y++) {
				set(w, c, d, x, y, 5, Blocks.AIR);
			}
		}
		// jendela
		for (int y = 3; y <= 4; y++) {
			for (int k : new int[] {-3, 0, 3}) {
				set(w, c, d, 5, y, k, Blocks.GLASS_PANE);
				set(w, c, d, -5, y, k, Blocks.GLASS_PANE);
			}
			for (int k : new int[] {-3, 3}) {
				set(w, c, d, k, y, 5, Blocks.GLASS_PANE);
				set(w, c, d, k, y, -5, Blocks.GLASS_PANE);
			}
		}

		// 5. dekorasi aula: karpet merah, singgasana, obor
		for (int z = -3; z <= 4; z++) {
			set(w, c, d, 0, 0, z, Blocks.RED_CARPET);
		}
		set(w, c, d, 0, 0, -4, Blocks.GOLD_BLOCK);
		set(w, c, d, 0, 1, -4, Blocks.GOLD_BLOCK);
		set(w, c, d, 0, 2, -4, Blocks.GOLD_BLOCK);
		set(w, c, d, 4, 0, 4, Blocks.TORCH);
		set(w, c, d, -4, 0, 4, Blocks.TORCH);
		set(w, c, d, 4, 0, -4, Blocks.TORCH);
		set(w, c, d, -4, 0, -4, Blocks.TORCH);

		// obor di halaman
		for (int k : new int[] {-8, -4, 0, 4, 8}) {
			set(w, c, d, 13, 0, k, Blocks.TORCH);
			set(w, c, d, -13, 0, k, Blocks.TORCH);
		}

		// 6. penghuni
		DesaMod.spawn(w, Role.KING, at(c, d, 0, 0, -1));
		int[][] guards = {
			{3, 12}, {-3, 12},      // gerbang
			{2, 7}, {-2, 7},        // pintu istana
			{10, 10}, {-10, 10},    // halaman depan
			{10, -10}, {-10, -10}   // halaman belakang
		};
		for (int[] g : guards) {
			DesaMod.spawn(w, Role.ROYAL_GUARD, at(c, d, g[0], 0, g[1]));
		}
	}
}
