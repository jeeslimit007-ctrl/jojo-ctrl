package desa;

import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;

public class WorkerRenderer extends BipedEntityRenderer<WorkerEntity, PlayerEntityModel<WorkerEntity>> {
	private final Identifier texture;

	public WorkerRenderer(EntityRendererFactory.Context ctx, Role role) {
		super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
		this.addFeature(new ArmorFeatureRenderer<>(
			this,
			new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
			new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
			ctx.getModelManager()
		));
		this.texture = new Identifier(DesaMod.ID, "textures/entity/" + role.id + ".png");
	}

	@Override
	public Identifier getTexture(WorkerEntity entity) {
		return texture;
	}
}
