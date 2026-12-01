package dev.tenvisuals.mixin;

import dev.tenvisuals.module.modules.ViewModelModule;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the {@link ViewModelModule} transform to the first person item.
 *
 * <p>Injected at the head of {@code renderFirstPersonItem}, the one method both
 * hands go through. Everything is a no-op while the module is disabled, so the
 * vanilla view model is untouched by default.
 */
@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {

	@Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
	private void tenvisuals$applyViewModel(AbstractClientPlayerEntity player, float tickDelta, float pitch,
										   Hand hand, float swingProgress, ItemStack item,
										   float equipProgress, MatrixStack matrices,
										   VertexConsumerProvider vertexConsumers, int light,
										   CallbackInfo ci) {
		ViewModelModule module = ViewModelModule.instance();
		if (module == null || !module.isEnabled()) {
			return;
		}
		module.applyFirstPersonTransforms(matrices, hand, swingProgress, player);
	}
}