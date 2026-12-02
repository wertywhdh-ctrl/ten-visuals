package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * TargetHUD - the card that appears while a living entity is under the crosshair.
 *
 * <p>Shows an avatar tile, the target name, a distance badge and a smooth
 * purple-to-blue HP bar. While the ClickGUI is open the card falls back to demo data,
 * so it can be positioned without hunting for a target first.
 */
public class TargetHUDModule extends AbstractHudModule {

	private final BooleanSetting showHealth =
			register(new BooleanSetting("Health", "Show the health readout", true));
	private final BooleanSetting showDistance =
			register(new BooleanSetting("Distance", "Show the distance badge", true));
	private final BooleanSetting playersOnly =
			register(new BooleanSetting("Players only", "Ignore non-player entities", false));
	private final NumberSetting cardWidth =
			register(new NumberSetting("Width", "Card width in pixels", 132.0D, 100.0D, 220.0D, 2.0D));
	private final BooleanSetting showArmor =
			register(new BooleanSetting("Armor", "Show the target's armour value", true));
	private final BooleanSetting hurtFlash =
			register(new BooleanSetting("Hurt flash", "Flash the card when the target is hit", true));
	private final BooleanSetting showAbsorption =
			register(new BooleanSetting("Absorption", "Show absorption hearts", true));

	/** Smoothed HP ratio so the bar drains instead of snapping. */
	private float displayedHealth = 1.0F;

	public TargetHUDModule() {
		super("TargetHUD", "Health card for the current target", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.CENTER;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		boolean preview = previewing();
		LivingEntity target = TargetTracker.current();

		if (target == null && !preview) {
			displayedHealth = 1.0F;
			return;
		}
		if (target != null && playersOnly.get() && !(target instanceof PlayerEntity)) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float width = cardWidth.getFloat() * scale;
		float height = 36.0F * scale;

		// Demo values while the editor is open and nothing is targeted.
		String name = target != null ? target.getName().getString() : "Target";
		float maxHealth = target != null ? Math.max(1.0F, target.getMaxHealth()) : 20.0F;
		float health = target != null
				? MathHelper.clamp(target.getHealth(), 0.0F, maxHealth)
				: 15.4F;
		float ratio = health / maxHealth;

		displayedHealth += (ratio - displayedHealth) * Math.min(1.0F, 8.0F * Math.max(delta, 0.001F));
		if (Math.abs(ratio - displayedHealth) < 0.002F) {
			displayedHealth = ratio;
		}

		float[] position = layout(width, height);
		float x = position[0];
		float y = position[1];
		float radius = 6.0F * scale;

		HudRenderer.card(context, x, y, width, height, radius, alpha);

		// Hurt flash: a red ring that fades out over the hurt animation.
		if (hurtFlash.get() && target != null && target.hurtTime > 0) {
			float intensity = Math.min(1.0F, target.hurtTime / 8.0F);
			Render2DUtil.roundedOutline(context, x, y, width, height, radius, 1.5F,
					Render2DUtil.setAlpha(0xFFFF4D4D, (int) (210.0F * intensity * alpha)));
		}

		float pad = HudRenderer.pad(scale);
		float avatar = 24.0F * scale;
		float avatarX = x + pad;
		float avatarY = y + (height - avatar) / 2.0F;

		// Avatar tile: the accent gradient stands in for the entity skin, which keeps
		// the card readable before a real head renderer is wired up.
		Render2DUtil.roundedRectHorizontalGradient(context, avatarX, avatarY, avatar, avatar,
				radius * 0.8F,
				HudRenderer.alpha(settings.accentColor(), alpha),
				HudRenderer.alpha(settings.accentTwo(), alpha));
		Render2DUtil.drawTextCenteredIn(context, initials(name), avatarX, avatarY, avatar, avatar,
				0.75F * scale, HudRenderer.alpha(0xFFFFFFFF, alpha));

		float textX = avatarX + avatar + 6.0F * scale;
		float textWidth = x + width - pad - textX;

		// Name row.
		float nameScale = 0.9F * scale;
		String trimmedName = Render2DUtil.trim(name, textWidth / nameScale);
		Render2DUtil.drawText(context, trimmedName, textX, y + 6.0F * scale, nameScale,
				HudRenderer.alpha(settings.getText(), alpha));

		// Distance badge, top right.
		if (showDistance.get()) {
			String badge = distanceBadge(client, target);
			float badgeScale = 0.72F * scale;
			float badgeWidth = Render2DUtil.textWidth(badge) * badgeScale + 8.0F * scale;
			float badgeHeight = 11.0F * scale;
			float badgeX = x + width - pad - badgeWidth;
			float badgeY = y + 5.0F * scale;

			Render2DUtil.roundedRect(context, badgeX, badgeY, badgeWidth, badgeHeight,
					badgeHeight / 2.0F, HudRenderer.alpha(settings.getBorder(), alpha));
			Render2DUtil.drawTextCenteredIn(context, badge, badgeX, badgeY, badgeWidth, badgeHeight,
					badgeScale, HudRenderer.alpha(settings.getAccentTwo(), alpha));
		}

		// HP bar plus its numeric readout.
		float barY = y + height - 11.0F * scale;
		float barWidth = width - pad * 2.0F;
		HudRenderer.hpBar(context, x + pad, barY, barWidth, 4.0F * scale, displayedHealth, alpha);

		if (showHealth.get()) {
			StringBuilder label = new StringBuilder(
					String.format(java.util.Locale.ROOT, "%.1f / %.0f", health, maxHealth));
			if (showAbsorption.get() && target != null && target.getAbsorptionAmount() > 0.0F) {
				label.append(String.format(java.util.Locale.ROOT, " (+%.0f)", target.getAbsorptionAmount()));
			}
			Render2DUtil.drawText(context, label.toString(), textX, barY - 10.0F * scale,
					0.72F * scale, HudRenderer.alpha(settings.getMuted(), alpha));
		}

		// Armour value, right aligned on the same line as the health readout.
		if (showArmor.get() && target != null) {
			Render2DUtil.drawTextRight(context, "ARM " + target.getArmor(), x + width - pad,
					barY - 10.0F * scale, 0.72F * scale,
					HudRenderer.alpha(settings.getAccentTwo(), alpha));
		}
	}

	/** Distance to the target, or a demo value in preview mode. */
	private String distanceBadge(MinecraftClient client, LivingEntity target) {
		if (target == null || client.player == null) {
			return "3.2m";
		}
		return String.format(java.util.Locale.ROOT, "%.1fm", client.player.distanceTo(target));
	}

	/** Up to two initials for the avatar tile. */
	private static String initials(String name) {
		if (name == null || name.isEmpty()) {
			return "?";
		}
		StringBuilder builder = new StringBuilder();
		for (String part : name.split("[^A-Za-z0-9_]")) {
			if (!part.isEmpty()) {
				builder.append(Character.toUpperCase(part.charAt(0)));
			}
			if (builder.length() == 2) {
				break;
			}
		}
		if (builder.length() == 0) {
			return name.substring(0, 1).toUpperCase();
		}
		return builder.toString();
	}
}
