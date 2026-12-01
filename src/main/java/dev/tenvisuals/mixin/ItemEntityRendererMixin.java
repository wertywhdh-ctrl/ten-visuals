package dev.tenvisuals.mixin;

import dev.tenvisuals.module.modules.ItemPhysicsModule;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the {@link ItemPhysicsModule} transform to dropped items.
 *
 * <p>Injected at the head of {@code ItemEntityRenderer.render}, so it runs for every
 * dropped stack, both in the world and in the inventory preview. A no-op while the
 * module is disabled, which keeps the vanilla look by default.
 */
@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {

	@Inject(method = "render", at = @At("HEAD"))
	private void tenvisuals$itemPhysics(ItemEntityRenderState state, MatrixStack matrices,
										VertexConsumerProvider vertexConsumers, int light,
										CallbackInfo ci) {
		ItemPhysicsModule module = ItemPhysicsModule.instance();
		if (module == null || !module.isEnabled()) {
			return;
		}
		module.applyTransforms(matrices);
	}
}