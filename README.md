# Ten Visuals

Visual client for **Minecraft 1.21.4** (Fabric, Java 21), built around three pieces:
a 2D renderer with rounded shapes and glow, an animated two-color theme, and a
Pulse-style ClickGUI opened with **Right Shift**.

## Requirements

| Tool | Version |
| --- | --- |
| Java (JDK) | 21 |
| Minecraft | 1.21.4 |
| Fabric Loader | 0.16.14 |
| Fabric API | 0.114.0+1.21.4 |
| Yarn mappings | 1.21.4+build.8 |

All mod versions live in [`gradle.properties`](gradle.properties).

**Gradle itself is not required** — the Gradle wrapper is committed, so it
downloads Gradle 8.12 on first use. The only prerequisite is a JDK 21 on your
`PATH` (or a `JAVA_HOME`) pointing at it.

## Build

Windows (PowerShell / cmd):

```powershell
.\gradlew.bat build
```

Linux / macOS:

```bash
./gradlew build
```

The wrapper downloads Gradle 8.12 into `~/.gradle/wrapper/dists` the first time,
so the initial build needs an internet connection. The jar then appears in
`build/libs/tenvisuals-1.0.0.jar`; drop it together with **Fabric API** into
`.minecraft/mods` on a Fabric 1.21.4 profile.

### Run the dev client

Windows:

```powershell
.\gradlew.bat runClient
```

Linux / macOS:

```bash
./gradlew runClient
```

Loom downloads and remaps Minecraft on the first run, so expect a few minutes.

### Useful Gradle flags

If a build stalls on a locked cache or your IDE holds files open:

```
.\gradlew.bat build --no-daemon --no-watch-fs
```

`build.gradle` pins Loom `1.9.2`, which is the Loom line matching the 1.21.4
toolchain.

## Architecture

```
dev.tenvisuals
├── TenVisualsClient            entrypoint: keybind, HUD hook, client tick
├── render
│   ├── Render2DUtil       rounded rects, gradients, outlines, glow, color maths
│   ├── ShaderRegistry     custom GLSL program + uniform binding
│   └── Bounds             screen-space rectangle for hit testing
├── theme
│   └── ThemeManager       two-color animated accent gradient
├── module
│   ├── Module             base module + Category enum
│   ├── Setting            generic setting base
│   ├── ModuleManager      registry, tick and render dispatch
│   ├── settings           BooleanSetting, NumberSetting, ColorSetting
│   └── modules
│       └── WatermarkModule  name + FPS + ping badge with animated border
└── gui
    └── ClickGuiScreen     Pulse-style ClickGUI
```

### Render2DUtil

Rendering goes through the vanilla 1.21.4 buffer pipeline:

```java
BufferBuilder buffer = Tessellator.getInstance()
        .begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
buffer.vertex(matrix, x, y, 0.0F).color(r, g, b, a);
BufferRenderer.drawWithGlobalProgram(buffer.end());
```

Key points about 1.21.4 that the implementation accounts for:

* **Blending** — `GlStateManager` no longer exposes blend toggles; translucent
  geometry uses `RenderSystem.enableBlend()` + `RenderSystem.defaultBlendFunc()`
  and restores the state afterwards. The bound program is the vanilla
  `ShaderProgramKeys.POSITION_COLOR` core shader.
* **Shapes** — a rounded rectangle is built once as a perimeter path (straight
  runs plus tessellated arcs). The same path feeds both the filled triangle fan
  and the outline triangle strip, so fill and border line up exactly.
* **Glow** — `glow(...)` stacks progressively larger, fainter rounded rectangles
  (no framebuffer pass, no extra texture).

Public API:

| Method | Purpose |
| --- | --- |
| `roundedRect` | flat rounded fill |
| `roundedRectGradient` | per-corner colors (covers all gradients) |
| `roundedRectHorizontalGradient` / `roundedRectVerticalGradient` | gradient fill |
| `roundedOutline` / `roundedOutlineGradient` | border, optionally animated |
| `glow` / `shadow` | soft glow and drop shadow |
| `lerpColor` / `withAlpha` / `setAlpha` / `scaleRgb` | color maths |

