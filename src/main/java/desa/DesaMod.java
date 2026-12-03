package desa;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;

public class DesaMod implements ModInitializer {
	public static final String ID = "desa";
	public static final Map<Role, EntityType<WorkerEntity>> TYPES = new EnumMap<>(Role.class);

	@Override
	public void onInitialize() {
		List<Item> eggs = new ArrayList<>();

		for (Role role : Role.values()) {
			EntityType<WorkerEntity> type = Registry.register(
				Registries.ENTITY_TYPE,
				new Identifier(ID, role.id),
				FabricEntityTypeBuilder.<WorkerEntity>create(SpawnGroup.CREATURE, (t, world) -> new WorkerEntity(t, world, role))
					.dimensions(EntityDimensions.fixed(0.6f, 1.95f))
					.trackRangeChunks(8)
					.build()
			);
			FabricDefaultAttributeRegistry.register(type, WorkerEntity.createAttributes(role));
			TYPES.put(role, type);

			Item egg = Registry.register(
				Registries.ITEM,
				new Identifier(ID, role.id + "_spawn_egg"),
				new SpawnEggItem(type, role.eggBase, role.eggSpots, new FabricItemSettings())
			);
			eggs.add(egg);
		}

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> {
			for (Item egg : eggs) {
				entries.add(egg);
			}
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(
				CommandManager.literal("desa")
					.requires(src -> src.hasPermissionLevel(2))
					.then(CommandManager.literal("warga").executes(ctx -> {
						ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
						spawnVillagers(player.getServerWorld(), player.getBlockPos());
						ctx.getSource().sendFeedback(() -> Text.literal("Warga desa muncul di sekitarmu."), false);
						return 1;
					}))
					.then(CommandManager.literal("kastil").executes(ctx -> {
						ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
						Direction facing = player.getHorizontalFacing();
						BlockPos center = player.getBlockPos().offset(facing, 20);
						CastleBuilder.build(player.getServerWorld(), center, facing);
						ctx.getSource().sendFeedback(() -> Text.literal("Kastil dibangun 20 blok di depanmu, lengkap dengan raja dan penjaga."), false);
						return 1;
					}))
			)
		);
	}

	public static WorkerEntity spawn(ServerWorld world, Role role, BlockPos pos) {
		WorkerEntity entity = TYPES.get(role).create(world);
		if (entity == null) {
			return null;
		}
		entity.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, world.random.nextFloat() * 360.0f, 0.0f);
		entity.initialize(world, world.getLocalDifficulty(pos), SpawnReason.COMMAND, null, null);
		world.spawnEntityAndPassengers(entity);
		return entity;
	}

	private static void spawnVillagers(ServerWorld world, BlockPos around) {
		Role[] roles = {
			Role.FARMER, Role.FARMER,
			Role.RANCHER, Role.RANCHER,
			Role.GUARD, Role.GUARD, Role.GUARD,
			Role.MINER, Role.MINER,
			Role.HUNTER, Role.HUNTER
		};
		for (Role role : roles) {
			int x = around.getX() + world.random.nextInt(13) - 6;
			int z = around.getZ() + world.random.nextInt(13) - 6;
			int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
			spawn(world, role, new BlockPos(x, y, z));
		}
	}
}
