package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

/**
 * Item Swap - shows what the player just switched to, in hand and off hand.
 *
 * <p>The module remembers the item in each slot and only lights a row up when it
 * changes, so the card doubles as a "last swap" indicator for PvP: a fresh swap is
 * drawn in the accent colour and fades back to muted after a few seconds.
 */
public class ItemSwapModule extends AbstractHudModule {

	private final BooleanSetting trackOffhand =
			register(new BooleanSetting("Offhand", "Also watch the off hand", true));
	private final NumberSetting highlightSeconds =
			register(new NumberSetting("Highlight", "Seconds a swap stays highlighted", 3.0D, 1.0D, 10.0D, 0.5D));

	/** Last seen item names, used to detect a swap. */
	private String mainName = "";
	private String offName = "";

	/** When each slot last changed, in milliseconds. */
	private long mainChangedAt;
	private long offChangedAt;

	public ItemSwapModule() {
		super("Item Swap", "Shows the item you just switched to", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.CENTER;
	}

	@Override
	public void onTick() {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null) {
			return;
		}

		long now = System.currentTimeMillis();

		String currentMain = nameOf(client.player.getEquippedStack(EquipmentSlot.MAINHAND));
		if (!currentMain.equals(mainName)) {
			mainName = currentMain;
			mainChangedAt = now;
		}

		if (trackOffhand.get()) {
			String currentOff = nameOf(client.player.getEquippedStack(EquipmentSlot.OFFHAND));
			if (!currentOff.equals(offName)) {
				offName = currentOff;
				offChangedAt = now;
			}
		}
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

		long now = System.currentTimeMillis();
		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float textScale = 0.9F * scale;
		float pad = HudRenderer.pad(scale);

		int rows = trackOffhand.get() ? 2 : 1;
		String[] labels = new String[rows];
		String[] values = new String[rows];
		int[] colours = new int[rows];

		labels[0] = "Main";
		values[0] = mainName.isEmpty() ? "-" : mainName;
		colours[0] = highlight(now, mainChangedAt, settings);

		if (rows > 1) {
			labels[1] = "Off";
			values[1] = offName.isEmpty() ? "-" : offName;
			colours[1] = highlight(now, offChangedAt, settings);
		}

		float contentWidth = 0.0F;
		for (int i = 0; i < rows; i++) {
			float rowWidth = Render2DUtil.textWidth(labels[i]) + Render2DUtil.textWidth(values[i]);
			contentWidth = Math.max(contentWidth, rowWidth);
		}

		float width = contentWidth * textScale + pad * 2.0F + 34.0F * scale;
		float height = cardHeight(scale, rows);
		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		float y = HudRenderer.header(context, cardX, cardY, width, scale, "Item Swap", alpha);

		for (int i = 0; i < rows; i++) {
			y = HudRenderer.row(context, cardX, y, width, scale, labels[i], values[i], colours[i], alpha);
		}
	}

	/** Accent colour right after a swap, muted once the highlight window ends. */
	private int highlight(long now, long changedAt, HudSettings settings) {
		long window = (long) (highlightSeconds.get() * 1000.0D);
		long age = changedAt == 0L ? Long.MAX_VALUE : now - changedAt;
		if (age >= window) {
			return settings.getMuted();
		}
		float freshness = 1.0F - (age / (float) window);
		return Render2DUtil.lerpColor(settings.getMuted(), settings.accentColor(), freshness);
	}

	/** Display name of a stack, or an empty string for an empty slot. */
	private static String nameOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "";
		}
		return stack.getName().getString();
	}
}