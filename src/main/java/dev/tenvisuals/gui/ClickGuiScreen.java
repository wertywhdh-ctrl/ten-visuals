package dev.tenvisuals.gui;

import dev.tenvisuals.hud.HudLayout;
import dev.tenvisuals.config.ConfigManager;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.ModuleManager;
import dev.tenvisuals.module.Setting;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Bounds;
import dev.tenvisuals.render.Render2DUtil;
import dev.tenvisuals.theme.ThemeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ten Visuals ClickGUI, laid out after the reference mockup.
 *
 * <h2>Window</h2>
 * A centred, opaque {@code #0D0E12} panel with an 8px radius. Its 38px header holds the
 * purple logo mark, the three category tabs (Visuals / HUD / Utilities), a search field,
 * a gear that opens the theme settings and a round profile badge. The rest of the window
 * is a two column grid of {@code #14151C} module cards with a thin {@code #1F212C} border.
 *
 * <h2>Cards</h2>
 * The name sits on the left - white while the module is on, dim grey while it is off - and
 * on the right there is a "..." button plus a 26x14 pill switch. Left clicking the switch
 * (or right clicking anywhere on the card) toggles the module; the "..." button opens the
 * module's settings in a compact modal over the middle of the window.
 *
 * <h2>Dock</h2>
 * A small floating plate under the window with five square buttons: cycle tabs, toggle the
 * HUD drag mode, open the theme settings, reset the HUD layout and save the config.
 *
 * <h2>Input</h2>
 * Every interactive rectangle is recorded while drawing and tested during input handling,
 * and because the window animates with a scale transform the mouse is mapped back into the
 * unscaled layout space first. Edits are applied to the live setting objects immediately,
 * which is what makes them show up in the HUD on the next frame.
 */
public class ClickGuiScreen extends Screen {

	// ------------------------------------------------------------------
	// Metrics
	// ------------------------------------------------------------------

	private static final float WINDOW_WIDTH = 420.0F;
	private static final float WINDOW_HEIGHT = 300.0F;
	private static final float HEADER_HEIGHT = 38.0F;
	private static final float CORNER_RADIUS = 8.0F;
	private static final float CARD_RADIUS = 6.0F;
	private static final float CARD_HEIGHT = 32.0F;
	private static final float CARD_GAP = 6.0F;
	private static final float PADDING = 10.0F;
	private static final float DOCK_HEIGHT = 28.0F;
	private static final float DOCK_GAP = 6.0F;
	private static final float DOCK_BUTTON = 18.0F;
	private static final float DOCK_BUTTON_GAP = 5.0F;
	private static final float DOCK_BUTTONS = 5.0F;
	private static final float TOGGLE_WIDTH = 26.0F;
	private static final float TOGGLE_HEIGHT = 14.0F;
	private static final float MODAL_WIDTH = 250.0F;
	private static final float MODAL_HEADER = 26.0F;
	private static final float MODAL_MAX_HEIGHT = 216.0F;

	/** Body text scale; tabs and titles use 1.0. */
	private static final float BODY = Render2DUtil.TEXT_SCALE;

	/** Dim colour of a module name while the module is off. */
	private static final int COLOR_DISABLED_TEXT = 0xFF6C6E7E;

	/** Backdrop dim behind the window. */
	private static final int BACKDROP_ALPHA = 150;

	// ------------------------------------------------------------------
	// State
	// ------------------------------------------------------------------

	private float openAnimation;
	private long lastFrameNanos;

	private float windowX;
	private float windowY;
	private float dockY;
	private boolean positionInitialised;

	/** Transform the window was last drawn with, for mouse mapping. */
	private float lastScale = 1.0F;
	private float lastCenterX;
	private float lastCenterY;

	private Module.Category activeCategory;
	private final Anim tabSwitch = new Anim();

	/** Search state. */
	private final StringBuilder searchQuery = new StringBuilder();
	private boolean searchFocused;

	/** Module whose settings modal is open, or {@code null}. */
	private Module modalModule;
	/** True when the modal shows the theme settings instead of a module's. */
	private boolean modalIsTheme;
	private final Bounds modalBounds = new Bounds();
	private final Bounds modalCloseBounds = new Bounds();
	private float modalScroll;
	private float modalContentHeight;
	private float modalViewHeight;
	private boolean draggingModal;
	private float modalDragX;
	private float modalDragY;

	private double gridScroll;
	private float gridContentHeight;

	private boolean draggingWindow;
	private float windowDragX;
	private float windowDragY;

	private Setting<?> activeSetting;
	private int activeChannel = -1;

	// Bounds recorded during rendering.
	private final Bounds searchBounds = new Bounds();
	private final Bounds gearBounds = new Bounds();
	private final Bounds profileBounds = new Bounds();
	private final Bounds headerBounds = new Bounds();
	private final Bounds gridBounds = new Bounds();
	private final Map<Module.Category, Bounds> tabBounds = new HashMap<>();
	private final Map<Module, Bounds> dotsBounds = new HashMap<>();
	private final Map<Module, Bounds> switchBounds = new HashMap<>();
	private final Bounds[] dockBounds = {new Bounds(), new Bounds(), new Bounds(), new Bounds(), new Bounds()};

	private final Anim searchHover = new Anim();
	private final Anim gearHover = new Anim();
	private final Anim profileHover = new Anim();
	private final Anim modalCloseHover = new Anim();
	private final Map<Module.Category, Anim> tabHover = new HashMap<>();
	private final Anim[] dockHover = {new Anim(), new Anim(), new Anim(), new Anim(), new Anim()};

	public ClickGuiScreen() {
		super(Text.literal("Ten Visuals"));
		for (Module.Category category : Module.Category.values()) {
			tabBounds.put(category, new Bounds());
			tabHover.put(category, new Anim());
		}
	}

	// ------------------------------------------------------------------
	// Lifecycle
	// ------------------------------------------------------------------

	@Override
	public void init() {
		super.init();
		ThemeManager.getInstance().resetClock();

		if (activeCategory == null) {
			activeCategory = ModuleManager.getInstance().firstPopulatedCategory();
		}
		if (activeCategory == null) {
			activeCategory = Module.Category.VISUALS;
		}
		tabSwitch.reset();
	}

	@Override
	public boolean shouldPause() {
		// Keep the world running behind the GUI, like modern clients do.
		return false;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		updateAnimations();

		MinecraftClient client = MinecraftClient.getInstance();
		int screenWidth = client.getWindow().getScaledWidth();
		int screenHeight = client.getWindow().getScaledHeight();

		float totalHeight = WINDOW_HEIGHT + DOCK_GAP + DOCK_HEIGHT;
		if (!positionInitialised) {
			windowX = (screenWidth - WINDOW_WIDTH) / 2.0F;
			windowY = Math.max(4.0F, (screenHeight - totalHeight) / 2.0F);
			dockY = windowY + WINDOW_HEIGHT + DOCK_GAP;
			positionInitialised = true;
		}

		// Backdrop.
		int backdropAlpha = (int) (BACKDROP_ALPHA * openAnimation);
		if (backdropAlpha > 0) {
			int top = ((int) (backdropAlpha * 0.55F)) << 24;
			int bottom = backdropAlpha << 24;
			context.fillGradient(0, 0, screenWidth, screenHeight, top, bottom);
		}

		// The window is scaled while opening, so the cursor has to be mapped through the
		// same transform for hover tests to line up.
		float layoutMouseX = (float) toLayoutX(mouseX);
		float layoutMouseY = (float) toLayoutY(mouseY);

		float scale = 0.94F + 0.06F * openAnimation;
		float centerX = windowX + WINDOW_WIDTH / 2.0F;
		float centerY = windowY + WINDOW_HEIGHT / 2.0F;
		lastScale = scale;
		lastCenterX = centerX;
		lastCenterY = centerY;

		float alpha = openAnimation;

		renderWindow(context, layoutMouseX, layoutMouseY, alpha);
		renderDock(context, layoutMouseX, layoutMouseY, alpha);

		if (modalModule != null || modalIsTheme) {
			renderSettingsModal(context, layoutMouseX, layoutMouseY, alpha);
		}
	}

	private void updateAnimations() {
		long now = System.nanoTime();
		float delta = lastFrameNanos == 0L ? 0.016F
				: Math.min((now - lastFrameNanos) / 1_000_000_000.0F, 0.1F);
		lastFrameNanos = now;

		openAnimation += (1.0F - openAnimation) * Math.min(1.0F, 14.0F * delta);
		if (openAnimation > 0.999F) {
			openAnimation = 1.0F;
		}

		ThemeManager.getInstance().update();
	}

	// ------------------------------------------------------------------
	// Window
	// ------------------------------------------------------------------

	private void renderWindow(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();

		headerBounds.set(windowX, windowY, WINDOW_WIDTH, HEADER_HEIGHT);

		// The whole window is drawn through one short scale transform, which is what
		// gives the opening animation its pop.
		context.getMatrices().push();
		context.getMatrices().translate(lastCenterX, lastCenterY, 0.0F);
		context.getMatrices().scale(lastScale, lastScale, 1.0F);
		context.getMatrices().translate(-lastCenterX, -lastCenterY, 0.0F);
		try {
			Render2DUtil.glow(context, windowX, windowY, WINDOW_WIDTH, WINDOW_HEIGHT,
					CORNER_RADIUS, Render2DUtil.setAlpha(theme.accent(), (int) (70 * alpha)), 8, 0.55F);

			Render2DUtil.roundedRect(context, windowX, windowY, WINDOW_WIDTH, WINDOW_HEIGHT,
					CORNER_RADIUS, fade(theme.getBackground(), alpha));
			Render2DUtil.roundedOutline(context, windowX, windowY, WINDOW_WIDTH, WINDOW_HEIGHT,
					CORNER_RADIUS, 1.0F, fade(theme.getBorder(), alpha));

			renderHeader(context, mouseX, mouseY, alpha);
			renderGrid(context, mouseX, mouseY, alpha);
		} finally {
			context.getMatrices().pop();
		}
	}

	private void renderHeader(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();

		// Logo mark: a rounded purple tile with a light bar, matching the HUD watermark.
		float logoSize = 14.0F;
		float logoX = windowX + PADDING;
		float logoY = windowY + (HEADER_HEIGHT - logoSize) / 2.0F;
		Render2DUtil.roundedRect(context, logoX, logoY, logoSize, logoSize, 4.0F,
				fade(theme.accentAt(0.0F), alpha));
		Render2DUtil.roundedRect(context, logoX + logoSize * 0.3F, logoY + logoSize * 0.35F,
				logoSize * 0.4F, logoSize * 0.3F, logoSize * 0.15F, fade(0xFFFFFFFF, alpha));

		renderTabs(context, mouseX, mouseY, alpha);

		// Right hand side: profile badge, gear, search.
		float profileSize = 16.0F;
		float profileX = windowX + WINDOW_WIDTH - PADDING - profileSize;
		float iconY = windowY + (HEADER_HEIGHT - 14.0F) / 2.0F;
		profileBounds.set(profileX, windowY + (HEADER_HEIGHT - profileSize) / 2.0F, profileSize, profileSize);
		renderProfileBadge(context, mouseX, mouseY, alpha);

		float gearX = profileX - 10.0F - 14.0F;
		gearBounds.set(gearX - 3.0F, iconY - 3.0F, 20.0F, 20.0F);
		renderGearIcon(context, gearX + 7.0F, iconY + 7.0F, mouseX, mouseY, alpha);

		float searchWidth = 88.0F;
		float searchX = gearX - 8.0F - searchWidth;
		searchBounds.set(searchX, windowY + (HEADER_HEIGHT - 18.0F) / 2.0F, searchWidth, 18.0F);
		renderSearchField(context, mouseX, mouseY, alpha);
	}

	/** The three category tabs, drawn as large clean text without pill backgrounds. */
	private void renderTabs(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();

		float x = windowX + PADDING + 14.0F + 12.0F;
		float centerY = windowY + HEADER_HEIGHT / 2.0F;

		for (Module.Category category : Module.Category.values()) {
			String label = category.getDisplayName();
			float width = Render2DUtil.textWidth(label) * 1.0F;
			Bounds bounds = tabBounds.get(category);
			bounds.set(x - 4.0F, windowY + 6.0F, width + 8.0F, HEADER_HEIGHT - 12.0F);

			boolean active = category == activeCategory;
			float hover = tabHover.get(category).update(
					bounds.contains(mouseX, mouseY) && !active ? 1.0F : 0.0F, 16.0F);

			// Active tab: white text plus a short accent underline.
			int color = active
					? fade(theme.getTextColor(), alpha)
					: fade(Render2DUtil.lerpColor(theme.getSubtleTextColor(),
							theme.getMutedTextColor(), hover), alpha);

			Render2DUtil.drawText(context, label, x,
					centerY - Render2DUtil.fontHeight() / 2.0F + 1.0F, 1.0F, color);

			if (active) {
				Render2DUtil.roundedRectHorizontalGradient(context, x, centerY + 8.0F, width, 2.0F,
						1.0F,
						fade(theme.accentAt(0.0F), alpha),
						fade(theme.accentAt(0.45F), alpha));
			}

			x += width + Render2DUtil.TAB_SPACING;
		}
	}

	/** Search field: magnifier plus the typed query. */
	private void renderSearchField(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		Bounds bounds = searchBounds;

		float hover = searchHover.update(bounds.contains(mouseX, mouseY) || searchFocused ? 1.0F : 0.0F, 16.0F);

		Render2DUtil.roundedRect(context, bounds.x, bounds.y, bounds.width, bounds.height, 5.0F,
				fade(Render2DUtil.lerpColor(theme.getPanelBackground(),
						theme.getBorder(), hover), alpha));

		boolean focused = searchFocused || !searchQuery.isEmpty();
		Render2DUtil.roundedOutline(context, bounds.x, bounds.y, bounds.width, bounds.height, 5.0F, 1.0F,
				fade(focused ? Render2DUtil.setAlpha(theme.accent(), 200) : theme.getBorder(), alpha));

		float iconX = bounds.x + 8.0F;
		float iconY = bounds.y + bounds.height / 2.0F;
		drawSearchIcon(context, iconX, iconY, 4.0F,
				fade(searchFocused ? theme.getTextColor() : theme.getSubtleTextColor(), alpha));

		String text = searchQuery.length() == 0 ? "Search" : searchQuery.toString();
		int color = searchQuery.length() == 0
				? fade(theme.getSubtleTextColor(), alpha)
				: fade(theme.getTextColor(), alpha);
		float textScale = 0.75F;
		Render2DUtil.drawText(context, text, iconX + 8.0F,
				iconY - Render2DUtil.fontHeight() * textScale / 2.0F + 1.0F, textScale, color);

		// Caret while the field has focus.
		if (searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
			float caretX = iconX + 8.0F + Render2DUtil.textWidth(text) * textScale + 1.0F;
			Render2DUtil.roundedRect(context, caretX, iconY - 4.0F, 1.0F, 8.0F, 0.5F,
					fade(theme.getTextColor(), alpha));
		}
	}

	/** Round profile badge with an initial. */
	private void renderProfileBadge(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		Bounds bounds = profileBounds;
		float hover = profileHover.update(bounds.contains(mouseX, mouseY) ? 1.0F : 0.0F, 16.0F);

		float centerX = bounds.x + bounds.width / 2.0F;
		float centerY = bounds.y + bounds.height / 2.0F;
		float radius = bounds.width / 2.0F;

		Render2DUtil.roundedRect(context, bounds.x, bounds.y, bounds.width, bounds.height, radius,
				fade(Render2DUtil.lerpColor(0xFFE8E9F2, theme.getTextColor(), hover), alpha));
		Render2DUtil.drawTextCenteredIn(context, "T", bounds.x, bounds.y, bounds.width, bounds.height,
				0.7F, fade(theme.getBackground(), alpha));
	}

	/** Line art gear: a ring plus six teeth. */
	private void renderGearIcon(DrawContext context, float cx, float cy, float mouseX, float mouseY,
								float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		float hover = gearHover.update(gearBounds.contains(mouseX, mouseY) ? 1.0F : 0.0F, 16.0F);
		int color = fade(Render2DUtil.lerpColor(theme.getSubtleTextColor(), theme.getTextColor(), hover),
				alpha);

		if (hover > 0.01F) {
			Render2DUtil.roundedRect(context, gearBounds.x, gearBounds.y, gearBounds.width,
					gearBounds.height, 5.0F,
					fade(Render2DUtil.withAlpha(theme.getHover(), hover), alpha));
		}

		Render2DUtil.roundedOutline(context, cx - 3.5F, cy - 3.5F, 7.0F, 7.0F, 3.5F, 1.4F, color);
		for (int i = 0; i < 6; i++) {
			double angle = Math.PI * 2.0 * i / 6.0;
			float toothX = cx + (float) Math.cos(angle) * 5.6F;
			float toothY = cy + (float) Math.sin(angle) * 5.6F;
			Render2DUtil.roundedRect(context, toothX - 1.0F, toothY - 1.0F, 2.0F, 2.0F, 1.0F, color);
		}
	}

	/** Magnifier: a ring plus a diagonal handle made of a few dots. */
	private void drawSearchIcon(DrawContext context, float cx, float cy, float radius, int color) {
		Render2DUtil.roundedOutline(context, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F,
				radius, 1.0F, color);
		for (int i = 0; i < 4; i++) {
			float t = i / 3.0F;
			float dx = cx + radius * 0.75F + t * 3.0F;
			float dy = cy + radius * 0.75F + t * 3.0F;
			Render2DUtil.roundedRect(context, dx - 0.6F, dy - 0.6F, 1.4F, 1.4F, 0.7F, color);
		}
	}

	// ------------------------------------------------------------------
	// Module grid
	// ------------------------------------------------------------------

	/** Modules shown for the current tab and search query. */
	private List<Module> visibleModules() {
		ModuleManager manager = ModuleManager.getInstance();
		String query = searchQuery.toString().trim().toLowerCase(java.util.Locale.ROOT);

		List<Module> source = query.isEmpty()
				? manager.getModules(activeCategory)
				: manager.getModules();

		List<Module> result = new ArrayList<>();
		for (Module module : source) {
			if (query.isEmpty() || plainName(module).contains(query)) {
				result.add(module);
			}
		}
		return result;
	}

	private static String plainName(Module module) {
		return module.getName().replace("\u00A7", "").toLowerCase(java.util.Locale.ROOT);
	}

	private void renderGrid(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		List<Module> modules = visibleModules();

		float areaX = windowX + PADDING;
		float areaY = windowY + HEADER_HEIGHT + 6.0F;
		float areaWidth = WINDOW_WIDTH - PADDING * 2.0F;
		float areaHeight = WINDOW_HEIGHT - HEADER_HEIGHT - 6.0F - PADDING;
		gridBounds.set(areaX, areaY, areaWidth, areaHeight);

		float cardWidth = (areaWidth - CARD_GAP) / 2.0F;
		int rows = (modules.size() + 1) / 2;
		gridContentHeight = rows * (CARD_HEIGHT + CARD_GAP) - CARD_GAP;
		gridScroll = clampScroll(gridScroll, gridContentHeight, areaHeight);

		if (modules.isEmpty()) {
			Render2DUtil.drawTextCenteredIn(context, "Nothing here", areaX, areaY, areaWidth, areaHeight,
					0.9F, fade(theme.getSubtleTextColor(), alpha));
			return;
		}

		int scroll = (int) Math.floor(gridScroll);
		float switchT = tabSwitch.update(1.0F, 12.0F);

		context.enableScissor((int) areaX, (int) areaY, (int) (areaX + areaWidth),
				(int) (areaY + areaHeight));
		try {
			for (int i = 0; i < modules.size(); i++) {
				Module module = modules.get(i);
				float cardX = areaX + (i % 2) * (cardWidth + CARD_GAP);
				float cardY = areaY + (i / 2) * (CARD_HEIGHT + CARD_GAP) - scroll;

				boolean inside = cardY + CARD_HEIGHT > areaY && cardY < areaY + areaHeight;
				if (!inside) {
					blankCard(module);
					continue;
				}

				renderCard(context, module, cardX, cardY, cardWidth, CARD_HEIGHT,
						mouseX, mouseY, alpha * switchT);

				// Only a fully visible card stays clickable.
				if (cardY < areaY || cardY + CARD_HEIGHT > areaY + areaHeight) {
					blankCard(module);
				}
			}
		} finally {
			context.disableScissor();
		}
	}

	/** Drops a card's hit rectangles so a card that was not painted cannot be clicked. */
	private void blankCard(Module module) {
		module.getRowBounds().set(0.0F, 0.0F, 0.0F, 0.0F);
		dotsBounds.computeIfAbsent(module, key -> new Bounds()).set(0.0F, 0.0F, 0.0F, 0.0F);
		switchBounds.computeIfAbsent(module, key -> new Bounds()).set(0.0F, 0.0F, 0.0F, 0.0F);
	}

	/** One module card: name on the left, dots and pill switch on the right. */
	private void renderCard(DrawContext context, Module module, float x, float y, float width,
							float height, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		Bounds row = module.getRowBounds();
		row.set(x, y, width, height);

		boolean hovered = row.contains(mouseX, mouseY);
		float hover = module.updateHover(hovered);
		boolean enabled = module.isEnabled();
		float on = module.updateAnimation();
		boolean selected = isModalOpenFor(module);

		// Card plate.
		int base = Render2DUtil.scaleRgb(theme.getPanelBackground(), 1.0F + 0.14F * hover);
		Render2DUtil.roundedRect(context, x, y, width, height, CARD_RADIUS, fade(base, alpha));

		// Outline: accent while selected, accent tinted while on, plain border otherwise.
		int outline;
		if (selected) {
			outline = Render2DUtil.setAlpha(theme.accentAt(0.1F), 220);
		} else if (enabled) {
			outline = Render2DUtil.lerpColor(theme.getBorder(), theme.accentAt(0.2F), 0.35F + 0.35F * on);
		} else {
			outline = Render2DUtil.lerpColor(theme.getBorder(), theme.getMutedTextColor(), 0.22F * hover);
		}
		Render2DUtil.roundedOutline(context, x, y, width, height, CARD_RADIUS, 1.0F,
				fade(outline, alpha));

		// Toggle geometry, needed to reserve room for the name.
		float toggleX = x + width - PADDING + 2.0F - TOGGLE_WIDTH;
		float toggleY = y + (height - TOGGLE_HEIGHT) / 2.0F;
		float dotsCenterX = toggleX - 12.0F;

		// Name: white when on, dim grey when off.
		float nameScale = BODY;
		float available = dotsCenterX - 8.0F - (x + PADDING);
		String name = Render2DUtil.trim(module.getName(), available / nameScale);
		float nameY = y + (height - Render2DUtil.fontHeight() * nameScale) / 2.0F + 1.0F;
		int nameColor = enabled
				? Render2DUtil.lerpColor(COLOR_DISABLED_TEXT, theme.getTextColor(), 0.75F + 0.25F * on)
				: Render2DUtil.lerpColor(COLOR_DISABLED_TEXT, theme.getMutedTextColor(), 0.45F * hover);
		Render2DUtil.drawText(context, name, x + PADDING, nameY, nameScale, fade(nameColor, alpha));

		// "..." button.
		Bounds dots = dotsBounds.computeIfAbsent(module, key -> new Bounds());
		dots.set(dotsCenterX - 7.0F, y + (height - 14.0F) / 2.0F, 14.0F, 14.0F);
		boolean dotsHovered = dots.contains(mouseX, mouseY);
		if (dotsHovered || selected) {
			Render2DUtil.roundedRect(context, dots.x, dots.y, dots.width, dots.height, 4.0F,
					fade(Render2DUtil.setAlpha(theme.accent(), selected ? 60 : 40), alpha));
		}
		int dotsColor = dotsHovered || selected ? theme.getTextColor() : theme.getSubtleTextColor();
		for (int i = -1; i <= 1; i++) {
			Render2DUtil.roundedRect(context, dotsCenterX + i * 3.5F - 1.0F,
					y + height / 2.0F - 1.0F, 2.0F, 2.0F, 1.0F, fade(dotsColor, alpha));
		}

		// Pill switch.
		Bounds toggle = switchBounds.computeIfAbsent(module, key -> new Bounds());
		toggle.set(toggleX, toggleY, TOGGLE_WIDTH, TOGGLE_HEIGHT);

		int track = on > 0.01F
				? Render2DUtil.lerpColor(theme.getDisabled(), theme.accentAt(0.15F), on)
				: theme.getDisabled();
		Render2DUtil.roundedRect(context, toggleX, toggleY, TOGGLE_WIDTH, TOGGLE_HEIGHT,
				TOGGLE_HEIGHT / 2.0F,
				fade(Render2DUtil.lerpColor(track, Render2DUtil.scaleRgb(track, 1.3F), hover), alpha));

		float knobRadius = TOGGLE_HEIGHT / 2.0F - 2.0F;
		float knobX = toggleX + knobRadius + 2.0F + on * (TOGGLE_WIDTH - knobRadius * 2.0F - 4.0F);
		Render2DUtil.roundedRect(context, knobX - knobRadius, toggleY + TOGGLE_HEIGHT / 2.0F - knobRadius,
				knobRadius * 2.0F, knobRadius * 2.0F, knobRadius,
				fade(on > 0.5F ? 0xFFFFFFFF : 0xFF6C6E7E, alpha));
	}

	private boolean isModalOpenFor(Module module) {
		return !modalIsTheme && modalModule == module;
	}

	// ------------------------------------------------------------------
	// Dock
	// ------------------------------------------------------------------

	private void renderDock(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();

		float width = DOCK_BUTTONS * DOCK_BUTTON + (DOCK_BUTTONS - 1.0F) * DOCK_BUTTON_GAP + 14.0F;
		float x = windowX + (WINDOW_WIDTH - width) / 2.0F;

		Render2DUtil.roundedRect(context, x, dockY, width, DOCK_HEIGHT, 8.0F,
				fade(Render2DUtil.setAlpha(theme.getPanelBackground(), 245), alpha));
		Render2DUtil.roundedOutline(context, x, dockY, width, DOCK_HEIGHT, 8.0F, 1.0F,
				fade(theme.getBorder(), alpha));

		float buttonY = dockY + (DOCK_HEIGHT - DOCK_BUTTON) / 2.0F;
		float cursor = x + 7.0F;

		for (int i = 0; i < (int) DOCK_BUTTONS; i++) {
			Bounds bounds = dockBounds[i];
			bounds.set(cursor, buttonY, DOCK_BUTTON, DOCK_BUTTON);

			boolean active = isDockButtonActive(i);
			float hover = dockHover[i].update(bounds.contains(mouseX, mouseY) ? 1.0F : 0.0F, 16.0F);

			int background;
			if (active) {
				background = theme.accentAt(0.1F);
			} else {
				background = Render2DUtil.lerpColor(theme.getDisabled(),
						Render2DUtil.scaleRgb(theme.getDisabled(), 1.6F), hover);
			}
			Render2DUtil.roundedRect(context, bounds.x, bounds.y, bounds.width, bounds.height, 4.0F,
					fade(background, alpha));

			int iconColor = active ? 0xFFFFFFFF
					: Render2DUtil.lerpColor(theme.getSubtleTextColor(), theme.getTextColor(), hover);
			drawDockIcon(context, i, bounds.x + DOCK_BUTTON / 2.0F, bounds.y + DOCK_BUTTON / 2.0F,
					fade(iconColor, alpha));

			cursor += DOCK_BUTTON + DOCK_BUTTON_GAP;
		}
	}

	private boolean isDockButtonActive(int index) {
		return switch (index) {
			case 0 -> false;
			case 1 -> HudLayout.get().isDragMode();
			case 2 -> modalIsTheme;
			default -> false;
		};
	}

	/** Tiny procedural icons for the dock buttons. */
	private void drawDockIcon(DrawContext context, int index, float cx, float cy, int color) {
		switch (index) {
			case 0 -> {
				// Four squares: the tabs / layout grid.
				Render2DUtil.roundedRect(context, cx - 4.5F, cy - 4.5F, 3.5F, 3.5F, 1.0F, color);
				Render2DUtil.roundedRect(context, cx + 1.0F, cy - 4.5F, 3.5F, 3.5F, 1.0F, color);
				Render2DUtil.roundedRect(context, cx - 4.5F, cy + 1.0F, 3.5F, 3.5F, 1.0F, color);
				Render2DUtil.roundedRect(context, cx + 1.0F, cy + 1.0F, 3.5F, 3.5F, 1.0F, color);
			}
			case 1 -> {
				// Move handle: a plus of four ticks.
				Render2DUtil.roundedRect(context, cx - 1.0F, cy - 5.0F, 2.0F, 10.0F, 1.0F, color);
				Render2DUtil.roundedRect(context, cx - 5.0F, cy - 1.0F, 10.0F, 2.0F, 1.0F, color);
			}
			case 2 -> {
				// Palette: three dots.
				Render2DUtil.roundedRect(context, cx - 4.5F, cy - 2.0F, 3.0F, 3.0F, 1.5F, color);
				Render2DUtil.roundedRect(context, cx - 1.5F, cy - 4.5F, 3.0F, 3.0F, 1.5F, color);
				Render2DUtil.roundedRect(context, cx + 1.5F, cy - 0.5F, 3.0F, 3.0F, 1.5F, color);
			}
			case 3 -> {
				// Reset: a ring with a gap.
				Render2DUtil.roundedOutline(context, cx - 4.5F, cy - 4.5F, 9.0F, 9.0F, 4.5F, 1.5F, color);
				Render2DUtil.roundedRect(context, cx + 2.0F, cy - 5.5F, 3.0F, 1.5F, 0.75F, color);
			}
			default -> {
				// Save: a disk with its shutter.
				Render2DUtil.roundedRect(context, cx - 4.5F, cy - 4.5F, 9.0F, 9.0F, 2.0F, color);
				Render2DUtil.roundedRect(context, cx - 2.0F, cy - 2.5F, 4.0F, 3.0F, 0.75F,
						Render2DUtil.setAlpha(0xFF000000, 190));
			}
		}
	}

	// ------------------------------------------------------------------
	// Settings modal
	// ------------------------------------------------------------------

	private void renderSettingsModal(DrawContext context, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();

		Module module = modalIsTheme ? ModuleManager.getInstance().byName("Theme") : modalModule;
		String title = modalIsTheme ? "Theme" : (module == null ? "Settings" : module.getName());

		float width = MODAL_WIDTH;
		float bodyHeight = module == null ? 40.0F : settingsHeight(module);
		float height = Math.min(MODAL_MAX_HEIGHT, MODAL_HEADER + Math.max(30.0F, bodyHeight) + 8.0F);

		if (!draggingModal) {
			modalBounds.set(windowX + (WINDOW_WIDTH - width) / 2.0F,
					windowY + Math.max(12.0F, (WINDOW_HEIGHT - height) / 2.0F), width, height);
		} else {
			modalBounds.width = width;
			modalBounds.height = height;
		}

		float x = modalBounds.x;
		float y = modalBounds.y;

		// Modal plate, drawn above the grid.
		Render2DUtil.shadow(context, x, y, width, height, CORNER_RADIUS, 8, 0.55F * alpha);
		Render2DUtil.roundedRect(context, x, y, width, height, CORNER_RADIUS,
				fade(Render2DUtil.scaleRgb(theme.getPanelBackground(), 1.06F), alpha));
		Render2DUtil.roundedOutline(context, x, y, width, height, CORNER_RADIUS, 1.0F,
				fade(Render2DUtil.setAlpha(theme.accentAt(0.1F), 170), alpha));

		// Header: title, accent tick and the close button.
		Render2DUtil.roundedRect(context, x + PADDING, y + 9.0F, 7.0F, 7.0F, 2.0F,
				fade(theme.accent(), alpha));
		Render2DUtil.drawText(context, title, x + PADDING + 11.0F,
				y + 8.0F, 0.9F, fade(theme.getTextColor(), alpha));

		float closeSize = 12.0F;
		modalCloseBounds.set(x + width - closeSize - 8.0F, y + 7.0F, closeSize, closeSize);
		float closeHover = modalCloseHover.update(
				modalCloseBounds.contains(mouseX, mouseY) ? 1.0F : 0.0F, 16.0F);
		Render2DUtil.roundedRect(context, modalCloseBounds.x, modalCloseBounds.y, closeSize, closeSize,
				4.0F, fade(Render2DUtil.lerpColor(theme.getDisabled(),
						Render2DUtil.setAlpha(0xFFFF5F6D, 220), closeHover), alpha));
		Render2DUtil.drawTextCenteredIn(context, "x", modalCloseBounds.x, modalCloseBounds.y,
				closeSize, closeSize, 0.75F,
				fade(closeHover > 0.5F ? 0xFFFFFFFF : theme.getMutedTextColor(), alpha));

		context.fill((int) (x + PADDING), (int) (y + MODAL_HEADER - 1.0F),
				(int) (x + width - PADDING), (int) (y + MODAL_HEADER),
				fade(theme.getBorder(), alpha));

		if (module == null) {
			Render2DUtil.drawText(context, "Nothing to configure", x + PADDING, y + MODAL_HEADER + 8.0F,
					0.8F, fade(theme.getMutedTextColor(), alpha));
			return;
		}

		float clipTop = y + MODAL_HEADER + 2.0F;
		float clipBottom = y + height - 6.0F;
		modalViewHeight = Math.max(1.0F, clipBottom - clipTop);
		modalContentHeight = bodyHeight;
		modalScroll = (float) clampScroll(modalScroll, modalContentHeight, modalViewHeight);

		float rowX = x + PADDING;
		float rowWidth = width - PADDING * 2.0F;
		float rowY = clipTop + 4.0F - (float) Math.floor(modalScroll);

		context.enableScissor((int) x + 2, (int) clipTop, (int) (x + width) - 2, (int) clipBottom);
		try {
			for (Setting<?> setting : module.getSettings()) {
				setting.clearBounds();

				float settingHeight = setting.getHeight();
				boolean intersects = rowY + settingHeight > clipTop && rowY < clipBottom;
				boolean fullyVisible = rowY >= clipTop - 0.5F
						&& rowY + settingHeight <= clipBottom + 0.5F;

				if (intersects) {
					if (setting instanceof BooleanSetting booleanSetting) {
						renderSwitchRow(context, booleanSetting, rowX, rowY, rowWidth, mouseX, mouseY, alpha);
					} else if (setting instanceof NumberSetting numberSetting) {
						renderSliderRow(context, numberSetting, rowX, rowY, rowWidth, (int) mouseX, (int) mouseY, alpha);
					} else if (setting instanceof ColorSetting colorSetting) {
						renderColorRow(context, colorSetting, rowX, rowY, rowWidth, (int) mouseX, (int) mouseY, alpha);
					}
					if (!fullyVisible) {
						setting.clearBounds();
					}
				}
				rowY += settingHeight + 2.0F;
			}
		} finally {
			context.disableScissor();
		}
	}

	private static float settingsHeight(Module module) {
		float height = 0.0F;
		for (Setting<?> setting : module.getSettings()) {
			height += setting.getHeight() + 2.0F;
		}
		return height;
	}

	/** Switch row inside the modal. */
	private void renderSwitchRow(DrawContext context, BooleanSetting setting, float x, float y,
								 float width, float mouseX, float mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		setting.setBounds(x - 3.0F, y, width + 6.0F, BooleanSetting.ROW_HEIGHT);

		boolean hovered = setting.isBoundsHovered(mouseX, mouseY);
		float hover = setting.updateHover(hovered);
		float on = setting.updateKnob();

		if (hover > 0.01F) {
			Render2DUtil.roundedRect(context, x - 3.0F, y, width + 6.0F, BooleanSetting.ROW_HEIGHT, 4.0F,
					fade(Render2DUtil.withAlpha(theme.getHover(), hover), alpha));
		}

		String label = Render2DUtil.trim(setting.getName(), (width - 36.0F) / BODY);
		Render2DUtil.drawText(context, label, x,
				y + (BooleanSetting.ROW_HEIGHT - Render2DUtil.fontHeight() * BODY) / 2.0F + 1.0F, BODY,
				fade(Render2DUtil.lerpColor(theme.getMutedTextColor(), theme.getTextColor(),
						0.4F + 0.6F * Math.max(hover, on)), alpha));

		float swWidth = TOGGLE_WIDTH;
		float swHeight = TOGGLE_HEIGHT;
		float swX = x + width - swWidth;
		float swY = y + (BooleanSetting.ROW_HEIGHT - swHeight) / 2.0F;

		int track = on > 0.01F
				? Render2DUtil.lerpColor(theme.getDisabled(), theme.accentAt(0.15F), on)
				: theme.getDisabled();
		Render2DUtil.roundedRect(context, swX, swY, swWidth, swHeight, swHeight / 2.0F,
				fade(Render2DUtil.lerpColor(track, Render2DUtil.scaleRgb(track, 1.3F), hover), alpha));

		float knobRadius = swHeight / 2.0F - 2.0F;
		float knobX = swX + knobRadius + 2.0F + on * (swWidth - knobRadius * 2.0F - 4.0F);
		Render2DUtil.roundedRect(context, knobX - knobRadius, swY + swHeight / 2.0F - knobRadius,
				knobRadius * 2.0F, knobRadius * 2.0F, knobRadius,
				fade(on > 0.5F ? 0xFFFFFFFF : 0xFF6C6E7E, alpha));
	}

	/** Slider row inside the modal. */
	private void renderSliderRow(DrawContext context, NumberSetting setting, float x, float y,
								 float width, int mouseX, int mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		setting.setBounds(x - 3.0F, y, width + 6.0F, NumberSetting.ROW_HEIGHT);

		float trackY = y + 16.0F;
		float trackHeight = 5.0F;
		setting.setTrackBounds(x, trackY - 4.0F, width, trackHeight + 8.0F);

		boolean hovered = setting.isBoundsHovered(mouseX, mouseY);
		float hover = setting.updateHover(hovered);
		float fill = setting.updateFill();

		if (hover > 0.01F) {
			Render2DUtil.roundedRect(context, x - 3.0F, y, width + 6.0F, NumberSetting.ROW_HEIGHT, 4.0F,
					fade(Render2DUtil.withAlpha(theme.getHover(), hover), alpha));
		}

		String valueText = setting.getDisplayValue();
		float valueWidth = Render2DUtil.textWidth(valueText) * BODY;

		String label = Render2DUtil.trim(setting.getName(), (width - valueWidth - 10.0F) / BODY);
		Render2DUtil.drawText(context, label, x, y + 1.0F, BODY,
				fade(Render2DUtil.lerpColor(theme.getMutedTextColor(), theme.getTextColor(),
						0.45F + 0.55F * hover), alpha));
		Render2DUtil.drawText(context, valueText, x + width - valueWidth, y + 1.0F, BODY,
				fade(Render2DUtil.lerpColor(theme.getMutedTextColor(), theme.accentAt(0.3F),
						0.4F + 0.6F * Math.max(hover, fill)), alpha));

		Render2DUtil.roundedRect(context, x, trackY, width, trackHeight, trackHeight / 2.0F,
				fade(Render2DUtil.lerpColor(theme.getDisabled(),
						Render2DUtil.scaleRgb(theme.getDisabled(), 1.5F), hover), alpha));

		float fillWidth = width * fill;
		if (fillWidth > 1.0F) {
			Render2DUtil.roundedRectHorizontalGradient(context, x, trackY, fillWidth, trackHeight,
					trackHeight / 2.0F,
					fade(theme.accentAt(0.0F), alpha), fade(theme.accentAt(0.4F), alpha));
		}

		float knobRadius = 3.5F + 1.0F * hover;
		Render2DUtil.roundedRect(context, x + fillWidth - knobRadius,
				trackY + trackHeight / 2.0F - knobRadius, knobRadius * 2.0F, knobRadius * 2.0F,
				knobRadius, fade(theme.getTextColor(), alpha));
	}

	/** Colour row inside the modal, expanding into four channel strips. */
	private void renderColorRow(DrawContext context, ColorSetting setting, float x, float y,
								float width, int mouseX, int mouseY, float alpha) {
		ThemeManager theme = ThemeManager.getInstance();
		setting.setBounds(x - 3.0F, y, width + 6.0F, ColorSetting.ROW_HEIGHT);

		float swatchSize = 12.0F;
		float swatchX = x + width - swatchSize;
		float swatchY = y + (ColorSetting.ROW_HEIGHT - swatchSize) / 2.0F;
		setting.getSwatchBounds().set(swatchX - 3.0F, swatchY - 3.0F, swatchSize + 6.0F, swatchSize + 6.0F);

		boolean hovered = setting.isBoundsHovered(mouseX, mouseY);
		float hover = setting.updateHover(hovered);

		if (hover > 0.01F) {
			Render2DUtil.roundedRect(context, x - 3.0F, y, width + 6.0F, ColorSetting.ROW_HEIGHT, 4.0F,
					fade(Render2DUtil.withAlpha(theme.getHover(), hover), alpha));
		}

		String label = Render2DUtil.trim(setting.getName(), (width - swatchSize - 40.0F) / BODY);
		Render2DUtil.drawText(context, label, x,
				y + (ColorSetting.ROW_HEIGHT - Render2DUtil.fontHeight() * BODY) / 2.0F + 1.0F, BODY,
				fade(Render2DUtil.lerpColor(theme.getMutedTextColor(), theme.getTextColor(),
						0.4F + 0.6F * hover), alpha));

		// Hex readout next to the swatch.
		String hex = ColorSetting.toHex(setting.get());
		float hexScale = 0.65F;
		Render2DUtil.drawText(context, hex, swatchX - 6.0F - Render2DUtil.textWidth(hex) * hexScale,
				y + (ColorSetting.ROW_HEIGHT - Render2DUtil.fontHeight() * hexScale) / 2.0F + 1.0F,
				hexScale, fade(theme.getSubtleTextColor(), alpha));

		Render2DUtil.roundedRect(context, swatchX, swatchY, swatchSize, swatchSize, 3.0F,
				fade(theme.getDisabled(), alpha));
		Render2DUtil.roundedRect(context, swatchX, swatchY, swatchSize, swatchSize, 3.0F,
				fade(setting.get(), alpha));
		Render2DUtil.roundedOutline(context, swatchX, swatchY, swatchSize, swatchSize, 3.0F, 1.0F,
				fade(Render2DUtil.lerpColor(theme.getBorder(), theme.getTextColor(), 0.4F * hover), alpha));

		if (!setting.isExpanded()) {
			return;
		}

		float stripHeight = ColorSetting.STRIP_HEIGHT;
		float stripGap = ColorSetting.STRIP_GAP;
		float pickerY = y + ColorSetting.ROW_HEIGHT + 2.0F;

		ColorSetting.drawHueStrip(context, x, pickerY, width, stripHeight);
		setting.getHueBounds().set(x, pickerY - 3.0F, width, stripHeight + 6.0F);
		drawChannelMarker(context, x + width * setting.getHue(), pickerY, stripHeight, alpha, theme);

		float satY = pickerY + stripHeight + stripGap;
		context.fillGradient((int) x, (int) satY, (int) (x + width), (int) (satY + stripHeight),
				0xFF000000 | ColorSetting.hsbToRgb(setting.getHue(), 0.0F, setting.getBrightness()),
				0xFF000000 | ColorSetting.hsbToRgb(setting.getHue(), 1.0F, setting.getBrightness()));
		setting.getSaturationBounds().set(x, satY - 3.0F, width, stripHeight + 6.0F);
		drawChannelMarker(context, x + width * setting.getSaturation(), satY, stripHeight, alpha, theme);

		float briY = satY + stripHeight + stripGap;
		context.fillGradient((int) x, (int) briY, (int) (x + width), (int) (briY + stripHeight),
				0xFF000000 | ColorSetting.hsbToRgb(setting.getHue(), setting.getSaturation(), 0.0F),
				0xFF000000 | ColorSetting.hsbToRgb(setting.getHue(), setting.getSaturation(), 1.0F));
		setting.getBrightnessBounds().set(x, briY - 3.0F, width, stripHeight + 6.0F);
		drawChannelMarker(context, x + width * setting.getBrightness(), briY, stripHeight, alpha, theme);

		float alphaY = briY + stripHeight + stripGap;
		int opaque = (setting.get() & 0x00FFFFFF) | 0xFF000000;
		context.fillGradient((int) x, (int) alphaY, (int) (x + width), (int) (alphaY + stripHeight),
				setting.get() & 0x00FFFFFF, opaque);
		setting.getAlphaBounds().set(x, alphaY - 3.0F, width, stripHeight + 6.0F);
		drawChannelMarker(context, x + width * (setting.getAlpha() / 255.0F), alphaY, stripHeight,
				alpha, theme);
	}

	private void drawChannelMarker(DrawContext context, float x, float y, float height, float alpha,
								   ThemeManager theme) {
		Render2DUtil.roundedRect(context, x - 1.5F, y - 1.5F, 3.0F, height + 3.0F, 1.5F,
				fade(Render2DUtil.setAlpha(theme.getTextColor(), 240), alpha));
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	private static double clampScroll(double scroll, float contentHeight, float viewHeight) {
		double max = Math.max(0.0D, contentHeight - viewHeight);
		if (scroll < 0.0D) {
			return 0.0D;
		}
		return Math.min(scroll, max);
	}

	private double toLayoutX(double mouseX) {
		if (lastScale <= 0.0F) {
			return mouseX;
		}
		return (mouseX - lastCenterX) / lastScale + lastCenterX;
	}

	private double toLayoutY(double mouseY) {
		if (lastScale <= 0.0F) {
			return mouseY;
		}
		return (mouseY - lastCenterY) / lastScale + lastCenterY;
	}

	private static int fade(int color, float factor) {
		return Render2DUtil.setAlpha(color, (int) (((color >>> 24) & 0xFF) * factor));
	}

	/** Restores the stock HUD layout. */
	private void resetHud() {
		HudLayout.get().resetPositions();
		ConfigManager.save();
	}

	/** Small exponential-approach animation used for hover and tab state. */
	private static final class Anim {
		private float value;
		private long lastNanos;

		float update(float target, float speed) {
			long now = System.nanoTime();
			if (lastNanos == 0L) {
				lastNanos = now;
				value = target;
				return value;
			}
			float delta = Math.min((now - lastNanos) / 1_000_000_000.0F, 0.1F);
			lastNanos = now;

			value += (target - value) * Math.min(1.0F, speed * delta);
			if (Math.abs(target - value) < 0.002F) {
				value = target;
			}
			return value;
		}

		void reset() {
			lastNanos = System.nanoTime();
			value = 0.0F;
		}
	}

	// ------------------------------------------------------------------
	// Input
	// ------------------------------------------------------------------

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		mouseX = toLayoutX(mouseX);
		mouseY = toLayoutY(mouseY);

		boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
		boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;

		// Modal first: while it is open it owns the centre of the window.
		if (modalModule != null || modalIsTheme) {
			if (handleModalClick(mouseX, mouseY, button)) {
				return true;
			}
			// A click on the modal header starts a drag.
			if (left && modalBounds.contains(mouseX, mouseY)) {
				if (mouseY <= modalBounds.y + MODAL_HEADER) {
					draggingModal = true;
					modalDragX = (float) mouseX - modalBounds.x;
					modalDragY = (float) mouseY - modalBounds.y;
					return true;
				}
				// Absorb clicks on the modal body so they never reach the grid.
				return true;
			}
			if (modalBounds.contains(mouseX, mouseY)) {
				return true;
			}
			// Clicking outside closes it.
			closeModal();
			return true;
		}

		// Dock buttons.
		for (int i = 0; i < dockBounds.length; i++) {
			if (dockBounds[i].contains(mouseX, mouseY)) {
				if (left) {
					handleDockClick(i);
				}
				return true;
			}
		}

		// Header: search field, gear, profile, then the window drag.
		if (left && searchBounds.contains(mouseX, mouseY)) {
			searchFocused = true;
			return true;
		}
		searchFocused = false;

		if (left && gearBounds.contains(mouseX, mouseY)) {
			openThemeModal();
			return true;
		}

		if (left && profileBounds.contains(mouseX, mouseY)) {
			// The profile badge opens the theme settings as well: it is the only
			// account-like surface in the design.
			openThemeModal();
			return true;
		}

		if (left) {
			for (Module.Category category : Module.Category.values()) {
				if (tabBounds.get(category).contains(mouseX, mouseY)) {
					if (category != activeCategory) {
						activeCategory = category;
						tabSwitch.reset();
						gridScroll = 0.0D;
					}
					return true;
				}
			}
		}

		if (left && headerBounds.contains(mouseX, mouseY)) {
			draggingWindow = true;
			windowDragX = (float) mouseX - windowX;
			windowDragY = (float) mouseY - windowY;
			return true;
		}

		// Module cards.
		for (Module module : visibleModules()) {
			boolean onDots = dotsBounds.containsKey(module) && dotsBounds.get(module).contains(mouseX, mouseY);
			boolean onSwitch = switchBounds.containsKey(module)
					&& switchBounds.get(module).contains(mouseX, mouseY);
			boolean onCard = module.getRowBounds().contains(mouseX, mouseY);

			if (!onCard && !onDots && !onSwitch) {
				continue;
			}

			if (left && onDots) {
				openModuleModal(module);
				return true;
			}
			if (left && onSwitch) {
				module.toggle();
				return true;
			}
			if (left) {
				// Clicking the card body toggles as well; that is the behaviour most
				// people expect from this layout.
				module.toggle();
				return true;
			}
			if (right) {
				openModuleModal(module);
				return true;
			}
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	/** Handles a click inside the open modal. */
	private boolean handleModalClick(double mouseX, double mouseY, int button) {
		boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
		boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;

		if (left && modalCloseBounds.contains(mouseX, mouseY)) {
			closeModal();
			return true;
		}

		Module module = modalIsTheme ? ModuleManager.getInstance().byName("Theme") : modalModule;
		if (module == null) {
			return false;
		}

		for (Setting<?> setting : module.getSettings()) {
			if (setting instanceof BooleanSetting booleanSetting) {
				if (booleanSetting.isBoundsHovered(mouseX, mouseY) && (left || right)) {
					booleanSetting.toggle();
					return true;
				}
			} else if (setting instanceof NumberSetting numberSetting) {
				if (left && numberSetting.isTrackHovered(mouseX, mouseY)) {
					activeSetting = numberSetting;
					numberSetting.setFromRatio(numberSetting.getTrackBounds().ratioX(mouseX));
					return true;
				}
				if (right && numberSetting.isBoundsHovered(mouseX, mouseY)) {
					numberSetting.reset();
					return true;
				}
			} else if (setting instanceof ColorSetting colorSetting) {
				if (colorSetting.getSwatchBounds().contains(mouseX, mouseY)) {
					if (left) {
						colorSetting.toggleExpanded();
						return true;
					}
					if (right) {
						colorSetting.reset();
						return true;
					}
				}
				if (left && colorSetting.isExpanded()) {
					for (int channel = 0; channel < ColorSetting.STRIP_COUNT; channel++) {
						if (colorSetting.getChannelBounds(channel).contains(mouseX, mouseY)) {
							activeSetting = colorSetting;
							activeChannel = channel;
							applyColorDrag(colorSetting, mouseX);
							return true;
						}
					}
				}
			}
		}

		return false;
	}

	/** Dock behaviour: tabs, HUD drag mode, theme, reset, save. */
	private void handleDockClick(int index) {
		switch (index) {
			case 0 -> {
				// Cycle the category tabs.
				Module.Category[] categories = Module.Category.values();
				int next = (activeCategory.ordinal() + 1) % categories.length;
				activeCategory = categories[next];
				tabSwitch.reset();
				gridScroll = 0.0D;
			}
			case 1 -> HudLayout.get().toggleDragMode();
			case 2 -> openThemeModal();
			case 3 -> resetHud();
			case 4 -> ConfigManager.save();
			default -> {
			}
		}
	}

	private void openModuleModal(Module module) {
		modalModule = module;
		modalIsTheme = false;
		modalScroll = 0.0F;
		draggingModal = false;
	}

	private void openThemeModal() {
		modalModule = null;
		modalIsTheme = true;
		modalScroll = 0.0F;
		draggingModal = false;
	}

	private void closeModal() {
		modalModule = null;
		modalIsTheme = false;
		draggingModal = false;
		activeSetting = null;
		activeChannel = -1;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		mouseX = toLayoutX(mouseX);
		mouseY = toLayoutY(mouseY);

		if (draggingModal) {
			modalBounds.x = (float) mouseX - modalDragX;
			modalBounds.y = (float) mouseY - modalDragY;
			return true;
		}

		if (draggingWindow) {
			MinecraftClient client = MinecraftClient.getInstance();
			float screenWidth = client.getWindow().getScaledWidth();
			float screenHeight = client.getWindow().getScaledHeight();

			windowX = (float) mouseX - windowDragX;
			windowY = (float) mouseY - windowDragY;

			float margin = 60.0F;
			windowX = Math.max(-WINDOW_WIDTH + margin, Math.min(windowX, screenWidth - margin));
			windowY = Math.max(0.0F, Math.min(windowY, screenHeight - DOCK_HEIGHT - 20.0F));
			dockY = windowY + WINDOW_HEIGHT + DOCK_GAP;
			return true;
		}

		if (activeSetting instanceof NumberSetting numberSetting) {
			numberSetting.setFromRatio(numberSetting.getTrackBounds().ratioX(mouseX));
			return true;
		}
		if (activeSetting instanceof ColorSetting colorSetting) {
			applyColorDrag(colorSetting, mouseX);
			return true;
		}

		return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		draggingModal = false;
		draggingWindow = false;
		activeSetting = null;
		activeChannel = -1;
		return super.mouseReleased(toLayoutX(mouseX), toLayoutY(mouseY), button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		mouseX = toLayoutX(mouseX);
		mouseY = toLayoutY(mouseY);

		if (verticalAmount == 0.0D) {
			return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		}

		if ((modalModule != null || modalIsTheme) && modalBounds.contains(mouseX, mouseY)) {
			modalScroll = (float) clampScroll(modalScroll - verticalAmount * 12.0D,
					modalContentHeight, modalViewHeight);
			return true;
		}

		if (gridBounds.contains(mouseX, mouseY)) {
			gridScroll = clampScroll(gridScroll - verticalAmount * 16.0D,
					gridContentHeight, gridBounds.height);
			return true;
		}

		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	/** Applies a horizontal drag to the active colour channel. */
	private void applyColorDrag(ColorSetting color, double mouseX) {
		switch (activeChannel) {
			case 0 -> color.setHsb(color.getHueBounds().ratioX(mouseX),
					color.getSaturation(), color.getBrightness());
			case 1 -> color.setHsb(color.getHue(),
					color.getSaturationBounds().ratioX(mouseX), color.getBrightness());
			case 2 -> color.setHsb(color.getHue(), color.getSaturation(),
					color.getBrightnessBounds().ratioX(mouseX));
			case 3 -> color.setAlpha((int) (color.getAlphaBounds().ratioX(mouseX) * 255.0F));
			default -> {
			}
		}
	}

	@Override
	public boolean charTyped(char chr, int modifiers) {
		if (searchFocused && !Character.isISOControl(chr) && searchQuery.length() < 24) {
			searchQuery.append(chr);
			gridScroll = 0.0D;
			return true;
		}
		return super.charTyped(chr, modifiers);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			// ESC closes the modal first and only then the screen.
			if (modalModule != null || modalIsTheme) {
				closeModal();
			} else {
				close();
			}
			return true;
		}

		if (searchFocused && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
			if (searchQuery.length() > 0) {
				searchQuery.deleteCharAt(searchQuery.length() - 1);
			}
			return true;
		}

		if (keyCode == GLFW.GLFW_KEY_ENTER && searchFocused) {
			searchFocused = false;
			return true;
		}

		// Right Shift is left to the registered keybind in the tick handler: handling it
		// here as well would close the screen and let the same press reopen it.
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void close() {
		// Persist whatever the session changed before leaving.
		ConfigManager.save();
		MinecraftClient.getInstance().setScreen(null);
	}
}
