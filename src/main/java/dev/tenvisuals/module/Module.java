package dev.tenvisuals.module;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudElement;
import dev.tenvisuals.render.Bounds;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class for every Ten Visuals module.
 *
 * <p>A module owns its enabled state, a display name, the {@link Category} tab it
 * belongs to and an optional list of {@link Setting settings} shown in the module's
 * settings modal. When {@link #isEnabled()} is true the client calls
 * {@link #onRender(DrawContext, float)} every frame from the HUD hook and
 * {@link #onTick()} once per client tick.
 *
 * <p>{@link #getId()} is the stable, un-styled name used as the config key and as
 * the {@link HudElement#hudId()} of floating cards; {@link #getName()} is what the GUI
 * draws, and may contain Minecraft formatting codes.
 *
 * <p>Settings are registered through {@link #register(Setting)}: besides storing them
 * for the GUI, that also wires the change callback to {@link #onSettingsChanged()},
 * which is what makes a ClickGUI edit take effect on the very next frame.
 */
public abstract class Module implements HudElement {

	private final String id;
	private final String name;
	private final String description;
	private final Category category;

	private boolean enabled;
	private int keybind = -1;

	private final List<Setting<?>> settings = new ArrayList<>();

	/** Card rectangle painted by the ClickGUI, used for hit testing. */
	private final Bounds rowBounds = new Bounds();

	/** Smooth 0..1 value used to animate the module fading in and out. */
	private float animation;
	private long lastAnimationNanos;

	/** Smooth 0..1 value used to animate the card hover highlight. */
	private float hoverAnimation;
	private long lastHoverNanos;

	protected Module(String name, String description, Category category) {
		this(idFrom(name), name, description, category);
	}

	protected Module(String id, String name, String description, Category category) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
	}

	/** Strips formatting codes and spaces so a display name can act as a config key. */
	private static String idFrom(String name) {
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < name.length(); i++) {
			char current = name.charAt(i);
			if (current == '\u00A7') {
				// Skip the formatting code character itself and its parameter.
				i++;
				continue;
			}
			if (Character.isLetterOrDigit(current)) {
				builder.append(current);
			}
		}
		return builder.toString();
	}

	// ------------------------------------------------------------------
	// HUD contract
	// ------------------------------------------------------------------

	@Override
	public String hudId() {
		return id;
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_LEFT;
	}

	// ------------------------------------------------------------------
	// Lifecycle
	// ------------------------------------------------------------------

	/** Called every frame while the module is enabled, or while it fades out. */
	public void onRender(DrawContext context, float delta) {
	}

	/**
	 * Called once per frame during the world pass, for visuals that live in world
	 * space rather than on the HUD. The matrix stack is already in camera space, so
	 * implementations translate by {@code -camera.getPos()} before emitting vertices.
	 */
	public void onWorldRender(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
	}

	/** Called once per client tick while the module is enabled. */
	public void onTick() {
	}

	/** Called on the rising edge of the attack key. */
	public void onAttack() {
	}

	/** Called when the module is switched on. */
	public void onEnable() {
	}

	/** Called when the module is switched off. */
	public void onDisable() {
	}

	/** Called whenever one of this module's settings changes. */
	public void onSettingsChanged() {
	}

	// ------------------------------------------------------------------
	// State
	// ------------------------------------------------------------------

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		if (this.enabled == enabled) {
			return;
		}
		this.enabled = enabled;
		if (enabled) {
			onEnable();
		} else {
			onDisable();
		}
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	/** Advances the fade animation, also used as the toggle knob position. */
	public float updateAnimation() {
		long now = System.nanoTime();
		float target = enabled ? 1.0F : 0.0F;

		if (lastAnimationNanos == 0L) {
			lastAnimationNanos = now;
			animation = target;
			return animation;
		}

		float delta = Math.min((now - lastAnimationNanos) / 1_000_000_000.0F, 0.1F);
		lastAnimationNanos = now;

		animation = approach(animation, target, 14.0F, delta);
		if (Math.abs(target - animation) < 0.001F) {
			animation = target;
		}
		return animation;
	}

	public float getAnimation() {
		return animation;
	}

	/** Advances the hover animation for this module's ClickGUI card. */
	public float updateHover(boolean hovered) {
		long now = System.nanoTime();
		float target = hovered ? 1.0F : 0.0F;

		if (lastHoverNanos == 0L) {
			lastHoverNanos = now;
			hoverAnimation = target;
			return hoverAnimation;
		}

		float delta = Math.min((now - lastHoverNanos) / 1_000_000_000.0F, 0.1F);
		lastHoverNanos = now;

		hoverAnimation = approach(hoverAnimation, target, 16.0F, delta);
		if (Math.abs(target - hoverAnimation) < 0.002F) {
			hoverAnimation = target;
		}
		return hoverAnimation;
	}

	public float getHoverAnimation() {
		return hoverAnimation;
	}

	/** Frame-rate independent exponential approach towards {@code target}. */
	private static float approach(float current, float target, float speed, float delta) {
		return current + (target - current) * Math.min(1.0F, speed * delta);
	}

	// ------------------------------------------------------------------
	// Settings
	// ------------------------------------------------------------------

	/** Registers a setting so it shows up in the ClickGUI, wiring its change callback. */
	protected <T extends Setting<?>> T register(T setting) {
		settings.add(setting);
		setting.onChange(value -> onSettingsChanged());
		return setting;
	}

	public List<Setting<?>> getSettings() {
		return settings;
	}

	public boolean hasSettings() {
		return !settings.isEmpty();
	}

	// ------------------------------------------------------------------
	// Metadata
	// ------------------------------------------------------------------

	/** Stable config key, without formatting codes. */
	public String getId() {
		return id;
	}

	/** Display name, possibly containing formatting codes. */
	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public Category getCategory() {
		return category;
	}

	public int getKeybind() {
		return keybind;
	}

	public void setKeybind(int keybind) {
		this.keybind = keybind;
	}

	/** Card rectangle, refreshed by the ClickGUI every frame. */
	public Bounds getRowBounds() {
		return rowBounds;
	}

	/** Module categories, shown as the three tabs of the ClickGUI header. */
	public enum Category {
		VISUALS("Visuals"),
		HUD("HUD"),
		UTILITIES("Utilities");

		private final String displayName;

		Category(String displayName) {
			this.displayName = displayName;
		}

		public String getDisplayName() {
			return displayName;
		}
	}
}
