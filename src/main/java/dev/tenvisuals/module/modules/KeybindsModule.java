package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Keybinds - the list of modules that have a key assigned, shown at the top right.
 *
 * <p>Rows are derived from the module registry, so a bind assigned anywhere in the
 * client shows up here automatically. While the ClickGUI is open and nothing is bound
 * yet, demo rows keep the card visible for positioning.
 */
public class KeybindsModule extends AbstractHudModule {

	/** Name shown in the card header. */
	private static final String TITLE = "Keybinds";

	/** Demo rows used while positioning the card. */
	private static final String[][] DEMO = {
			{"Zoom", "V"},
			{"Fullbright", "G"},
			{"Toggle Sprint", "R"}
	};

	private final BooleanSetting showStates =
			register(new BooleanSetting("States", "Highlight enabled modules", true));
	private final BooleanSetting background =
			register(new BooleanSetting("Background", "Draw the card plate", true));

	public KeybindsModule() {
		super("Keybinds", "Modules with an assigned key", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_RIGHT;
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

		List<Module> bound = new ArrayList<>();
		for (Module module : ModuleManager.getInstance().getModules()) {
			if (module.getKeybind() > 0 && !(module instanceof AbstractHudModule)) {
				bound.add(module);
			}
		}

		List<String[]> rows = new ArrayList<>();
		for (Module module : bound) {
			rows.add(new String[]{stripCodes(module.getName()), keyName(module.getKeybind())});
		}

		boolean demo = rows.isEmpty();
		if (demo) {
			if (!previewing()) {
				return;
			}
			rows.addAll(List.of(DEMO));
		}

		float width = measure(rows, scale) + HudRenderer.pad(scale) * 2.0F;
		float height = cardHeight(scale, rows.size() + 1);
		float[] position = layout(width, height);
		float x = position[0];
		float y = position[1];

		if (background.get()) {
			HudRenderer.card(context, x, y, width, height, radius(), alpha);
		}
		float rowY = HudRenderer.header(context, x, y, width, scale, TITLE, alpha);

		for (int i = 0; i < rows.size(); i++) {
			String[] row = rows.get(i);
			boolean enabled = showStates.get() && !demo && bound.get(i).isEnabled();
			rowY = HudRenderer.row(context, x, rowY, width, scale, row[0], row[1],
					enabled ? settings.accentColor() : settings.getMuted(), alpha);
		}
	}

	/** Widest row, so the card hugs its contents. */
	private static float measure(List<String[]> rows, float scale) {
		float width = 0.0F;
		for (String[] row : rows) {
			float rowWidth = Render2DUtil.textWidth(row[0]) * 0.78F * scale
					+ 22.0F * scale
					+ Render2DUtil.textWidth(row[1]) * 0.78F * scale;
			width = Math.max(width, rowWidth);
		}
		return width;
	}

	/** Strips section-sign formatting codes from a display name. */
	private static String stripCodes(String name) {
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < name.length(); i++) {
			char current = name.charAt(i);
			if (current == '\u00A7') {
				i++;
				continue;
			}
			builder.append(current);
		}
		return builder.toString();
	}

	/** Human readable key name from a GLFW key code. */
	private static String keyName(int keyCode) {
		try {
			return InputUtil.fromKeyCode(keyCode, 0).getLocalizedText().getString()
					.toUpperCase(java.util.Locale.ROOT);
		} catch (Throwable throwable) {
			return "?";
		}
	}
}