### Custom GLSL shaders

`assets/tenvisuals/shaders/core/rounded_rect.{json,vsh,fsh}` implement a signed
distance field rounded box with an optional glow branch, so a rounded shape or a
glow can be drawn as **one quad in a single pass**

```java
ShaderRegistry.roundedRectSdf(context, x, y, w, h, radius, softness, color);
ShaderRegistry.glowSdf(context, x, y, w, h, radius, falloff, strength, color);
```

The JSON mirrors vanilla's `core/gui.json` uniform block, so the vanilla
`ShaderLoader` binds `ModelViewMat`, `ProjMat` and `ColorModulator`
automatically; `RectSize`, `Radius`, `Softness` and `GlowStrength` are set by
`ShaderRegistry`.

> **1.21.4 note.** `ShaderProgramKeys.register(...)` is **private**, and Fabric API
> 0.114.0+1.21.4 has no core-shader callback, so a mod cannot append its own key
> to the vanilla list. `ShaderRegistry` therefore constructs a `ShaderProgramKey`
> directly (public constructor) and hands it to
> `RenderSystem.setShader(ShaderProgramKey)`, which resolves the program through
> `MinecraftClient.getShaderLoader()`. Both methods are public in 1.21.4. If the
> program fails to compile, the calls return `false` and leave the GUI on the
> `Render2DUtil` path — a broken shader never crashes the client.

### ThemeManager

```java
ThemeManager theme = ThemeManager.getInstance();
theme.update();                       // once per frame
theme.setAnimationSpeed(0.35F);       // cycles per second, clamped to 0..3
int c = theme.accentAt(0.25F);        // sample the gradient at an offset
```

The accent is a two-color gradient swept by a triangle wave, so it flows back and
forth without a visible jump when the phase wraps. Sampling at different offsets
(border vs. title vs. status text) makes the whole UI tenvisuals as one wave. Colors
are ARGB ints, ready to pass to `Render2DUtil`.

### ClickGUI

* Opens and closes with **Right Shift** (registered as a rebindable keybind, so it
  also appears in the vanilla controls screen under "Ten Visuals").
* Dark translucent window with rounded corners, a soft accent glow, and an
  animated scale/alpha opening animation.
* Left column: modules grouped by category, with hover/selection states and a
  live accent dot for enabled modules.
* Right column: the selected module's settings — checkboxes, sliders and an
  inline hue/saturation/brightness/alpha color picker.
* Draggable by its header; the world keeps running behind it (`shouldPause()`
  returns `false`).

Hit testing reuses the rectangles painted during rendering (`Bounds`), so layout
maths exists in exactly one place.

### Watermark

The first module: a rounded badge in the top-left corner showing the client name,
FPS and ping. It slides in and fades with the module animation, samples the theme
gradient at different offsets for border and text, and draws an animated gradient
border. Its settings (FPS, ping, border, radius, opacity, glow) are exposed in the
ClickGUI.

## Verification status

The code was written against the **real** Yarn `1.21.4+build.8` mappings and the
vanilla 1.21.4 client jar: every Minecraft class, method and field used here was
checked against the mappings and the class file bytecode (including
`DrawContext.getMatrices().peek().getPositionMatrix()`, `Tessellator.begin`,
`BufferBuilder.end`, `RenderSystem.setShader(ShaderProgramKey)`, the
`onHudRender(DrawContext, RenderTickCounter)` signature, and `Screen`'s input
methods).

The full Loom build could **not** be executed in the authoring environment: the
JDK there cannot write into any directory (`Files.isWritable` is false even for
the system temp folder), which makes `zipfs` read-only and breaks Loom's
Minecraft jar merge with `ReadOnlyFileSystemException`. That is an environment
restriction, not a code problem — run `./gradlew build` on a normal machine to
produce the jar.