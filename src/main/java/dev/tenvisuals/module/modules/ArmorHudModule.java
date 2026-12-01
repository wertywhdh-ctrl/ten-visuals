package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * ArmorHUD - armour slots and their remaining durability, plus optionally the
 * item in the main hand.
 *
 * <p>Reads the four armour slots straight from the player entity, so it works on
 * any server without extra packets. Each row carries a durability bar that moves
 * from green to red, and the value column can show either a percentage or the
 * exact remaining/max figures. Empty slots are drawn as a dash so the card keeps
 * a stable height and can be positioned in the HUD editor.
 */
public class ArmorHudModule extends AbstractHudModule {

	private static final EquipmentSlot[] SLOTS = {
			EquipmentSlot.HEAD,
			EquipmentSlot.CHEST,
			EquipmentSlot.LEGS,
			EquipmentSlot.FEET
	};

	private static final String[] LABELS = {"Helm", "Chest", "Legs", "Boots"};

	private final BooleanSetting percentages =
			register(new BooleanSetting("Percent", "Show durability as a percentage", true));
	private final BooleanSetting names =
			register(new BooleanSetting("Names", "Show the item name for unbreakable items", false));
	private final BooleanSetting heldItem =
			register(new BooleanSetting("Held item", "Also list the item in the main hand", true));

	public ArmorHudModule() {
		super("ArmorHUD", "Armour durability readout", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.BOTTOM_RIGHT;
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
		PlayerEntity player = client.player;

		int slots = heldItem.get() ? 5 : 4;
		ItemStack[] stacks = new ItemStack[slots];
		String[] labels = new String[slots];

		for (int i = 0; i < 4; i++) {
			stacks[i] = player.getEquippedStack(SLOTS[i]);
			labels[i] = LABELS[i];
		}
		if (heldItem.get()) {
			stacks[4] = player.getEquippedStack(EquipmentSlot.MAINHAND);
			labels[4] = "Hand";
		}

		float textScale = 0.78F * scale;
		float pad = HudRenderer.pad(scale);

		// Build the value strings first: the card width depends on them.
		String[] values = new String[slots];
		float[] progress = new float[slots];
		int[] colours = new int[slots];
		float contentWidth = 0.0F;

		for (int i = 0; i < slots; i++) {
			ItemStack stack = stacks[i];
			float ratio = 0.0F;
			String value;

			if (stack == null || stack.isEmpty()) {
				value = "-";
			} else if (stack.isDamageable()) {
				int max = Math.max(1, stack.getMaxDamage());
				int left = Math.max(0, max - stack.getDamage());
				ratio = left / (float) max;
				value = percentages.get()
						? Math.round(ratio * 100.0F) + "%"
						: left + "/" + max;
				colours[i] = durabilityColour(ratio);
			} else {
				ratio = 1.0F;
				value = names.get() ? stack.getName().getString() : "ok";
				colours[i] = settings.accentColor();
			}

			if (colours[i] == 0) {
				colours[i] = settings.getMuted();
			}
			values[i] = value;
			progress[i] = ratio;

			float rowWidth = Render2DUtil.textWidth(labels[i]) + Render2DUtil.textWidth(value);
			contentWidth = Math.max(contentWidth, rowWidth);
		}

		float width = contentWidth * textScale + pad * 2.0F + 46.0F * scale;
		float height = cardHeight(scale, slots);
		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		float y = HudRenderer.header(context, cardX, cardY, width, scale, "Armor", alpha);

		for (int i = 0; i < slots; i++) {
			y = HudRenderer.barRow(context, cardX, y, width, scale, labels[i], values[i],
					colours[i], progress[i], alpha);
		}
	}

	/** Green for a fresh item, amber in the middle, red when it is about to break. */
	private static int durabilityColour(float ratio) {
		float clamped = Math.max(0.0F, Math.min(1.0F, ratio));
		if (clamped > 0.5F) {
			float t = (clamped - 0.5F) * 2.0F;
			return Render2DUtil.lerpColor(0xFFFFC24B, 0xFF3DDC84, t);
		}
		float t = clamped * 2.0F;
		return Render2DUtil.lerpColor(0xFFFF4D4D, 0xFFFFC24B, t);
	}
}