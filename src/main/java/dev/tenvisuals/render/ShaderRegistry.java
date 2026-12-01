package dev.tenvisuals.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

import java.nio.FloatBuffer;

/**
 * Registry and driver for the Ten Visuals custom GLSL core shaders.
 *
 * <h2>How custom core shaders work in 1.21.4</h2>
 * Since 1.21.2 shaders are no longer raw files bound through
 * {@code RenderSystem.setShader(() -> id)}. Instead every program is described by a
 * JSON definition under {@code assets/<namespace>/shaders/core/} and referenced by a
 * {@link ShaderProgramKey} (identifier + vertex format + {@link Defines}), which the
 * vanilla {@code ShaderLoader} compiles and caches on demand.
 *
 * <p>{@code ShaderProgramKeys.register(...)} is <b>private</b> in 1.21.4, so mods cannot
 * add their own entry to the vanilla key list. The supported route - used here - is to
 * construct a {@link ShaderProgramKey} directly and hand it to
 * {@link RenderSystem#setShader(ShaderProgramKey)}, which resolves the key through
 * {@code MinecraftClient.getShaderLoader()} and returns the compiled program.
 *
 * <h2>Uniforms</h2>
 * Uniforms declared in the JSON definition are exposed on the compiled program via
 * {@link ShaderProgram#getUniform(String)}; values are written to the returned
 * {@link GlUniform} and uploaded when the buffer is drawn.
 *
 * <p>This is an optional single-pass alternative to the layered CPU glow in
 * {@link Render2DUtil}; the menu and HUD do not depend on it.
 */
public final class ShaderRegistry {

	private ShaderRegistry() {
	}

	/** Shader definition path: {@code assets/tenvisuals/shaders/core/rounded_rect.json}. */
	public static final Identifier ROUNDED_RECT_ID = Identifier.of("tenvisuals", "core/rounded_rect");

	/**
	 * Key for the rounded-rect / glow program. Declared with the POSITION_COLOR format
	 * so it is drop-in compatible with the {@link Render2DUtil} geometry.
	 */
	public static final ShaderProgramKey ROUNDED_RECT = new ShaderProgramKey(
			ROUNDED_RECT_ID, VertexFormats.POSITION_COLOR, Defines.EMPTY);

	/**
	 * Binds the custom program and returns it, or {@code null} when the shader could not
	 * be compiled (for example a resource-pack conflict). Callers fall back to the CPU
	 * path in that case.
	 */
	public static ShaderProgram bindRoundedRect() {
		try {
			return RenderSystem.setShader(ROUNDED_RECT);
		} catch (Throwable throwable) {
			// A broken shader must never crash the client; the layered CPU glow in
			// Render2DUtil remains available as a fallback.
			return null;
		}
	}

	/**
	 * Single-pass rounded rectangle drawn with the SDF fragment shader.
	 *
	 * @return {@code true} when the shader path was used
	 */
	public static boolean roundedRectSdf(DrawContext context, float x, float y, float width, float height,
										 float radius, float softness, int color) {
		if (width <= 0.0F || height <= 0.0F) {
			return false;
		}

		ShaderProgram program = bindRoundedRect();
		if (program == null) {
			return false;
		}

		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		try {
			writeFloats(program, "RectSize", width, height);
			writeFloats(program, "Radius", radius, radius, radius, radius);
			writeFloats(program, "Softness", softness);
			writeFloats(program, "GlowStrength", 0.0F);

			BufferBuilder buffer = Tessellator.getInstance()
					.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

			float a = ((color >>> 24) & 0xFF) / 255.0F;
			float r = ((color >>> 16) & 0xFF) / 255.0F;
			float g = ((color >>> 8) & 0xFF) / 255.0F;
			float b = (color & 0xFF) / 255.0F;

			// A single quad; the SDF trims it into a rounded shape per fragment.
			buffer.vertex(matrix, x, y, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x, y + height, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x + width, y + height, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x + width, y, 0.0F).color(r, g, b, a);

			BufferRenderer.drawWithGlobalProgram(buffer.end());
			return true;
		} catch (Throwable throwable) {
			return false;
		} finally {
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
		}
	}

	/** Single-pass soft glow around a rectangle, using the shader's glow branch. */
	public static boolean glowSdf(DrawContext context, float x, float y, float width, float height,
								  float radius, float falloff, float strength, int color) {
		if (width <= 0.0F || height <= 0.0F) {
			return false;
		}

		ShaderProgram program = bindRoundedRect();
		if (program == null) {
			return false;
		}

		Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		try {
			float pad = falloff * 3.0F;

			writeFloats(program, "RectSize", width + pad * 2.0F, height + pad * 2.0F);
			writeFloats(program, "Radius", radius, radius, radius, radius);
			writeFloats(program, "Softness", falloff);
			writeFloats(program, "GlowStrength", strength);

			BufferBuilder buffer = Tessellator.getInstance()
					.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

			float a = ((color >>> 24) & 0xFF) / 255.0F;
			float r = ((color >>> 16) & 0xFF) / 255.0F;
			float g = ((color >>> 8) & 0xFF) / 255.0F;
			float b = (color & 0xFF) / 255.0F;

			// Padded quad so the glow has room to fall off outside the shape.
			buffer.vertex(matrix, x - pad, y - pad, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x - pad, y + height + pad, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x + width + pad, y + height + pad, 0.0F).color(r, g, b, a);
			buffer.vertex(matrix, x + width + pad, y - pad, 0.0F).color(r, g, b, a);

			BufferRenderer.drawWithGlobalProgram(buffer.end());
			return true;
		} catch (Throwable throwable) {
			return false;
		} finally {
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableBlend();
		}
	}

	// ------------------------------------------------------------------
	// Uniform helpers
	// ------------------------------------------------------------------

	/*
	 * Uniform values are written through the float buffer exposed by GlUniform and then
	 * uploaded explicitly.
	 *
	 * This is deliberate: in Yarn 1.21.4 the only tagged setters on GlUniform are
	 * set(int, float), set(List, int) and set(ShaderProgramDefinition.Uniform). The many
	 * convenience overloads exist in the class file but are not mapped by Yarn, so they
	 * are not callable by name in a mod. getFloatData() is mapped; the upload entry point
	 * is reachable through reflection.
	 */

	private static void writeFloats(ShaderProgram program, String name, float... values) {
		GlUniform uniform = program.getUniform(name);
		if (uniform == null) {
			// The shader may omit a uniform if the compiler optimised it away.
			return;
		}

		FloatBuffer data = uniform.getFloatData();
		if (data == null) {
			return;
		}

		int capacity = Math.min(values.length, data.capacity());
		for (int i = 0; i < capacity; i++) {
			data.put(i, values[i]);
		}

		// uploadFloats() is not exposed by the Yarn mappings, so reach it reflectively.
		try {
			java.lang.reflect.Method uploadFloats = GlUniform.class.getDeclaredMethod("uploadFloats");
			uploadFloats.setAccessible(true);
			uploadFloats.invoke(uniform);
		} catch (ReflectiveOperationException exception) {
			// No reflective access to the upload entry point: leave the buffer as-is.
		}
	}
}
