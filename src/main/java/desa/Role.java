package desa;

public enum Role {
	FARMER("farmer", 0x5AA832, 0xE0C060, 16, true),
	RANCHER("rancher", 0xB04040, 0xE8E0D0, 16, true),
	GUARD("guard", 0x8A8D96, 0x3355AA, 24, false),
	MINER("miner", 0x555555, 0xD9A441, 32, true),
	HUNTER("hunter", 0x2F5D2F, 0x8B5A2B, 40, true),
	KING("king", 0xF2C94C, 0x7A1FA2, 12, false),
	ROYAL_GUARD("royal_guard", 0xC02030, 0xF2C94C, 16, false);

	public final String id;
	public final int eggBase;
	public final int eggSpots;
	/** Jarak maksimal (blok) dari titik rumah. */
	public final int leash;
	/** Bisa memungut item dan menyimpannya ke peti. */
	public final boolean gathers;

	Role(String id, int eggBase, int eggSpots, int leash, boolean gathers) {
		this.id = id;
		this.eggBase = eggBase;
		this.eggSpots = eggSpots;
		this.leash = leash;
		this.gathers = gathers;
	}

	public boolean isGuard() {
		return this == GUARD || this == ROYAL_GUARD;
	}
}
