package dev.tenvisuals.module;

import dev.tenvisuals.module.modules.ArmorHudModule;
import dev.tenvisuals.module.modules.ArrayListModule;
import dev.tenvisuals.module.modules.BiomeNotificationModule;
import dev.tenvisuals.module.modules.CooldownsModule;
import dev.tenvisuals.module.modules.CoordinatesModule;
import dev.tenvisuals.module.modules.DamageNumbersModule;
import dev.tenvisuals.module.modules.CoordinatesPlusModule;
import dev.tenvisuals.module.modules.ElytraPitchModule;
import dev.tenvisuals.module.modules.CrosshairModule;
import dev.tenvisuals.module.modules.FullbrightModule;
import dev.tenvisuals.module.modules.HitMarkerModule;
import dev.tenvisuals.module.modules.HudEditorModule;
import dev.tenvisuals.module.modules.ItemPhysicsModule;
import dev.tenvisuals.module.modules.ItemSwapModule;
import dev.tenvisuals.module.modules.KeybindsModule;
import dev.tenvisuals.module.modules.ParticlesModule;
import dev.tenvisuals.module.modules.PotionsModule;
import dev.tenvisuals.module.modules.SpeedLinesModule;
import dev.tenvisuals.module.modules.StatsModule;
import dev.tenvisuals.module.modules.TargetEspModule;
import dev.tenvisuals.module.modules.TargetHUDModule;
import dev.tenvisuals.module.modules.TrajectoryModule;
import dev.tenvisuals.module.modules.ThemeModule;
import dev.tenvisuals.module.modules.ViewModelModule;
import dev.tenvisuals.module.modules.WatermarkModule;
import dev.tenvisuals.module.modules.WeatherModule;
import dev.tenvisuals.module.modules.ZoomModule;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Holds every registered Ten Visuals module and drives their per-frame and per-tick
 * callbacks.
 *
 * <p>Modules are grouped by {@link Module.Category} so the three ClickGUI tabs can be
 * rendered without any extra bookkeeping.
 */
public final class ModuleManager {

	private static final ModuleManager INSTANCE = new ModuleManager();

	public static ModuleManager getInstance() {
		return INSTANCE;
	}

	private final List<Module> modules = new ArrayList<>();
	private final Map<Module.Category, List<Module>> byCategory =
			new EnumMap<>(Module.Category.class);

	private ModuleManager() {
	}

	/**
	 * Registers the built in modules and enables the ones that should be on out of the
	 * box, so a fresh install already shows the intended HUD.
	 */
	public void registerDefaults() {
		// Combat / render visuals.
		register(new CrosshairModule());
		register(new HitMarkerModule());
		register(new ArrayListModule());
		register(new FullbrightModule());
		register(new TargetEspModule());
		register(new ViewModelModule());
		register(new ItemPhysicsModule());
		register(new ParticlesModule());
		register(new SpeedLinesModule());
		register(new DamageNumbersModule());
		register(new TrajectoryModule());

		// HUD cards and the HUD editor.
		register(new WatermarkModule());
		register(new TargetHUDModule());
		register(new PotionsModule());
		register(new KeybindsModule());
		register(new CooldownsModule());
		register(new CoordinatesModule());
		register(new CoordinatesPlusModule());
		register(new ArmorHudModule());
		register(new StatsModule());
		register(new ItemSwapModule());
		register(new WeatherModule());
		register(new BiomeNotificationModule());
		register(new ElytraPitchModule());
		register(new HudEditorModule());

		// Utilities.
		register(new ZoomModule());
		register(new ThemeModule());

		// Sensible defaults for a first launch.
		enable(WATERMARK);
		enable(TARGET_HUD);
		enable(HUD_EDITOR);
		enable(CROSSHAIR);
		enable(ARRAY_LIST);
		enable(THEME);
	}

	private static final String WATERMARK = "Watermark";
	private static final String TARGET_HUD = "TargetHUD";
	private static final String HUD_EDITOR = "HUD Editor";
	private static final String CROSSHAIR = "Crosshair";
	private static final String ARRAY_LIST = "ArrayList";
	private static final String THEME = "Theme";

	private void enable(String name) {
		Module module = byName(name);
		if (module != null) {
			module.setEnabled(true);
		}
	}

	public void register(Module module) {
		modules.add(module);
		byCategory.computeIfAbsent(module.getCategory(), k -> new ArrayList<>()).add(module);
	}

	public List<Module> getModules() {
		return Collections.unmodifiableList(modules);
	}

	public List<Module> getModules(Module.Category category) {
		return byCategory.getOrDefault(category, Collections.emptyList());
	}

	/** The first category that has at least one module, or {@code null}. */
	public Module.Category firstPopulatedCategory() {
		for (Module.Category category : Module.Category.values()) {
			if (!getModules(category).isEmpty()) {
				return category;
			}
		}
		return null;
	}

	/** Finds a module by its stable id, ignoring formatting and spaces. */
	public Module byName(String name) {
		if (name == null) {
			return null;
		}
		String needle = compress(name);
		for (Module module : modules) {
			if (compress(module.getName()).equalsIgnoreCase(needle)
					|| module.getId().equalsIgnoreCase(needle)) {
				return module;
			}
		}
		return null;
	}

	/** Removes formatting codes and spaces so names compare reliably. */
	private static String compress(String value) {
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < value.length(); i++) {
			char current = value.charAt(i);
			if (current == '\u00A7') {
				i++;
				continue;
			}
			if (!Character.isWhitespace(current)) {
				builder.append(current);
			}
		}
		return builder.toString();
	}

	/** Called once per client tick. */
	public void onTick() {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onTick();
			}
		}
	}

	/** Called on the rising edge of the attack key, for feedback modules. */
	public void onAttack() {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onAttack();
			}
		}
	}

	/**
	 * Called once per frame from the HUD hook. Animations advance for every module so
	 * disabled ones can fade out, but only enabled ones draw.
	 */
	public void onRender(DrawContext context, float delta) {
		for (Module module : modules) {
			float animation = module.updateAnimation();
			if (module.isEnabled() || animation > 0.001F) {
				module.onRender(context, delta);
			}
		}
	}

	/** Called once per frame from the world render hook, for on-world visuals. */
	public void onWorldRender(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
		for (Module module : modules) {
			if (module.isEnabled()) {
				module.onWorldRender(context);
			}
		}
	}
}
