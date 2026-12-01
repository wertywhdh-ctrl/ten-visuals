package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.CooldownTracker;
import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Cooldowns - the list of running cooldowns at the bottom right.
 *
 * <p>Reads {@link CooldownTracker}, which combat and utility modules push into. Until
 * those exist the card shows demo rows while the ClickGUI is open, so the layout can
 * still be arranged.
 */
public class CooldownsModule extends AbstractHudModule {

	/** Name shown in the card header. */
	private static final String TITLE = "Cooldowns";

	/** Demo rows: name, remaining text, progress. */
	private static final Object[][] DEMO = {
			{"Golden Apple", "4.2s", 0.72F},
			{"Ender Pearl", "1.6s", 0.34F},
			{"Wind Charge", "0.4s", 0.10F}
	};

	private final BooleanSetting showBars =
			register(new BooleanSetting("Bars", "Draw the progress bars", true));
	private final BooleanSetting background =
			register(new BooleanSetting("Background", "Draw the card plate", true));

	public CooldownsModule() {
		super("Cooldowns", "Running cooldowns", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.BOTTOM_RIGHT;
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

		List<String[]> rows = new ArrayList<>();
		List<Float> progress = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();

		for (CooldownTracker.Entry entry : CooldownTracker.active()) {
			rows.add(new String[]{entry.name(), entry.remainingText()});
			progress.add(entry.progress());
			colors.add(entry.color());
		}

		boolean demo = rows.isEmpty();
		if (demo) {
			if (!previewing()) {
				return;
			}
			for (Object[] entry : DEMO) {
				rows.add(new String[]{(String) entry[0], (String) entry[1]});
				progress.add((Float) entry[2]);
				colors.add(settings.getAccentTwo());
			}
		}

		float width = 0.0F;
		for (String[] row : rows) {
			float rowWidth = Render2DUtil.textWidth(row[0]) * 0.78F * scale
					+ 22.0F * scale
					+ Render2DUtil.textWidth(row[1]) * 0.78F * scale;
			width = Math.max(width, rowWidth);
		}
		width += HudRenderer.pad(scale) * 2.0F;

		float height = cardHeight(scale, rows.size() + 1 + (showBars.get() ? 1 : 0));
		float[] position = layout(width, height);
		float x = position[0];
		float y = position[1];

		if (background.get()) {
			HudRenderer.card(context, x, y, width, height, radius(), alpha);
		}
		float rowY = HudRenderer.header(context, x, y, width, scale, TITLE, alpha);

		for (int i = 0; i < rows.size(); i++) {
			String[] row = rows.get(i);
			int color = colors.get(i);
			if (showBars.get()) {
				rowY = HudRenderer.barRow(context, x, rowY, width, scale, row[0], row[1], color,
						progress.get(i), alpha);
			} else {
				rowY = HudRenderer.row(context, x, rowY, width, scale, row[0], row[1], color, alpha);
			}
		}
	}
}
