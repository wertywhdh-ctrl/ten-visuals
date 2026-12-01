package dev.tenvisuals.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;

/**
 * Low level 3D geometry helper for Ten Visuals (Minecraft 1.21.4 / Yarn).
 *
 * <p>World-space modules (JumpCircles, Trails) share the same submit path as the 2D
 * kit: {@code Tessellator.getInstance().begin(DrawMode, VertexFormat)} returns a
 * {@link BufferBuilder}, vertices are written through the
 * {@link net.minecraft.client.render.VertexConsumer} contract and the finished buffer
 * is uploaded with {@link BufferRenderer#drawWithGlobalProgram}.
 *
 * <p>{@link #setup()} binds the vanilla {@link ShaderProgramKeys#POSITION_COLOR} core
 * shader and enables the blend, depth and cull state translucent geometry needs;
 * {@link #restore()} puts the renderer back the way the entity pass expects it.
 * Callers are responsible for pushing the camera translation onto the matrix stack.
 */
public final class Render3DUtil {

	private Render3DUtil() {
	}

	/** Binds the core shader and the state 3D translucent geometry needs. */
	public static void setup() {
		RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();
		RenderSystem.enableDepthTest();
		// Translucent geometry must not write depth, or the ribbons clip each other.
		RenderSystem.depthMask(false);
	}

	/** Restores the state the rest of the world pass expects. */
	public static void restore() {
		RenderSystem.depthMask(true);
		RenderSystem.enableCull();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
	}

	/** Opens a {@code POSITION_COLOR} buffer in the requested draw mode. */
	public static BufferBuilder begin(VertexFormat.DrawMode mode) {
		return Tessellator.getInstance().begin(mode, VertexFormats.POSITION_COLOR);
	}

	/** Uploads a finished buffer through the currently bound core shader. */
	public static void draw(BufferBuilder buffer) {
		BufferRenderer.drawWithGlobalProgram(buffer.end());
	}

	/** Emits one world-space vertex carrying an ARGB color. */
	public static void vertex(BufferBuilder buffer, Matrix4f matrix,
							  double x, double y, double z, int color) {
		float a = ((color >>> 24) & 0xFF) / 255.0F;
		float r = ((color >>> 16) & 0xFF) / 255.0F;
		float g = ((color >>> 8) & 0xFF) / 255.0F;
		float b = (color & 0xFF) / 255.0F;
		buffer.vertex(matrix, (float) x, (float) y, (float) z).color(r, g, b, a);
	}
}
