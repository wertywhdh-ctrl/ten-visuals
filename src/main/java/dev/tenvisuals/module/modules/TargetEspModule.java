package dev.tenvisuals.module.modules;

import dev.tenvisuals.hud.TargetTracker;
import dev.tenvisuals.module.Module;
import dev.tenvisuals.module.settings.BooleanSetting;
import dev.tenvisuals.module.settings.ColorSetting;
import dev.tenvisuals.module.settings.NumberSetting;
import dev.tenvisuals.render.Render3DUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Target ESP - two switchable styles for the entity under the crosshair.
 *
 * <h2>Ghosts</h2>
 * Full body ghosts, not dots: each one is a camera facing silhouette built from a round
 * head, a tapered body, two arms and three ragged tail wisps, with dark eyes and a pale
 * glow shell behind it. Three of them orbit the target, bobbing up and down and swaying.
 * They are about a block tall by default and can be scaled from the settings.
 *
 * <h2>Amethyst</h2>
 * Two rings of elongated crystal shards spin in opposite directions, one at the waist and
 * one near the shoulders with an opposite tilt. Each shard is a translucent octahedron
 * with glowing edges, and the whole ring expands and flashes while the target is hit.
 *
 * <p>Everything is drawn in the camera plane from {@code camera.getRotation()}, positions
 * are interpolated with {@code getLerpedPos(delta)} and translated by the camera position,
 * and the render state is restored in a {@code finally} block.
 */
public class TargetEspModule extends Module {

	private final BooleanSetting ghosts =
			register(new BooleanSetting("Ghosts", "Full body ghosts orbiting the target", true));
	private final BooleanSetting amethyst =
			register(new BooleanSetting("Amethyst", "Two spinning crystal rings", true));

	private final NumberSetting ghostCount =
			register(new NumberSetting("Ghosts count", "How many ghosts orbit", 3.0D, 1.0D, 8.0D, 1.0D));
	private final NumberSetting ghostSize =
			register(new NumberSetting("Ghost size", "Ghost height in blocks", 1.15D, 0.5D, 2.5D, 0.05D));
	private final NumberSetting ghostRadius =
			register(new NumberSetting("Ghost radius", "Orbit radius in blocks", 0.85D, 0.3D, 2.0D, 0.05D));
	private final NumberSetting shards =
			register(new NumberSetting("Shards", "Crystals per ring", 6.0D, 3.0D, 10.0D, 1.0D));

	private final BooleanSetting eyes =
			register(new BooleanSetting("Eyes", "Dark eyes on the ghosts", true));
	private final BooleanSetting rainbow =
			register(new BooleanSetting("Rainbow", "Cycle the colours over time", false));

	private final ColorSetting ghostColor =
			register(new ColorSetting("Ghost color", "Colour of the ghosts", 0xFFCDE9FF));
	private final ColorSetting amethystColor =
			register(new ColorSetting("Amethyst color", "Colour of the crystals", 0xFFB388FF));

	private final NumberSetting intensity =
			register(new NumberSetting("Intensity", "Overall brightness", 1.0D, 0.3D, 2.0D, 0.1D));

	public TargetEspModule() {
		super("Target ESP", "Ghosts or amethyst rings around the target", Category.VISUALS);
	}

	@Override
	public void onWorldRender(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.world == null || client.player == null) {
			return;
		}

		LivingEntity target = TargetTracker.current();
		if (target == null) {
			return;
		}

		float delta = context.tickCounter().getTickDelta(false);
		Vec3d camera = context.camera().getPos();
		Vec3d center = target.getLerpedPos(delta);
		Box box = target.getBoundingBox();

		float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
		float power = (float) intensity.get();
		float flash = target.hurtTime > 0 ? Math.min(1.0F, target.hurtTime / 6.0F) : 0.0F;

		Quaternionf cameraRotation = new Quaternionf(context.camera().getRotation());
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(cameraRotation);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(cameraRotation);

		double height = Math.max(0.6D, box.maxY - box.minY);
		double bottom = box.minY;
		double radius = Math.max(0.55D, (box.maxX - box.minX) * 0.75D);

		MatrixStack matrices = context.matrixStack();
		matrices.push();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f matrix = matrices.peek().getPositionMatrix();

