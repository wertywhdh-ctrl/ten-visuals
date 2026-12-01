package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.HudAnchor;
import dev.tenvisuals.hud.HudRenderer;
import dev.tenvisuals.hud.HudSettings;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.render.Render2DUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Coordinates+ - position, dimension, biome, facing and the matching
 * coordinates on the other side of a Nether portal.
 *
 * <p>Everything is read from the local player each frame: the dimension comes
 * from the world registry key, the biome from the biome at the player's block
 * position, and the facing is derived from the yaw in whole quadrants, so no
 * extra helpers or mappings are needed. The portal conversion is the usual rule
 * of a factor of eight between the Overworld and the Nether.
 */
public class CoordinatesPlusModule extends AbstractHudModule {

	private final BooleanSetting showBiome =
			register(new BooleanSetting("Biome", "Show the biome name", true));
	private final BooleanSetting showFacing =
			register(new BooleanSetting("Facing", "Show the direction you face", true));
	private final BooleanSetting portalCoords =
			register(new BooleanSetting("Portal coords", "Show the equivalent nether/overworld position", true));

	public CoordinatesPlusModule() {
		super("Coordinates+", "Position, dimension, biome and portal coordinates", Category.HUD);
	}

	@Override
	public HudAnchor hudAnchor() {
		return HudAnchor.BOTTOM_LEFT;
	}

	@Override
	public void onRender(DrawContext context, float delta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.getWindow() == null || client.player == null || client.world == null) {
			return;
		}

		float alpha = HudRenderer.alpha(this);
		if (alpha <= 0.02F) {
			return;
		}

		HudSettings settings = HudSettings.get();
		float scale = settings.getScale();
		float textScale = 0.78F * scale;
		float pad = HudRenderer.pad(scale);

		ClientPlayerEntity player = client.player;
		World world = client.world;

		int x = (int) Math.floor(player.getX());
		int y = (int) Math.floor(player.getY());
		int z = (int) Math.floor(player.getZ());

		boolean nether = world.getRegistryKey() == World.NETHER;
		String dimension = dimensionName(world);

		int rows = 0;
		String[] labels = new String[5];
		String[] values = new String[5];
		int[] colours = new int[5];

		labels[rows] = "XYZ";
		values[rows] = x + " / " + y + " / " + z;
		colours[rows] = settings.accentColor();
		rows++;

		labels[rows] = "Dim";
		values[rows] = dimension;
		colours[rows] = settings.getText();
		rows++;

		if (showBiome.get()) {
			labels[rows] = "Biome";
			values[rows] = biomeName(world, player.getBlockPos());
			colours[rows] = settings.getText();
			rows++;
		}

		if (showFacing.get()) {
			labels[rows] = "Facing";
			values[rows] = facing(player.getYaw());
			colours[rows] = settings.getText();
			rows++;
		}

		if (portalCoords.get()) {
			labels[rows] = nether ? "Overworld" : "Nether";
			values[rows] = nether
					? (x * 8) + " / " + (z * 8)
					: (x / 8) + " / " + (z / 8);
			colours[rows] = settings.accentTwo();
			rows++;
		}

		float contentWidth = 0.0F;
		for (int i = 0; i < rows; i++) {
			float rowWidth = Render2DUtil.textWidth(labels[i]) + Render2DUtil.textWidth(values[i]);
			contentWidth = Math.max(contentWidth, rowWidth);
		}

		float width = contentWidth * textScale + pad * 2.0F + 40.0F * scale;
		float height = cardHeight(scale, rows);
		float[] position = layout(width, height);
		float cardX = position[0];
		float cardY = position[1];

		HudRenderer.card(context, cardX, cardY, width, height, radius(), alpha);
		float y0 = HudRenderer.header(context, cardX, cardY, width, scale, "Position", alpha);

		for (int i = 0; i < rows; i++) {
			y0 = HudRenderer.row(context, cardX, y0, width, scale, labels[i], values[i],
					colours[i], alpha);
		}
	}

	/** Short human readable dimension name. */
	private static String dimensionName(World world) {
		var key = world.getRegistryKey().getValue();
		String path = key == null ? "" : key.getPath();
		return switch (path) {
			case "the_nether" -> "Nether";
			case "the_end" -> "End";
			default -> "Overworld";
		};
	}

	/** Path of the biome at the given position, e.g. {@code plains}. */
	private static String biomeName(World world, BlockPos pos) {
		try {
			return world.getBiome(pos)
					.getKey()
					.map(key -> key.getValue().getPath())
					.orElse("?");
		} catch (Throwable throwable) {
			return "?";
		}
	}

	/**
	 * Facing as a compass quadrant. Minecraft yaw runs clockwise from south, so
	 * 0 is south, 90 is west, 180 is north and 270 is east.
	 */
	private static String facing(float yaw) {
		float normalised = yaw % 360.0F;
		if (normalised < 0.0F) {
			normalised += 360.0F;
		}
		if (normalised < 45.0F || normalised >= 315.0F) {
			return "South (+Z)";
		}
		if (normalised < 135.0F) {
			return "West (-X)";
		}
		if (normalised < 225.0F) {
			return "North (-Z)";
		}
		return "East (+X)";
	}
}