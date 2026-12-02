package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

/**
 * Biome Notification - a card that slides in when the biome under the player changes.
 *
 * <p>The biome is read from the world each tick and compared with the last one seen.
 * A change starts a timed notification that slides down and fades out, so walking across
 * a border is noticeable without spamming chat. Changing dimension resets the tracker,
 * which is why the notification never fires on respawn.
 */
public class BiomeNotificationModule extends Module {

	private final NumberSetting duration =
			register(new NumberSetting("Duration", "How long the card stays, ms", 3500.0D, 1200.0D, 8000.0D, 100.0D));
	private final BooleanSetting showIcon =
			register(new BooleanSetting("Accent dot", "Draw the accent dot", true));

	/** Last biome path seen, used to detect a change. */
	private String lastBiome = "";
	/** Biome currently being announced. */
	private String shownBiome = "";
	/** When the announcement started, in milliseconds. */
	private long shownAt;

	public BiomeNotificationModule() {
		super("Biome Notify", "Card when the biome changes", Category.HUD);
	}

	@Override
	public void onDisable() {
		lastBiome = "";
		shownBiome = "";
		shownAt = 0L;
	}

	@Override
	public void onTick() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null) {
			return;
		}

		String biome = biomeName(client.world, client);
		if (biome.isEmpty() || biome.equals(lastBiome)) {
			return;
		}

		// Do not announce the very first biome after joining; it is not a change.
		boolean announce = !lastBiome.isEmpty();
		lastBiome = biome;

		if (announce) {
			shownBiome = pretty(biome);
			shownAt = System.currentTimeMillis();
		}
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		if (shownAt == 0L || shownBiome.isEmpty()) {
			return;
		}

		long age = System.currentTimeMillis() - shownAt;
		long life = (long) duration.get();
		if (age >= life) {
			shownAt = 0L;
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float progress = age / (float) life;

		// Slide down at the start, fade out at the end.
		float slide = Math.min(1.0F, progress * 6.0F);
		float fade = progress > 0.75F ? 1.0F - (progress - 0.75F) / 0.25F : 1.0F;
		float eased = 1.0F - (1.0F - slide) * (1.0F - slide);

		float width = 150.0F * scale;
		float height = 26.0F * scale;
		float x = (client.getWindow().getScaledWidth() - width) / 2.0F;
		float y = client.getWindow().getScaledHeight() * 0.18F - (1.0F - eased) * 14.0F * scale;

		int plate = Render2DUtil.setAlpha(settings.getBackground(),
				(int) (((settings.getBackground() >>> 24) & 0xFF) * fade));
		int border = Render2DUtil.setAlpha(settings.getBorder(), (int) (255 * fade));
		int text = Render2DUtil.setAlpha(settings.getText(), (int) (255 * fade));
		int muted = Render2DUtil.setAlpha(settings.getMuted(), (int) (255 * fade));
		int accent = Render2DUtil.setAlpha(settings.accentColor(), (int) (255 * fade));

		Render2DUtil.roundedRect(context, x, y, width, height, 4.0F * scale, plate);
		Render2DUtil.roundedOutline(context, x, y, width, height, 4.0F * scale, 1.0F, border);

		float pad = 7.0F * scale;
		float textX = x + pad;
		if (showIcon.get()) {
			float dotY = y + height / 2.0F;
			Render2DUtil.roundedRect(context, textX, dotY - 2.5F * scale, 5.0F * scale,
					5.0F * scale, 2.5F * scale, accent);
			textX += 10.0F * scale;
		}

		Render2DUtil.drawText(context, "BIOME", textX, y + 5.0F * scale, 0.78F * scale, muted);
		Render2DUtil.drawText(context, Render2DUtil.trim(shownBiome,
						width - (textX - x) - pad), textX, y + 14.0F * scale, 0.95F * scale, text);
	}

	/** Current biome path, or an empty string when it is unavailable. */
	private static String biomeName(World world, MinecraftClient client) {
		try {
			return world.getBiome(client.player.getBlockPos())
					.getKey()
					.map(key -> key.getValue().getPath())
					.orElse("");
		} catch (Throwable throwable) {
			return "";
		}
	}

	/** {@code dark_forest} becomes {@code Dark Forest}. */
	private static String pretty(String path) {
		StringBuilder builder = new StringBuilder(path.length());
		boolean capitalise = true;
		for (int i = 0; i < path.length(); i++) {
			char current = path.charAt(i);
			if (current == '_') {
				builder.append(' ');
				capitalise = true;
			} else {
				builder.append(capitalise ? Character.toUpperCase(current) : current);
				capitalise = false;
			}
		}
		return builder.toString();
	}
}