package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudLayout;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.Module;
import net.minecraft.client.MinecraftClient;

/**
 * Base class for every module that draws a floating card on the HUD.
 *
 * <p>It centralises the three things all of them need:
 * <ul>
 *   <li>{@link #hudAnchor()} / {@link #hudId()} - where the card lives</li>
 *   <li>{@link #layout(float, float)} - resolves the anchor plus the drag offset and
 *       records the hit rectangle used by the HUD editor</li>
 *   <li>{@link #previewing()} - true while the ClickGUI is open, which is when demo
 *       rows are shown so a card can be positioned before its feature exists</li>
 * </ul>
 */
public abstract class AbstractHudModule extends Module {

	protected AbstractHudModule(String name, String description, Category category) {
		super(name, description, category);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.TOP_LEFT;
	}

	/** True while the ClickGUI is drawing the HUD, i.e. the layout editor is open. */
	protected boolean previewing() {
		return HudRenderer.isPreviewing();
	}

	/** Effective card scale, from the HUD editor settings. */
	protected float scale() {
		return HudSettings.get().getScale();
	}

	/** Card corner radius, from the HUD editor settings. */
	protected float radius() {
		return HudSettings.get().getRadius();
	}

	/**
	 * Resolves this card's position for the current frame and records its rectangle.
	 *
	 * @return a two element array holding the top-left corner
	 */
	protected float[] layout(float width, float height) {
		MinecraftClient client = MinecraftClient.getInstance();
		int screenWidth = client.getWindow().getScaledWidth();
		int screenHeight = client.getWindow().getScaledHeight();

		float[] position = HudLayout.get().resolve(hudId(), hudAnchor(), width, height,
				screenWidth, screenHeight);
		HudLayout.get().setBounds(hudId(), position[0], position[1], width, height);
		return position;
	}

	/** Total height of a card made of the header plus {@code rows} data rows. */
	protected float cardHeight(float scale, int rows) {
		return HudRenderer.headerHeight(scale) + HudRenderer.rowHeight(scale) * rows + 5.0F * scale;
	}
}
