package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Stats - framerate, latency, server tick rate and clicks per second.
 *
 * <p>FPS and ping come straight from the client. The tick rate is measured: the
 * module counts how many client ticks arrive per wall-clock second and windows
 * them into a stable value, which is how a lagging server shows up as a lower
 * number. CPS is fed by {@link #onAttack()}, which the client entrypoint already
 * calls on the rising edge of the attack key.
 */
public class StatsModule extends AbstractHudModule {

	private final BooleanSetting showFps =
			register(new BooleanSetting("FPS", "Show frames per second", true));
	private final BooleanSetting showPing =
			register(new BooleanSetting("Ping", "Show latency in milliseconds", true));
	private final BooleanSetting showTps =
			register(new BooleanSetting("TPS", "Show the measured tick rate", true));
	private final BooleanSetting showCps =
			register(new BooleanSetting("CPS", "Show clicks per second", true));

	/** Start of the current one-second window. */
	private long windowStart = System.nanoTime();
	private int ticksInWindow;
	private int attacksInWindow;

	/** Measured values, kept between windows so the card never flickers. */
	private float tps = 20.0F;
	private float cps;

	public StatsModule() {
		super("Stats", "FPS, ping, TPS and CPS readout", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_RIGHT;
	}

	@Override
	public void onAttack() {
		attacksInWindow++;
	}

	@Override
	public void onTick() {
		ticksInWindow++;

		long now = System.nanoTime();
		long elapsed = now - windowStart;
		if (elapsed < 1_000_000_000L) {
			return;
		}

		float seconds = elapsed / 1_000_000_000.0F;
		tps = Math.max(0.0F, Math.min(20.0F, ticksInWindow / seconds));
		cps = attacksInWindow / seconds;
		ticksInWindow = 0;
		attacksInWindow = 0;
		windowStart = now;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null || client.player == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float textScale = 0.78F * scale;
		float pad = HudRenderer.pad(scale);

		int rows = 0;
		String[] labels = new String[4];
		String[] values = new String[4];
		int[] colours = new int[4];

		float contentWidth = 0.0F;

		if (showFps.get()) {
			int fps = client.getCurrentFps();
			labels[rows] = "FPS";
			values[rows] = String.valueOf(fps);
			colours[rows] = fps >= 120 ? 0xFF3DDC84 : (fps >= 60 ? 0xFFFFC24B : 0xFFFF4D4D);
			rows++;
		}

		if (showPing.get()) {
			int ping = currentPing(client);
			labels[rows] = "Ping";
			values[rows] = ping + " ms";
			colours[rows] = ping < 60 ? 0xFF3DDC84 : (ping < 150 ? 0xFFFFC24B : 0xFFFF4D4D);
			rows++;
		}

		if (showTps.get()) {
			labels[rows] = "TPS";
			values[rows] = String.format(java.util.Locale.ROOT, "%.1f", tps);
			colours[rows] = tps > 19.0F ? 0xFF3DDC84 : (tps > 15.0F ? 0xFFFFC24B : 0xFFFF4D4D);
			rows++;
		}

		if (showCps.get()) {
			labels[rows] = "CPS";
			values[rows] = String.valueOf(Math.round(cps));
			colours[rows] = settings.accentColor();
			rows++;
		}

		if (rows == 0) {
			return;
		}

		for (int i = 0; i < rows; i++) {
			float rowWidth = Render2DUtil.textWidth(labels[i]) + Render2DUtil.textWidth(values[i]);
			contentWidth = Math.max(contentWidth, rowWidth);
		}

		float width = contentWidth * textScale + pad * 2.0F + 40.0F * scale;
		float height = cardHeight(scale, rows);
		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		float y = HudRenderer.header(context, cardX, cardY, width, scale, "Stats", alpha);

		for (int i = 0; i < rows; i++) {
			y = HudRenderer.row(context, cardX, y, width, scale, labels[i], values[i],
					colours[i], alpha);
		}
	}

	/** Latency of the local player, or 0 when it is unknown. */
	private static int currentPing(MinecraftClient client) {
		if (client.getNetworkHandler() == null || client.player == null) {
			return 0;
		}
		var entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
		return entry == null ? 0 : entry.getLatency();
	}
}