		Render3DUtil.setup();
		try {
			if (ghosts.get()) {
				drawGhosts(matrix, center, bottom, height, radius, time,
						right, up, colour(ghostColor.get(), time), power);
			}
			if (amethyst.get()) {
				drawAmethyst(matrix, center, bottom, height, radius, time,
						shards.getInt(), colour(amethystColor.get(), time), power, flash);
			}
		} finally {
			Render3DUtil.restore();
		}

		matrices.pop();
	}

	// ------------------------------------------------------------------
	// Ghosts: full body silhouettes
	// ------------------------------------------------------------------

	private void drawGhosts(Matrix4f matrix, Vec3d center, double bottom, double height,
							double radius, float time, Vector3f right, Vector3f up,
							int baseColor, float power) {
		int count = ghostCount.getInt();
		float size = (float) ghostSize.get();
		double orbit = ghostRadius.get();

		BufferBuilder fill = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		BufferBuilder edges = Render3DUtil.begin(VertexFormat.DrawMode.LINES);

		for (int i = 0; i < count; i++) {
			double phase = time * 0.55 + i * (Math.PI * 2.0 / count);
			double x = center.x + Math.cos(phase) * orbit;
			double z = center.z + Math.sin(phase) * orbit;
			double y = bottom + height * 0.55 + Math.sin(time * 0.9 + i * 1.7) * height * 0.18;

			// Pale glow shell behind the body reads as a soul haze.
			ghostBody(fill, null, matrix, x, y, z, size * 1.45F,
					multiplyAlpha(baseColor, 0.16F * power), right, up, time, i, false);

			// The ghost itself.
			ghostBody(fill, edges, matrix, x, y, z, size,
					multiplyAlpha(baseColor, 0.70F * power), right, up, time, i, eyes.get());
		}

		Render3DUtil.draw(fill);
		Render3DUtil.draw(edges);
	}

	/**
	 * Emits one ghost in the camera plane. {@code s} is the height in blocks; everything
	 * else is derived from it, so the figure keeps its proportions at any size.
	 */
	private static void ghostBody(BufferBuilder fill, BufferBuilder edges, Matrix4f matrix,
								  double x, double y, double z, float s, int color,
								  Vector3f right, Vector3f up, float time, int seed, boolean withEyes) {
		float headRadius = 0.28F * s;
		float headY = 0.38F * s;
		float shoulderW = 0.30F * s;
		float hemW = 0.47F * s;
		float shoulderY = 0.12F * s;
		float hemY = -0.42F * s;
		float sway = (float) Math.sin(time * 2.2F + seed * 1.7F) * 0.05F * s;

		// Head: a fan of twelve triangles.
		for (int i = 0; i < 12; i++) {
			double a0 = i * (Math.PI * 2.0 / 12.0);
			double a1 = (i + 1) * (Math.PI * 2.0 / 12.0);

			local(fill, matrix, x, y, z, right, up, 0.0F, headY, color);
			local(fill, matrix, x, y, z, right, up,
					(float) Math.cos(a0) * headRadius, headY + (float) Math.sin(a0) * headRadius, color);
			local(fill, matrix, x, y, z, right, up,
					(float) Math.cos(a1) * headRadius, headY + (float) Math.sin(a1) * headRadius, color);
		}

		// Body: a trapezoid from the shoulders down to the hem, swaying sideways.
		localQuad(fill, matrix, x, y, z, right, up,
				-shoulderW, shoulderY, shoulderW, shoulderY,
				hemW + sway, hemY, -hemW + sway, hemY, color);

		// Arms: two small tapered flaps.
		localTriangle(fill, matrix, x, y, z, right, up,
				-shoulderW, shoulderY + 0.02F * s,
				-shoulderW - 0.22F * s, shoulderY - 0.10F * s,
				-shoulderW - 0.02F * s, shoulderY - 0.16F * s,
				multiplyAlpha(color, 0.85F));
		localTriangle(fill, matrix, x, y, z, right, up,
				shoulderW, shoulderY + 0.02F * s,
				shoulderW + 0.22F * s, shoulderY - 0.10F * s,
				shoulderW + 0.02F * s, shoulderY - 0.16F * s,
				multiplyAlpha(color, 0.85F));

		// Tail: three ragged wisps, fading downwards.
		for (int t = 0; t < 3; t++) {
			float offset = (t - 1) * 0.15F * s + sway;
			float halfW = 0.075F * s;
			float length = (0.20F + 0.06F * t) * s;

			localTriangle(fill, matrix, x, y, z, right, up,
					offset - halfW, hemY + 0.03F * s,
					offset + halfW, hemY + 0.03F * s,
					offset, hemY - length,
					multiplyAlpha(color, 0.6F));
		}

		// Eyes: two dark slits, drawn only on the solid pass.
		if (withEyes) {
			int dark = 0xE0101420;
			float eyeY = headY + 0.02F * s;
			float eyeW = 0.055F * s;
			float eyeH = 0.085F * s;
			float eyeOffset = 0.105F * s;

			localQuad(fill, matrix, x, y, z, right, up,
					-eyeOffset - eyeW, eyeY + eyeH, -eyeOffset + eyeW, eyeY + eyeH,
					-eyeOffset + eyeW, eyeY - eyeH, -eyeOffset - eyeW, eyeY - eyeH, dark);
			localQuad(fill, matrix, x, y, z, right, up,
					eyeOffset - eyeW, eyeY + eyeH, eyeOffset + eyeW, eyeY + eyeH,
					eyeOffset + eyeW, eyeY - eyeH, eyeOffset - eyeW, eyeY - eyeH, dark);
		}

		// Silhouette outline, only on the solid pass.
		if (edges != null) {
			int line = multiplyAlpha(color, 1.6F);
			for (int i = 0; i < 12; i++) {
				double a0 = i * (Math.PI * 2.0 / 12.0);
				double a1 = (i + 1) * (Math.PI * 2.0 / 12.0);
				local(edges, matrix, x, y, z, right, up,
						(float) Math.cos(a0) * headRadius, headY + (float) Math.sin(a0) * headRadius, line);
				local(edges, matrix, x, y, z, right, up,
						(float) Math.cos(a1) * headRadius, headY + (float) Math.sin(a1) * headRadius, line);
			}
			local(edges, matrix, x, y, z, right, up, -shoulderW, shoulderY, line);
			local(edges, matrix, x, y, z, right, up, hemW + sway, hemY, line);
			local(edges, matrix, x, y, z, right, up, shoulderW, shoulderY, line);
			local(edges, matrix, x, y, z, right, up, -hemW + sway, hemY, line);
		}
	}

	// ------------------------------------------------------------------
	// Amethyst: two rings of octahedral shards
	// ------------------------------------------------------------------

	private static void drawAmethyst(Matrix4f matrix, Vec3d center, double bottom, double height,
									 double radius, float time, int count, int baseColor,
									 float power, float flash) {
		float scale = 1.0F + flash * 0.35F;
		float brightness = 1.0F + flash * 0.8F;

		BufferBuilder fill = Render3DUtil.begin(VertexFormat.DrawMode.TRIANGLES);
		BufferBuilder edges = Render3DUtil.begin(VertexFormat.DrawMode.LINES);

		ring(fill, edges, matrix, center, bottom + height * 0.45, radius,
				count, time * 1.1F, 0.0F, scale, baseColor, power * brightness);

		ring(fill, edges, matrix, center, bottom + height * 0.85, radius * 0.78,
				Math.max(3, count - 1), -time * 1.45F, 0.55F, scale * 0.85F,
				baseColor, power * brightness * 0.9F);

		Render3DUtil.draw(fill);
		Render3DUtil.draw(edges);
	}

	private static void ring(BufferBuilder fill, BufferBuilder edges, Matrix4f matrix,
							 Vec3d center, double y, double radius,
							 int count, float rotation, float tilt,
							 float scale, int baseColor, float power) {
		for (int i = 0; i < count; i++) {
			double angle = rotation + i * (Math.PI * 2.0 / count);
			double x = center.x + Math.cos(angle) * radius;
			double z = center.z + Math.sin(angle) * radius;
			double yy = y + Math.sin(angle * 2.0 + tilt) * radius * 0.18;

			crystal(fill, edges, matrix, x, yy, z, angle, scale, baseColor, power);
		}
	}

	/** One translucent octahedron with glowing edges. */
	private static void crystal(BufferBuilder fill, BufferBuilder edges, Matrix4f matrix,
								double x, double y, double z, double angle,
								float scale, int baseColor, float power) {
		float width = 0.10F * scale;
		float half = 0.20F * scale;
		float tip = 0.34F * scale;

		double[] eqX = new double[4];
		double[] eqZ = new double[4];
		for (int i = 0; i < 4; i++) {
			double a = angle + i * (Math.PI / 2.0);
			eqX[i] = x + Math.cos(a) * width;
			eqZ[i] = z + Math.sin(a) * width;
		}

		double topY = y + tip;
		double bottomY = y - half;

		int topColor = multiplyAlpha(baseColor, 0.55F * power);
		int bottomColor = multiplyAlpha(baseColor, 0.25F * power);
		int glowEdge = multiplyAlpha(baseColor, 1.0F * power);

		for (int i = 0; i < 4; i++) {
			int next = (i + 1) % 4;

			Render3DUtil.vertex(fill, matrix, x, topY, z, topColor);
			Render3DUtil.vertex(fill, matrix, eqX[i], y, eqZ[i], topColor);
			Render3DUtil.vertex(fill, matrix, eqX[next], y, eqZ[next], topColor);

			Render3DUtil.vertex(fill, matrix, x, bottomY, z, bottomColor);
			Render3DUtil.vertex(fill, matrix, eqX[next], y, eqZ[next], bottomColor);
			Render3DUtil.vertex(fill, matrix, eqX[i], y, eqZ[i], bottomColor);

			Render3DUtil.vertex(edges, matrix, x, topY, z, glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);

			Render3DUtil.vertex(edges, matrix, x, bottomY, z, glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);

			Render3DUtil.vertex(edges, matrix, eqX[i], y, eqZ[i], glowEdge);
			Render3DUtil.vertex(edges, matrix, eqX[next], y, eqZ[next], glowEdge);
		}
	}

	// ------------------------------------------------------------------
	// Camera-plane helpers
	// ------------------------------------------------------------------

	/** Emits a point given in camera-plane coordinates. */
	private static void local(BufferBuilder buffer, Matrix4f matrix, double x, double y, double z,
							  Vector3f right, Vector3f up, float r, float u, int color) {
		Render3DUtil.vertex(buffer, matrix,
				x + right.x * r + up.x * u,
				y + right.y * r + up.y * u,
				z + right.z * r + up.z * u, color);
	}

	private static void localQuad(BufferBuilder buffer, Matrix4f matrix, double x, double y, double z,
								  Vector3f right, Vector3f up,
								  float ax, float ay, float bx, float by,
								  float cx, float cy, float dx, float dy, int color) {
		local(buffer, matrix, x, y, z, right, up, ax, ay, color);
		local(buffer, matrix, x, y, z, right, up, bx, by, color);
		local(buffer, matrix, x, y, z, right, up, cx, cy, color);

		local(buffer, matrix, x, y, z, right, up, ax, ay, color);
		local(buffer, matrix, x, y, z, right, up, cx, cy, color);
		local(buffer, matrix, x, y, z, right, up, dx, dy, color);
	}

	private static void localTriangle(BufferBuilder buffer, Matrix4f matrix, double x, double y, double z,
									  Vector3f right, Vector3f up,
									  float ax, float ay, float bx, float by,
									  float cx, float cy, int color) {
		local(buffer, matrix, x, y, z, right, up, ax, ay, color);
		local(buffer, matrix, x, y, z, right, up, bx, by, color);
		local(buffer, matrix, x, y, z, right, up, cx, cy, color);
	}

	private static int multiplyAlpha(int color, float factor) {
		int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
		return (alpha << 24) | (color & 0x00FFFFFF);
	}

	private int colour(int base, float time) {
		if (!rainbow.get()) {
			return base;
		}
		int hue = (int) ((time * 90.0F) % 360.0F);
		int rgb = java.awt.Color.HSBtoRGB(hue / 360.0F, 0.72F, 1.0F);
		return (base & 0xFF000000) | (rgb & 0x00FFFFFF);
	}
}