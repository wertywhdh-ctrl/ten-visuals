package dev.tenvisuals.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;

/**
 * Resolves the entity the player is currently aiming at.
 *
 * <p>The vanilla crosshair ray trace already runs every tick, so reading
 * {@code crosshairTarget} keeps the TargetHUD in sync with what the player sees
 * without any extra ray casting or mixins.
 */
public final class TargetTracker {

	private TargetTracker() {
	}

	/** The living entity under the crosshair, or {@code null}. */
	public static LivingEntity current() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null) {
			return null;
		}
		if (client.crosshairTarget instanceof EntityHitResult hit) {
			if (hit.getEntity() instanceof LivingEntity living && living != client.player) {
				return living;
			}
		}
		return null;
	}
}
