package desa;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class DesaClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		for (Role role : Role.values()) {
			EntityRendererRegistry.register(DesaMod.TYPES.get(role), ctx -> new WorkerRenderer(ctx, role));
		}
	}
}
