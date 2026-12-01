package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;

/**
 * Watermark - the Ten Visuals badge at the top centre of the screen.
 *
 * <p>A compact dark capsule ({@code #14151C}) carrying an accent logo tile, the
 * client name, the ping and the frame rate, with an optional soft shadow.
 */
public class WatermarkModule extends Module {

	/** Brand string shown on the badge. */
	public static final String BRAND = "Ten Visuals";

	private final BooleanSetting showPing =
			register(new BooleanSetting("Ping", "Show the latency to the server", true));
	private final BooleanSetting showFps =
			register(new BooleanSetting("FPS", "Show the current frame rate", true));
	private final BooleanSetting logo =
			register(new BooleanSetting("Logo", "Show the accent logo tile", true));
	private final BooleanSetting shadow =
			register(new BooleanSetting("Shadow", "Draw a soft shadow behind the badge", true));
	private final NumberSetting badgeOpacity =
			register(new NumberSetting("Opacity", "Badge opacity", 1.0D, 0.3D, 1.0D, 0.05D));

	/** Smoothed FPS value so the readout does not flicker. */
	private float smoothFps = 60.0F;

	/** Cached ping, refreshed once per second. */
	private int cachedPing = -1;
	private long lastPingUpdateNanos;

	public WatermarkModule() {
		super("Watermark", "Ten Visuals badge with ping and FPS", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_CENTER;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();

		// Ease the FPS readout towards the real value.
		float fps = client.getCurrentFps();
		smoothFps += (fps - smoothFps) * Math.min(1.0F, 0.15F * Math.max(delta, 0.001F));

		updatePing(client);

		String fpsText = showFps.get() ? Math.round(smoothFps) + " FPS" : null;
		String pingText = showPing.get() && cachedPing >= 0 ? cachedPing + " ms" : null;

		float pad = 6.0F * scale;
		float logoSize = 12.0F * scale;
		float gap = 5.0F * scale;
		float textScale = 0.85F * scale;

		float brandWidth = Render2DUtil.textWidth(BRAND) * textScale;
		float pingWidth = pingText == null ? 0.0F : Render2DUtil.textWidth(pingText) * textScale;
		float fpsWidth = fpsText == null ? 0.0F : Render2DUtil.textWidth(fpsText) * textScale;

		float width = pad * 2.0F + brandWidth;
		if (logo.get()) {
			width += logoSize + gap;
		}
		if (pingText != null) {
			width += gap + pingWidth;
		}
		if (fpsText != null) {
			width += gap + fpsWidth;
		}

		float height = 20.0F * scale;
		float[] position = layout(width, height);
		float x = position[0];
		float y = position[1];
		float radius = 8.0F * scale;

		// The badge keeps its own opacity setting on top of the shared fade.
		float plateAlpha = alpha * badgeOpacity.getFloat();
		if (shadow.get()) {
			Render2DUtil.shadow(context, x, y, width, height, radius, 6, 0.45F * plateAlpha);
		}
		Render2DUtil.roundedRect(context, x, y, width, height, radius,
				HudRenderer.alpha(settings.getBackground(), plateAlpha));
		Render2DUtil.roundedOutline(context, x, y, width, height, radius, 1.0F,
				HudRenderer.alpha(settings.getBorder(), alpha));

		float centerY = y + height / 2.0F;
		float cursor = x + pad;

		if (logo.get()) {
			Render2DUtil.roundedRect(context, cursor, centerY - logoSize / 2.0F, logoSize, logoSize,
					logoSize * 0.32F, HudRenderer.alpha(settings.accentColor(), alpha));
			// Small light bar inside the tile: the logo mark of the reference design.
			Render2DUtil.roundedRect(context, cursor + logoSize * 0.3F, centerY - logoSize * 0.16F,
					logoSize * 0.4F, logoSize * 0.32F, logoSize * 0.16F,
					HudRenderer.alpha(0xFFFFFFFF, alpha));
			cursor += logoSize + gap;
		}

		float textY = centerY - Render2DUtil.fontHeight() * textScale / 2.0F + 1.0F;
		Render2DUtil.drawText(context, BRAND, cursor, textY, textScale,
				HudRenderer.alpha(settings.getText(), alpha));
		cursor += brandWidth;

		if (pingText != null) {
			cursor += gap;
			Render2DUtil.drawText(context, pingText, cursor, textY, textScale,
					HudRenderer.alpha(settings.getAccentTwo(), alpha));
			cursor += pingWidth;
		}

		if (fpsText != null) {
			cursor += gap;
			Render2DUtil.drawText(context, fpsText, cursor, textY, textScale,
					HudRenderer.alpha(settings.getMuted(), alpha));
		}
	}

	/** Resolves the card position and records its rectangle for the HUD editor. */
	private float[] layout(float width, float height) {
		MinecraftClient client = MinecraftClient.getInstance();
		float[] position = dev.tenvisuals.hud.HudLayout.get().resolve(hudId(), hudAnchor(), width, height,
				client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
		dev.tenvisuals.hud.HudLayout.get().setBounds(hudId(), position[0], position[1], width, height);
		return position;
	}

	/** Refreshes the cached ping at most once per second. */
	private void updatePing(MinecraftClient client) {
		if (!showPing.get()) {
			cachedPing = -1;
			return;
		}

		long now = System.nanoTime();
		if (now - lastPingUpdateNanos < 1_000_000_000L && cachedPing >= 0) {
			return;
		}
		lastPingUpdateNanos = now;

		cachedPing = -1;
		if (client.player == null) {
			return;
		}

		ClientPlayNetworkHandler handler = client.getNetworkHandler();
		if (handler == null) {
			return;
		}

		PlayerListEntry entry = handler.getPlayerListEntry(client.player.getUuid());
		if (entry != null) {
			cachedPing = entry.getLatency();
		}
	}

	/** Re-reads the ping on the next frame after a setting change. */
	@Override
	public void onSettingsChanged() {
		lastPingUpdateNanos = 0L;
	}
}
