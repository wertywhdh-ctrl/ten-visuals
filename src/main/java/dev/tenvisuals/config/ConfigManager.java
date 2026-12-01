package dev.tenvisuals.config;

import dev.tenvisuals.hud.HudLayout;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.module.Setting;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Tiny line based config store for Ten Visuals.
 *
 * <p>Everything is written as {@code key=value} lines, which keeps the format
 * readable and makes a partial write harmless: unknown keys are ignored on load and
 * missing keys simply keep their default. The file covers the three things that must
 * survive a restart: module on/off states, keybinds, every setting value, and the
 * floating HUD layout.
 *
 * <p>All IO is wrapped defensively - a broken config must never stop the client from
 * starting.
 */
public final class ConfigManager {

	private static final String FILE_NAME = "tenvisuals.txt";

	private ConfigManager() {
	}

	/** Absolute path of the config file inside the Fabric config directory. */
	public static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
	}

	/** Writes the current client state. Returns false when the file could not be written. */
	public static boolean save() {
		List<String> lines = new ArrayList<>();
		lines.add("# Ten Visuals - module states, settings and HUD layout");

		for (Module module : ModuleManager.getInstance().getModules()) {
			lines.add("module." + module.getId() + ".enabled=" + module.isEnabled());
			lines.add("module." + module.getId() + ".keybind=" + module.getKeybind());

			for (Setting<?> setting : module.getSettings()) {
				Object value = setting.getValue();
				if (value == null) {
					continue;
				}
				lines.add("setting." + module.getId() + "." + setting.getName() + "=" + value);
			}
		}

		for (Map.Entry<String, float[]> entry : HudLayout.get().snapshot().entrySet()) {
			lines.add("hud." + entry.getKey() + ".x=" + entry.getValue()[0]);
			lines.add("hud." + entry.getKey() + ".y=" + entry.getValue()[1]);
		}

		try {
			Files.write(file(), lines, StandardCharsets.UTF_8);
			return true;
		} catch (Throwable throwable) {
			return false;
		}
	}

	/** Applies a previously saved file. Returns false when there was nothing to read. */
	public static boolean load() {
		try {
			Path path = file();
			if (!Files.exists(path)) {
				return false;
			}

			for (String raw : Files.readAllLines(path, StandardCharsets.UTF_8)) {
				String line = raw.trim();
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}
				int separator = line.indexOf('=');
				if (separator <= 0) {
					continue;
				}

				String key = line.substring(0, separator).trim();
				String value = line.substring(separator + 1).trim();

				if (key.startsWith("hud.")) {
					applyHud(key, value);
				} else if (key.startsWith("module.")) {
					applyModule(key, value);
				} else if (key.startsWith("setting.")) {
					applySetting(key, value);
				}
			}
			return true;
		} catch (Throwable throwable) {
			return false;
		}
	}

	// ------------------------------------------------------------------
	// Parsing
	// ------------------------------------------------------------------

	private static void applyHud(String key, String value) {
		// hud.<id>.x / hud.<id>.y - the id itself never contains a dot.
		String body = key.substring("hud.".length());
		int lastDot = body.lastIndexOf('.');
		if (lastDot <= 0) {
			return;
		}
		String id = body.substring(0, lastDot);
		String axis = body.substring(lastDot + 1);

		float[] offset = HudLayout.get().snapshot().computeIfAbsent(id, k -> new float[2]);
		try {
			if ("x".equals(axis)) {
				offset[0] = Float.parseFloat(value);
			} else if ("y".equals(axis)) {
				offset[1] = Float.parseFloat(value);
			}
		} catch (NumberFormatException ignored) {
			// Keep the previous offset.
		}
	}

	private static void applyModule(String key, String value) {
		// module.<id>.enabled / module.<id>.keybind
		String body = key.substring("module.".length());
		int lastDot = body.lastIndexOf('.');
		if (lastDot <= 0) {
			return;
		}
		Module module = findModule(body.substring(0, lastDot));
		if (module == null) {
			return;
		}
		String field = body.substring(lastDot + 1);

		try {
			if ("enabled".equals(field)) {
				module.setEnabled(Boolean.parseBoolean(value));
			} else if ("keybind".equals(field)) {
				module.setKeybind(Integer.parseInt(value));
			}
		} catch (NumberFormatException ignored) {
			// Keep the default.
		}
	}

	private static void applySetting(String key, String value) {
		// setting.<id>.<setting> - the setting name may contain spaces but never a dot.
		String body = key.substring("setting.".length());
		int secondDot = body.indexOf('.');
		if (secondDot <= 0) {
			return;
		}
		Module module = findModule(body.substring(0, secondDot));
		if (module == null) {
			return;
		}
		String settingName = body.substring(secondDot + 1);

		for (Setting<?> setting : module.getSettings()) {
			if (!setting.getName().equals(settingName)) {
				continue;
			}
			applyValue(setting, value);
			return;
		}
	}

	/** Finds a module by display name or stable id. */
	private static Module findModule(String key) {
		Module module = ModuleManager.getInstance().byName(key);
		if (module != null) {
			return module;
		}
		// Fall back to a direct id comparison for names the manager cannot compress.
		for (Module candidate : ModuleManager.getInstance().getModules()) {
			if (candidate.getId().equalsIgnoreCase(key)) {
				return candidate;
			}
		}
		return null;
	}

	private static void applyValue(Setting<?> setting, String value) {
		try {
			if (setting instanceof BooleanSetting booleanSetting) {
				booleanSetting.setValue(Boolean.parseBoolean(value));
			} else if (setting instanceof NumberSetting numberSetting) {
				numberSetting.set(Double.parseDouble(value));
			} else if (setting instanceof ColorSetting colorSetting) {
				colorSetting.setValue(parseColor(value));
			}
		} catch (NumberFormatException ignored) {
			// Keep the default.
		}
	}

	private static int parseColor(String value) {
		if (value.startsWith("0x") || value.startsWith("0X")) {
			return (int) Long.parseLong(value.substring(2), 16);
		}
		return Integer.parseInt(value);
	}
}
