package dev.tenvisuals.gui;

import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.module.Setting;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.theme.ThemeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Ten Visuals ClickGUI - dark, dense, animated menu.
 *
 * <h2>Design rules</h2>
 * Everything is painted with the client's own primitives from {@link Render2DUtil}:
 * rounded rectangles for the window, panels and rows, rounded outlines for borders and
 * hover rings, and horizontal gradients for the colour pickers. No vanilla rectangle,
 * widget or texture is used anywhere.
 *
 * <h2>Layout</h2>
 * <pre>
 *  +----------------------------------------------------+
 *  | title                                       [ x ]  |  header, drag handle
 *  +---------+---------------------------+--------------+
 *  | tabs    | module list (scrollable)  | settings     |
 *  | Visuals |  [x] Module      (switch)|  widget      |
 *  | HUD     |  [ ] Module              |  widget      |
 *  | Utils   |                           |              |
 *  +---------+---------------------------+--------------+
 * </pre>
 *
 * <h2>Animation</h2>
 * Opening runs a 0..1 ease that scales and fades the whole window; every row keeps its
 * own hover animation from {@link Module#updateHover(boolean)}, and the settings panel
 * slides in on its own timeline, so nothing snaps.
 *
 * <h2>Custom font</h2>
 * All text goes through {@link #text}, {@link #textWidth} and {@link #fontHeight}.
 * Replace the body of those three methods with your own font renderer and the whole
 * menu follows.
 */
public class ClickMenuScreen extends Screen {

	// ------------------------------------------------------------------
	// Palette
	// ------------------------------------------------------------------

	/** Window background: graphite, almost opaque. */
	private static final int WINDOW = 0xF5141418;
	/** Panel background. */
	private static final int PANEL = 0xFF1C1C22;
	/** Slightly lighter panel for hovered rows. */
	private static final int PANEL_HOVER = 0xFF23232B;
	/** Row separator / subtle border. */
	private static final int BORDER = 0xFF2A2A33;
	/** Primary text. */
	private static final int TEXT = 0xFFFFFFFF;
	/** Secondary text. */
	private static final int MUTED = 0xFFA0A0AA;
	/** Fallback accent when the theme is unavailable. */
	private static final int ACCENT_FALLBACK = 0xFF8A2BE2;

	// ------------------------------------------------------------------
	// Metrics
	// ------------------------------------------------------------------

	private static final float WINDOW_WIDTH = 470.0F;
	private static final float WINDOW_HEIGHT = 292.0F;
	private static final float HEADER_HEIGHT = 34.0F;
	private static final float TABS_WIDTH = 96.0F;
	private static final float SETTINGS_WIDTH = 158.0F;
	private static final float ROW_HEIGHT = 24.0F;
	private static final float CORNER = 7.0F;
	private static final float PAD = 7.0F;

	// ------------------------------------------------------------------
	// State
	// ------------------------------------------------------------------

	/** Window top-left, changed by dragging the header. */
	private float windowX = Float.NaN;
	private float windowY = Float.NaN;

	/** Currently opened category tab. */
	private int tabIndex;

	/** Module whose settings are shown, or {@code null}. */
	private Module selected;

	/** Settings panel slide, 0 = hidden, 1 = fully open. */
	private float settingsAnimation;

	/** Scroll offset of the module list, smoothed towards {@link #scrollTarget}. */
	private float scroll;
	private float scrollTarget;

	/** Opening animation, 0..1. */
	private float openAnimation;

	/** Dragging state. */
	private boolean draggingWindow;
	private float dragOffsetX;
	private float dragOffsetY;

	/** Widget currently being dragged: a number setting or a colour channel. */
	private NumberSetting draggingNumber;
	private ColorSetting draggingColor;
	private int draggingChannel = -1;

	/** Last frame time, used for frame-rate independent animation. */
	private long lastFrameNanos;

	public ClickMenuScreen() {
		super(Text.literal("Ten Visuals"));
	}

	// ------------------------------------------------------------------
	// Screen contract
	// ------------------------------------------------------------------

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		float dt = tickDelta();

		// Opening animation: ease out so the window settles instead of snapping.
		openAnimation = approach(openAnimation, 1.0F, 11.0F, dt);
		float open = easeOut(openAnimation);
		if (open <= 0.01F) {
			return;
		}

		ensurePosition();
		float[] window = windowBounds();
		float x = window[0];
		float y = window[1];
		float w = window[2];
		float h = window[3];

		// Scale around the window centre while opening.
		context.getMatrices().push();
		context.getMatrices().translate(x + w / 2.0F, y + h / 2.0F, 0.0F);
		context.getMatrices().scale(0.94F + 0.06F * open, 0.94F + 0.06F * open, 1.0F);
		context.getMatrices().translate(-(x + w / 2.0F), -(y + h / 2.0F), 0.0F);

		renderWindow(context, x, y, w, h, open);
		renderHeader(context, x, y, w, mouseX, mouseY);

		Module.Category category = currentCategory();
		renderTabs(context, x, y, mouseX, mouseY);

		Module hovered = renderModules(context, x, y, w, h, category, mouseX, mouseY);
		renderSettings(context, x, y, w, h, hovered, mouseX, mouseY, dt);

		context.getMatrices().pop();
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		ensurePosition();
		float[] window = windowBounds();
		float x = window[0];
		float y = window[1];
		float w = window[2];
		float h = window[3];

		if (!inside(mouseX, mouseY, x, y, w, h)) {
			// Clicking outside closes the menu, like a real overlay.
			closeMenu();
			return true;
		}

		// Close button.
		if (inside(mouseX, mouseY, x + w - HEADER_HEIGHT, y, HEADER_HEIGHT, HEADER_HEIGHT)) {
			closeMenu();
			return true;
		}

		// Header drag.
		if (mouseY < y + HEADER_HEIGHT) {
			draggingWindow = true;
			dragOffsetX = (float) mouseX - x;
			dragOffsetY = (float) mouseY - y;
			return true;
		}

		// Category tabs.
		int tabs = categories().size();
		for (int i = 0; i < tabs; i++) {
			float[] rect = tabRect(i, x, y);
			if (inside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3])) {
				tabIndex = i;
				scrollTarget = 0.0F;
				selected = null;
				return true;
			}
		}

		// Module rows.
		List<Module> modules = modulesOf(currentCategory());
		for (int i = 0; i < modules.size(); i++) {
			float[] rect = moduleRect(i, x, y, modules.size());
			if (rect[3] <= 0.0F || !inside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3])) {
				continue;
			}
			Module module = modules.get(i);
			if (button == 1) {
				// Right click opens the settings panel.
				selected = selected == module ? null : module;
				settingsAnimation = 0.0F;
			} else {
				module.toggle();
			}
			return true;
		}

		// Settings widgets.
		if (selected != null) {
			if (clickSettings(mouseX, mouseY, x, y, w, h, button)) {
				return true;
			}
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		draggingWindow = false;
		draggingNumber = null;
		draggingColor = null;
		draggingChannel = -1;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		if (draggingWindow) {
			float[] window = windowBounds();
			windowX = (float) mouseX - dragOffsetX;
			windowY = (float) mouseY - dragOffsetY;
			clampToScreen(window[2], window[3]);
			return true;
		}

		if (draggingNumber != null) {
			float[] track = draggingNumber.getTrackBounds();
			if (track.width > 0.0F) {
				double ratio = (mouseX - track.x) / track.width;
				draggingNumber.setFromRatio(ratio);
			}
			return true;
		}

		if (draggingColor != null) {
			applyColorDrag(mouseX);
			return true;
		}

		return super.mouseDragged(mouseX, mouseY, button, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		ensurePosition();
		float[] window = windowBounds();

		// Scrolling anywhere over the module column moves the list.
		float listX = window[0] + TABS_WIDTH;
		if (inside(mouseX, mouseY, listX, window[1] + HEADER_HEIGHT, window[2] - TABS_WIDTH, window[3] - HEADER_HEIGHT)) {
			scrollTarget -= (float) verticalAmount * ROW_HEIGHT * 1.5F;
			scrollTarget = clamp(scrollTarget, -maxScroll(), 0.0F);
			return true;
		}

		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			closeMenu();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	/** Plays the opening animation, then leaves the screen. */
	private void closeMenu() {
		openAnimation = 0.0F;
		if (client != null) {
			client.setScreen(null);
		}
	}

	// ------------------------------------------------------------------
	// Window
	// ------------------------------------------------------------------

	/** Places the window in the centre of the screen on the first frame. */
	private void ensurePosition() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}
		float screenWidth = client.getWindow().getScaledWidth();
		float screenHeight = client.getWindow().getScaledHeight();
		if (Float.isNaN(windowX)) {
			windowX = (screenWidth - WINDOW_WIDTH) / 2.0F;
			windowY = (screenHeight - WINDOW_HEIGHT) / 2.0F;
		}
		clampToScreen(WINDOW_WIDTH, WINDOW_HEIGHT);
	}

	private void clampToScreen(float w, float h) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null) {
			return;
		}
		float screenWidth = client.getWindow().getScaledWidth();
		float screenHeight = client.getWindow().getScaledHeight();
		windowX = clamp(windowX, 0.0F, Math.max(0.0F, screenWidth - w));
		windowY = clamp(windowY, 0.0F, Math.max(0.0F, screenHeight - h));
	}

	private float[] windowBounds() {
		return new float[]{windowX, windowY, WINDOW_WIDTH, WINDOW_HEIGHT};
	}

	/** Window plate: soft glow, graphite body, hairline border. */
	private void renderWindow(DrawContext context, float x, float y, float w, float h, float open) {
		Render2DUtil.glow(context, x, y, w, h, CORNER, accent(), 10, 0.32F * open);
		Render2DUtil.roundedRect(context, x, y, w, h, CORNER, withAlpha(WINDOW, 0.97F * open));
		Render2DUtil.roundedOutline(context, x, y, w, h, CORNER, 1.0F, withAlpha(BORDER, open));
	}

	private void renderHeader(DrawContext context, float x, float y, float w, int mouseX, int mouseY) {
		// Title with an accent dot, then a thin separator.
		float dotY = y + HEADER_HEIGHT / 2.0F;
		Render2DUtil.roundedRect(context, x + PAD + 2.0F, dotY - 2.5F, 5.0F, 5.0F, 2.5F, accent());
		text(context, "TEN VISUALS", x + PAD + 12.0F, dotY - fontHeight() / 2.0F + 1.0F, 1.0F, TEXT);

		// Close button.
		float closeX = x + w - HEADER_HEIGHT;
		boolean hovered = inside(mouseX, mouseY, closeX, y, HEADER_HEIGHT, HEADER_HEIGHT);
		if (hovered) {
			Render2DUtil.roundedRect(context, closeX + 4.0F, y + 4.0F, HEADER_HEIGHT - 8.0F,
					HEADER_HEIGHT - 8.0F, 4.0F, PANEL_HOVER);
		}
		Render2DUtil.drawTextCenteredIn(context, "x", closeX + 4.0F, y + 4.0F,
				HEADER_HEIGHT - 8.0F, HEADER_HEIGHT - 8.0F, 1.0F, hovered ? TEXT : MUTED);

		Render2DUtil.roundedRect(context, x + PAD, y + HEADER_HEIGHT - 1.0F,
				w - PAD * 2.0F, 1.0F, 0.5F, BORDER);
	}

	// ------------------------------------------------------------------
	// Tabs
	// ------------------------------------------------------------------

	private List<Module.Category> categories() {
		List<Module.Category> result = new ArrayList<>();
		for (Module.Category category : Module.Category.values()) {
			if (!ModuleManager.getInstance().getModules(category).isEmpty()) {
				result.add(category);
			}
		}
		return result;
	}

	private Module.Category currentCategory() {
		List<Module.Category> all = categories();
		if (all.isEmpty()) {
			return Module.Category.VISUALS;
		}
		tabIndex = Math.min(tabIndex, all.size() - 1);
		return all.get(tabIndex);
	}

	private float[] tabRect(int index, float x, float y) {
		return new float[]{x + PAD, y + HEADER_HEIGHT + PAD + index * (ROW_HEIGHT + 3.0F),
				TABS_WIDTH - PAD * 2.0F, ROW_HEIGHT};
	}

	private void renderTabs(DrawContext context, float x, float y, int mouseX, int mouseY) {
		List<Module.Category> all = categories();
		Render2DUtil.roundedRect(context, x + PAD, y + HEADER_HEIGHT + PAD,
				TABS_WIDTH - PAD * 2.0F, WINDOW_HEIGHT - HEADER_HEIGHT - PAD * 2.0F, 5.0F, PANEL);

		for (int i = 0; i < all.size(); i++) {
			float[] rect = tabRect(i, x, y);
			boolean active = i == tabIndex;
			boolean hovered = inside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3]);

			if (active) {
				Render2DUtil.roundedRect(context, rect[0], rect[1], rect[2], rect[3], 4.0F,
						withAlpha(accent(), 0.22F));
				Render2DUtil.roundedRect(context, rect[0], rect[1] + 4.0F, 2.0F, rect[3] - 8.0F, 1.0F, accent());
			} else if (hovered) {
				Render2DUtil.roundedRect(context, rect[0], rect[1], rect[2], rect[3], 4.0F, PANEL_HOVER);
			}

			int color = active ? TEXT : (hovered ? 0xFFD8D8E0 : MUTED);
			Render2DUtil.drawTextCenteredIn(context, all.get(i).getDisplayName(), rect[0], rect[1],
					rect[2], rect[3], 0.9F, color);
		}
	}

	// ------------------------------------------------------------------
	// Module list
	// ------------------------------------------------------------------

	private List<Module> modulesOf(Module.Category category) {
		return ModuleManager.getInstance().getModules(category);
	}

	private float listTop(float y) {
		return y + HEADER_HEIGHT + PAD;
	}

	private float listHeight() {
		return WINDOW_HEIGHT - HEADER_HEIGHT - PAD * 2.0F;
	}

	private float maxScroll() {
		List<Module> modules = modulesOf(currentCategory());
		float content = modules.size() * (ROW_HEIGHT + 3.0F) - 3.0F;
		return Math.max(0.0F, content - listHeight());
	}

	private float[] moduleRect(int index, float x, float y, int total) {
		float left = x + TABS_WIDTH;
		float top = listTop(y) + index * (ROW_HEIGHT + 3.0F) + scroll;
		float width = WINDOW_WIDTH - TABS_WIDTH - PAD;

		// Clip against the list viewport.
		float viewTop = listTop(y);
		float viewBottom = viewTop + listHeight();
		float visibleTop = Math.max(top, viewTop);
		float visibleBottom = Math.min(top + ROW_HEIGHT, viewBottom);
		float height = Math.max(0.0F, visibleBottom - visibleTop);
		return new float[]{left + PAD, visibleTop, width - PAD * 2.0F, height};
	}

	/**
	 * Draws the module rows and returns the row under the cursor, so the settings panel
	 * can preview it. Rows that fall outside the viewport are skipped.
	 */
	private Module renderModules(DrawContext context, float x, float y, float w, float h,
								 Module.Category category, int mouseX, int mouseY) {
		List<Module> modules = modulesOf(category);
		scroll = approach(scroll, scrollTarget, 14.0F, tickDelta());

		float left = x + TABS_WIDTH;
		float top = listTop(y);
		float listW = WINDOW_WIDTH - TABS_WIDTH - PAD;
		float listH = listHeight();

		Render2DUtil.roundedRect(context, left + PAD, top, listW - PAD * 2.0F, listH, 5.0F, PANEL);

		Module hovered = null;

		for (int i = 0; i < modules.size(); i++) {
			Module module = modules.get(i);
			float rowY = top + i * (ROW_HEIGHT + 3.0F) + scroll;

			// Skip rows fully outside the viewport.
			if (rowY + ROW_HEIGHT < top || rowY > top + listH) {
				module.updateHover(false);
				continue;
			}

			boolean rowHovered = inside(mouseX, mouseY, left + PAD, Math.max(rowY, top),
					listW - PAD * 2.0F, Math.min(ROW_HEIGHT, top + listH - Math.max(rowY, top)));
			if (rowHovered) {
				hovered = module;
			}

			float hover = module.updateHover(rowHovered);
			float enabled = module.updateAnimation();

			// Row plate.
			int plate = rowHovered ? PANEL_HOVER : 0;
			if (selected == module) {
				plate = withAlpha(accent(), 0.16F);
			} else if (plate == 0) {
				plate = withAlpha(PANEL_HOVER, hover * 0.7F);
			}

			float drawY = Math.max(rowY, top);
			float drawH = Math.min(ROW_HEIGHT, top + listH - drawY);
			if (drawH <= 1.0F) {
				continue;
			}

			Render2DUtil.roundedRect(context, left + PAD + 2.0F, drawY, listW - PAD * 2.0F - 4.0F,
					drawH, 4.0F, plate);

			// Accent bar on enabled modules.
			if (enabled > 0.01F) {
				Render2DUtil.roundedRect(context, left + PAD + 2.0F, drawY + 5.0F,
						2.0F, Math.max(0.0F, drawH - 10.0F), 1.0F, withAlpha(accent(), enabled));
			}

			// Name and description.
			float textY = drawY + (drawH - fontHeight() * 0.92F) / 2.0F + 1.0F;
			int nameColor = enabled > 0.5F ? TEXT : (rowHovered ? 0xFFEDEDF3 : MUTED);
			text(context, module.getName(), left + PAD + 9.0F, textY, 0.92F, nameColor);

			// Toggle switch on the right.
			renderSwitch(context, left + listW - PAD - 26.0F, drawY + (drawH - 11.0F) / 2.0F,
					enabled);
		}

		// Scrollbar.
		renderScrollbar(context, left + listW - PAD - 3.0F, top, listH);

		return hovered;
	}

	/** Pill switch, animated by the module's own enable animation. */
	private void renderSwitch(DrawContext context, float x, float y, float progress) {
		float width = 22.0F;
		float height = 10.0F;

		int track = Render2DUtil.lerpColor(BORDER, accent(), progress);
		Render2DUtil.roundedRect(context, x, y, width, height, height / 2.0F, track);

		float knob = 3.5F;
		float travel = width - knob * 2.0F - 3.0F;
		float knobX = x + 1.5F + travel * progress;
		Render2DUtil.roundedRect(context, knobX, y + 1.5F, knob * 2.0F, height - 3.0F,
				(height - 3.0F) / 2.0F, progress > 0.5F ? 0xFFFFFFFF : 0xFF8B8B96);
	}

	private void renderScrollbar(DrawContext context, float x, float y, float height) {
		float content = maxScroll() + listHeight();
		if (content <= listHeight() + 0.5F) {
			return;
		}
		float track = height - 8.0F;
		float thumb = Math.max(18.0F, track * (listHeight() / content));
		float progress = maxScroll() <= 0.0F ? 0.0F : (-scroll / maxScroll());
		float thumbY = y + 4.0F + (track - thumb) * clamp(progress, 0.0F, 1.0F);

		Render2DUtil.roundedRect(context, x, y + 4.0F, 2.0F, track, 1.0F, withAlpha(BORDER, 0.8F));
		Render2DUtil.roundedRect(context, x, thumbY, 2.0F, thumb, 1.0F, withAlpha(accent(), 0.85F));
	}

	// ------------------------------------------------------------------
	// Settings panel
	// ------------------------------------------------------------------

	private void renderSettings(DrawContext context, float x, float y, float w, float h,
								Module hovered, int mouseX, int mouseY, float dt) {
		Module target = selected;
		settingsAnimation = approach(settingsAnimation, target == null ? 0.0F : 1.0F, 13.0F, dt);
		if (settingsAnimation <= 0.01F) {
			return;
		}

		float panelW = SETTINGS_WIDTH * easeOut(settingsAnimation);
		float panelX = x + w - panelW - PAD;
		float panelY = y + HEADER_HEIGHT + PAD;
		float panelH = h - HEADER_HEIGHT - PAD * 2.0F;

		Render2DUtil.roundedRect(context, panelX, panelY, panelW, panelH, 5.0F, PANEL);
		Render2DUtil.roundedRect(context, panelX, panelY + 4.0F, 2.0F, panelH - 8.0F, 1.0F, accent());

		if (target == null) {
			return;
		}

		// Header: module name plus its description in muted text.
		float textX = panelX + 9.0F;
		text(context, target.getName(), textX, panelY + 7.0F, 0.95F, TEXT);
		Render2DUtil.drawText(context, Render2DUtil.trim(target.getDescription(), panelW - 16.0F),
				textX, panelY + 19.0F, 0.8F, MUTED);

		float cursorY = panelY + 32.0F;

		for (Setting<?> setting : target.getSettings()) {
			float rowHeight = setting instanceof NumberSetting ? 30.0F
					: setting instanceof ColorSetting ? 20.0F : 20.0F;

			if (cursorY + rowHeight > panelY + panelH) {
				break;
			}
			cursorY = renderSetting(context, setting, textX, cursorY, panelW - 16.0F, rowHeight,
					mouseX, mouseY) + 3.0F;
		}
	}

	/** Draws one setting widget and returns the y coordinate after it. */
	private float renderSetting(DrawContext context, Setting<?> setting, float x, float y,
								float width, float height, int mouseX, int mouseY) {
		if (setting instanceof BooleanSetting bool) {
			boolean hovered = inside(mouseX, mouseY, x, y, width, height);
			text(context, setting.getName(), x, y + (height - fontHeight() * 0.9F) / 2.0F + 1.0F,
					0.9F, hovered ? TEXT : MUTED);
			renderSwitch(context, x + width - 22.0F, y + (height - 10.0F) / 2.0F, bool.updateKnob());
			return y + height;
		}

		if (setting instanceof NumberSetting number) {
			text(context, setting.getName(), x, y + 1.0F, 0.9F, MUTED);
			Render2DUtil.drawTextRight(context, number.getDisplayValue(), x + width, y + 1.0F,
					0.9F, TEXT);

			float trackY = y + 14.0F;
			float trackH = 5.0F;
			float fill = number.updateFill();

			Render2DUtil.roundedRect(context, x, trackY, width, trackH, trackH / 2.0F, BORDER);
			Render2DUtil.roundedRectHorizontalGradient(context, x, trackY, width * fill, trackH,
					trackH / 2.0F, accent(), accentTwo());
			Render2DUtil.roundedRect(context, x + width * fill - 3.0F, trackY - 1.5F,
					6.0F, trackH + 3.0F, 3.0F, 0xFFFFFFFF);

			number.setTrackBounds(x, trackY - 2.0F, width, trackH + 4.0F);
			return trackY + trackH + 6.0F;
		}

		if (setting instanceof ColorSetting color) {
			return renderColorSetting(context, color, setting.getName(), x, y, width, mouseX, mouseY);
		}

		// Unknown setting type: still show its name so nothing disappears silently.
		text(context, setting.getName(), x, y + 2.0F, 0.9F, MUTED);
		return y + height;
	}

	/** Colour row: a swatch that expands into hue, saturation and brightness strips. */
	private float renderColorSetting(DrawContext context, ColorSetting color, String label,
									 float x, float y, float width, int mouseX, int mouseY) {
		text(context, label, x, y + 2.0F, 0.9F, MUTED);
		Render2DUtil.roundedRect(context, x + width - 14.0F, y + 1.0F, 12.0F, 9.0F, 2.0F, color.get());
		Render2DUtil.roundedOutline(context, x + width - 14.0F, y + 1.0F, 12.0F, 9.0F, 2.0F, 1.0F, BORDER);

		float cursor = y + 13.0F;
		float stripH = 7.0F;
		float gap = 3.0F;

		// Hue: the shared rainbow strip from ColorSetting keeps the menu and the
		// original GUI looking identical.
		ColorSetting.drawHueStrip(context, x, cursor, width, stripH);
		color.getHueBounds().set(x, cursor, width, stripH);
		cursor += stripH + gap;

		float hue = color.getHue();
		Render2DUtil.roundedRectHorizontalGradient(context, x, cursor, width, stripH, 1.0F,
				hsvColor(hue, 0.0F, 1.0F), hsvColor(hue, 1.0F, 1.0F));
		color.getSaturationBounds().set(x, cursor, width, stripH);
		cursor += stripH + gap;

		Render2DUtil.roundedRectHorizontalGradient(context, x, cursor, width, stripH, 1.0F,
				0xFF000000, hsvColor(hue, 1.0F, 1.0F));
		color.getBrightnessBounds().set(x, cursor, width, stripH);
		cursor += stripH + gap;

		Render2DUtil.roundedRectHorizontalGradient(context, x, cursor, width, stripH, 1.0F,
				withAlpha(color.get(), 0.0F), color.get() | 0xFF000000);
		color.getAlphaBounds().set(x, cursor, width, stripH);
		cursor += stripH;

		return cursor + 2.0F;
	}

	/** Handles a click inside the settings panel. Returns true when it was consumed. */
	private boolean clickSettings(double mouseX, double mouseY, float x, float y, float w, float h, int button) {
		float panelW = SETTINGS_WIDTH * easeOut(settingsAnimation);
		float panelX = x + w - panelW - PAD;
		float panelY = y + HEADER_HEIGHT + PAD;
		float panelH = h - HEADER_HEIGHT - PAD * 2.0F;
		float textX = panelX + 9.0F;

		float cursorY = panelY + 32.0F;

		for (Setting<?> setting : selected.getSettings()) {
			float rowHeight = setting instanceof NumberSetting ? 30.0F : 20.0F;
			if (cursorY + rowHeight > panelY + panelH) {
				break;
			}

			if (setting instanceof BooleanSetting bool) {
				if (inside(mouseX, mouseY, textX, cursorY, panelW - 16.0F, rowHeight)) {
					bool.toggle();
					return true;
				}
				cursorY += rowHeight + 3.0F;
				continue;
			}

			if (setting instanceof NumberSetting number) {
				if (inside(mouseX, mouseY, textX, cursorY + 12.0F, panelW - 16.0F, 9.0F)) {
					draggingNumber = number;
					draggingNumber.setFromRatio((mouseX - (textX)) / (panelW - 16.0F));
					return true;
				}
				cursorY += rowHeight + 3.0F;
				continue;
			}

			if (setting instanceof ColorSetting color) {
				if (hitColorStrip(color.getHueBounds(), mouseX, mouseY)) {
					draggingColor = color;
					draggingChannel = 0;
					applyColorDrag(mouseX);
					return true;
				}
				if (hitColorStrip(color.getSaturationBounds(), mouseX, mouseY)) {
					draggingColor = color;
					draggingChannel = 1;
					applyColorDrag(mouseX);
					return true;
				}
				if (hitColorStrip(color.getBrightnessBounds(), mouseX, mouseY)) {
					draggingColor = color;
					draggingChannel = 2;
					applyColorDrag(mouseX);
					return true;
				}
				if (hitColorStrip(color.getAlphaBounds(), mouseX, mouseY)) {
					draggingColor = color;
					draggingChannel = 3;
					applyColorDrag(mouseX);
					return true;
				}
				cursorY += 20.0F + 13.0F + 4.0F * (7.0F + 3.0F) + 2.0F + 3.0F;
				continue;
			}

			cursorY += rowHeight + 3.0F;
		}

		return false;
	}

	private boolean hitColorStrip(dev.tenvisuals.render.Bounds bounds, double mouseX, double mouseY) {
		return bounds.width > 0.0F && bounds.contains(mouseX, mouseY);
	}

	/** Applies the drag to whichever colour channel is active. */
	private void applyColorDrag(double mouseX) {
		if (draggingColor == null || draggingChannel < 0) {
			return;
		}

		dev.tenvisuals.render.Bounds bounds = draggingColor.getChannelBounds(draggingChannel);
		if (bounds.width <= 0.0F) {
			return;
		}

		float ratio = clamp((float) ((mouseX - bounds.x) / bounds.width), 0.0F, 1.0F);

		switch (draggingChannel) {
			case 0 -> draggingColor.setHsb(ratio * 360.0F,
					draggingColor.getSaturation(), draggingColor.getBrightness());
			case 1 -> draggingColor.setHsb(draggingColor.getHue(),
					ratio, draggingColor.getBrightness());
			case 2 -> draggingColor.setHsb(draggingColor.getHue(),
					draggingColor.getSaturation(), ratio);
			default -> draggingColor.setAlpha(Math.round(ratio * 255.0F));
		}
	}

	// ------------------------------------------------------------------
	// Font hooks - replace these three with your own font renderer
	// ------------------------------------------------------------------

	/** Draws text. Swap the body for your FontRenderer if you use one. */
	protected void text(DrawContext context, String value, float x, float y, float scale, int color) {
		Render2DUtil.drawText(context, value, x, y, scale, color);
	}

	/** Unscaled text width. */
	protected int textWidth(String value) {
		return Render2DUtil.textWidth(value);
	}

	/** Unscaled font height. */
	protected int fontHeight() {
		return Render2DUtil.fontHeight();
	}

	// ------------------------------------------------------------------
	// Colour and animation helpers
	// ------------------------------------------------------------------

	private int accent() {
		try {
			return ThemeManager.getInstance().accentAt(0.0F);
		} catch (Throwable throwable) {
			return ACCENT_FALLBACK;
		}
	}

	private int accentTwo() {
		try {
			return ThemeManager.getInstance().accentAt(0.4F);
		} catch (Throwable throwable) {
			return ACCENT_FALLBACK;
		}
	}

	private static int hsvColor(float hue, float saturation, float brightness) {
		int rgb = java.awt.Color.HSBtoRGB((hue % 360.0F) / 360.0F,
				clamp(saturation, 0.0F, 1.0F), clamp(brightness, 0.0F, 1.0F));
		return 0xFF000000 | (rgb & 0x00FFFFFF);
	}

	private static float hueOf(int argb) {
		return toHsb(argb)[0];
	}

	/** ARGB to HSL/HSB triple: hue 0..360, saturation 0..1, brightness 0..1. */
	private static float[] toHsb(int argb) {
		float r = ((argb >>> 16) & 0xFF) / 255.0F;
		float g = ((argb >>> 8) & 0xFF) / 255.0F;
		float b = (argb & 0xFF) / 255.0F;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;

		float hue;
		if (delta == 0.0F) {
			hue = 0.0F;
		} else if (max == r) {
			hue = 60.0F * (((g - b) / delta) % 6.0F);
		} else if (max == g) {
			hue = 60.0F * (((b - r) / delta) + 2.0F);
		} else {
			hue = 60.0F * (((r - g) / delta) + 4.0F);
		}
		if (hue < 0.0F) {
			hue += 360.0F;
		}

		float saturation = max == 0.0F ? 0.0F : delta / max;
		return new float[]{hue, saturation, max};
	}

	/** Frame delta in seconds, clamped so a stalled frame cannot jump animations. */
	private float tickDelta() {
		long now = System.nanoTime();
		if (lastFrameNanos == 0L) {
			lastFrameNanos = now;
			return 0.016F;
		}
		float dt = (now - lastFrameNanos) / 1_000_000_000.0F;
		lastFrameNanos = now;
		return Math.min(dt, 0.1F);
	}

	private static float approach(float current, float target, float speed, float delta) {
		return current + (target - current) * Math.min(1.0F, speed * delta);
	}

	private static float easeOut(float t) {
		float clamped = clamp(t, 0.0F, 1.0F);
		return 1.0F - (1.0F - clamped) * (1.0F - clamped);
	}

	private static float clamp(float value, float min, float max) {
		return value < min ? min : (value > max ? max : value);
	}

	private static int withAlpha(int color, float factor) {
		return Render2DUtil.setAlpha(color, (int) (((color >>> 24) & 0xFF) * clamp(factor, 0.0F, 1.0F)));
	}

	private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
		return w > 0.0F && h > 0.0F
				&& mouseX >= x && mouseX < x + w
				&& mouseY >= y && mouseY < y + h;
	}
}