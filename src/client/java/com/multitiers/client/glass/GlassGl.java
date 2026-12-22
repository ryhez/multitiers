package com.multitiers.client.glass;

//? if <1.21.6 {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Glass for the immediate GUI renderer (1.21-1.21.5). The game's own shader and texture classes changed in
// almost every one of these versions, so this talks to OpenGL directly and puts back all state it changes:
// the game caches that state and would otherwise skip calls it needs.
final class GlassGl {
    private GlassGl() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("MultiTiers glass");
    private static final String SHADERS = "/assets/multitiers/shaders/core/";
    // The sharp copy of the frame, then the blur levels at 1/2 and 1/4 of the window.
    private static final int LAYERS = 3;

    private static final int[] textures = new int[LAYERS];
    private static final int[] framebuffers = new int[LAYERS];
    private static int target;
    private static int vertexArray;
    private static int shape, blurDown, blurUp;
    private static int uScreen, uCenter, uHalfSize, uScale, uMargin, uTint, uShape, uStyle;
    private static int width, height;
    private static boolean active;
    private static boolean failed;

    static boolean active() { return active; }

    static void begin(GuiGraphics ctx) {
        active = false;
        if (failed) return;
        ctx.flush(); // Everything drawn before this point is behind the glass.
        State state = new State();
        try {
            if (shape == 0) compile();
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (textures[0] == 0 || width != main.width || height != main.height) {
                deleteTextures();
                allocate(main.width, main.height);
            }
            int color = MainColor.texture(main);
            GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, target);
            GL33C.glFramebufferTexture2D(GL33C.GL_FRAMEBUFFER, GL33C.GL_COLOR_ATTACHMENT0, GL33C.GL_TEXTURE_2D, color, 0);
            GL33C.glActiveTexture(GL33C.GL_TEXTURE0);
            GL33C.glBindSampler(0, 0);
            GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, textures[0]);
            GL33C.glCopyTexSubImage2D(GL33C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            GL33C.glDisable(GL33C.GL_BLEND);
            GL33C.glDisable(GL33C.GL_SCISSOR_TEST);
            prepare();
            for (int i = 1; i < LAYERS; i++) blur(blurDown, i - 1, i);
            for (int i = LAYERS - 1; i > 1; i--) blur(blurUp, i, i - 1);
            active = true;
        } catch (Throwable error) {
            fail(error);
        } finally {
            state.restore();
        }
    }

    static void draw(GuiGraphics ctx, float x, float y, float w, float h, float radius, int tint, Glass.Style style) {
        if (!active || w <= 0 || h <= 0) return;
        ctx.flush(); // Keeps the order of earlier fills and text.
        ScreenRectangle clip = ((GlassCanvas) (Object) ctx).glass$scissor();
        State state = new State();
        try {
            Window window = Minecraft.getInstance().getWindow();
            float gui = (float) window.getGuiScale();
            // shortcut: assumes the pose only moves and scales, upgrade if a rotated screen needs glass
            Matrix4f pose = ctx.pose().last().pose();
            Vector3f center = pose.transformPosition(x + w / 2, y + h / 2, 0, new Vector3f());
            GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, target);
            GL33C.glViewport(0, 0, width, height);
            if (clip == null) {
                GL33C.glDisable(GL33C.GL_SCISSOR_TEST);
            } else {
                GL33C.glEnable(GL33C.GL_SCISSOR_TEST);
                GL33C.glScissor((int) (clip.left() * gui), (int) (height - clip.bottom() * gui),
                        Math.max(0, (int) (clip.width() * gui)), Math.max(0, (int) (clip.height() * gui)));
            }
            GL33C.glEnable(GL33C.GL_BLEND);
            GL33C.glBlendFuncSeparate(GL33C.GL_SRC_ALPHA, GL33C.GL_ONE_MINUS_SRC_ALPHA, GL33C.GL_ONE, GL33C.GL_ONE_MINUS_SRC_ALPHA);
            prepare();
            for (int i = 0; i < 2; i++) {
                GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + i);
                GL33C.glBindSampler(i, 0);
                GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, textures[i]);
            }
            GL33C.glUseProgram(shape);
            GL33C.glUniform2f(uScreen, width / gui, height / gui);
            GL33C.glUniform2f(uCenter, center.x, center.y);
            GL33C.glUniform2f(uHalfSize, w / 2, h / 2);
            GL33C.glUniform2f(uScale, pose.m00(), pose.m11());
            // Room around the shape for its shadow and the antialiased edge.
            GL33C.glUniform1f(uMargin, 1 + style.shadow() * 1.5f);
            GL33C.glUniform4f(uTint, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, (tint >>> 24) / 255f);
            GL33C.glUniform2f(uShape, Math.min(radius, Math.min(w, h) / 2), style.shadow());
            GL33C.glUniform3f(uStyle, style.frost(), style.refraction(), style.rim());
            GL33C.glDrawArrays(GL33C.GL_TRIANGLE_STRIP, 0, 4);
        } catch (Throwable error) {
            fail(error);
        } finally {
            state.restore();
        }
    }

    static void release() {
        active = false;
        deleteTextures();
    }

    private static void prepare() {
        GL33C.glDisable(GL33C.GL_DEPTH_TEST);
        GL33C.glDisable(GL33C.GL_CULL_FACE);
        GL33C.glColorMask(true, true, true, true);
        GL33C.glBindVertexArray(vertexArray);
    }

    private static void blur(int program, int from, int to) {
        GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, framebuffers[to]);
        GL33C.glViewport(0, 0, Math.max(1, width >> to), Math.max(1, height >> to));
        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, textures[from]);
        GL33C.glUseProgram(program);
        GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, 3);
    }

    private static void allocate(int newWidth, int newHeight) {
        width = newWidth;
        height = newHeight;
        target = GL33C.glGenFramebuffers();
        GL33C.glActiveTexture(GL33C.GL_TEXTURE0);
        for (int i = 0; i < LAYERS; i++) {
            textures[i] = GL33C.glGenTextures();
            GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, textures[i]);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MIN_FILTER, GL33C.GL_LINEAR);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MAG_FILTER, GL33C.GL_LINEAR);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_WRAP_S, GL33C.GL_CLAMP_TO_EDGE);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_WRAP_T, GL33C.GL_CLAMP_TO_EDGE);
            GL33C.glTexImage2D(GL33C.GL_TEXTURE_2D, 0, GL33C.GL_RGBA8, Math.max(1, width >> i), Math.max(1, height >> i), 0,
                    GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            framebuffers[i] = GL33C.glGenFramebuffers();
            GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, framebuffers[i]);
            GL33C.glFramebufferTexture2D(GL33C.GL_FRAMEBUFFER, GL33C.GL_COLOR_ATTACHMENT0, GL33C.GL_TEXTURE_2D, textures[i], 0);
        }
    }

    private static void deleteTextures() {
        if (textures[0] == 0) return;
        GL33C.glDeleteFramebuffers(target);
        GL33C.glDeleteFramebuffers(framebuffers);
        GL33C.glDeleteTextures(textures);
        textures[0] = 0;
    }

    private static void compile() throws IOException {
        blurDown = program("glass_blur.vsh", "glass_blur_down.fsh");
        blurUp = program("glass_blur.vsh", "glass_blur_up.fsh");
        int made = program("glass_quad.vsh", "glass.fsh");
        GL33C.glUseProgram(made);
        GL33C.glUniform1i(GL33C.glGetUniformLocation(made, "Sampler1"), 1);
        uScreen = GL33C.glGetUniformLocation(made, "Screen");
        uCenter = GL33C.glGetUniformLocation(made, "Center");
        uHalfSize = GL33C.glGetUniformLocation(made, "HalfSize");
        uScale = GL33C.glGetUniformLocation(made, "Scale");
        uMargin = GL33C.glGetUniformLocation(made, "Margin");
        uTint = GL33C.glGetUniformLocation(made, "Tint");
        uShape = GL33C.glGetUniformLocation(made, "Shape");
        uStyle = GL33C.glGetUniformLocation(made, "Style");
        vertexArray = GL33C.glGenVertexArrays();
        shape = made;
    }

    private static int program(String vertex, String fragment) throws IOException {
        int program = GL33C.glCreateProgram();
        int[] shaders = {shader(GL33C.GL_VERTEX_SHADER, vertex), shader(GL33C.GL_FRAGMENT_SHADER, fragment)};
        for (int shader : shaders) GL33C.glAttachShader(program, shader);
        GL33C.glLinkProgram(program);
        for (int shader : shaders) GL33C.glDeleteShader(shader);
        if (GL33C.glGetProgrami(program, GL33C.GL_LINK_STATUS) == 0)
            throw new IllegalStateException(vertex + " + " + fragment + ": " + GL33C.glGetProgramInfoLog(program));
        return program;
    }

    private static int shader(int type, String file) throws IOException {
        String source;
        try (InputStream in = GlassGl.class.getResourceAsStream(SHADERS + file)) {
            if (in == null) throw new IOException("missing " + SHADERS + file);
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int shader = GL33C.glCreateShader(type);
        GL33C.glShaderSource(shader, source);
        GL33C.glCompileShader(shader);
        if (GL33C.glGetShaderi(shader, GL33C.GL_COMPILE_STATUS) == 0)
            throw new IllegalStateException(file + ": " + GL33C.glGetShaderInfoLog(shader));
        return shader;
    }

    // Logged once: nothing runs after the first failure.
    private static void fail(Throwable error) {
        failed = true;
        active = false;
        LOGGER.error("Glass is off, screens use a flat fill", error);
    }

    // 1.21.5 replaced the texture id with a texture object. One jar runs on both sides of that change,
    // so the object is found by its place in the class (names differ between a dev run and a real game).
    private static final class MainColor {
        private static Field field;
        private static Method id;

        static int texture(RenderTarget main) throws ReflectiveOperationException {
            if (field == null) {
                try {
                    return main.getColorTextureId();
                } catch (NoSuchMethodError since1_21_5) {
                    for (Field candidate : RenderTarget.class.getDeclaredFields()) {
                        Class<?> type = candidate.getType();
                        if (type.isPrimitive() || type.isEnum() || type == String.class) continue;
                        field = candidate; // The colour texture is declared before the depth texture.
                        break;
                    }
                    field.setAccessible(true);
                    for (Method method : field.get(main).getClass().getDeclaredMethods()) {
                        if (method.getReturnType() == int.class && method.getParameterCount() == 0) id = method;
                    }
                    id.setAccessible(true);
                }
            }
            return (int) id.invoke(field.get(main));
        }
    }

    private static final class State {
        private static final int[] SWITCHES = {GL33C.GL_BLEND, GL33C.GL_DEPTH_TEST, GL33C.GL_CULL_FACE, GL33C.GL_SCISSOR_TEST};

        private final boolean[] enabled = new boolean[SWITCHES.length];
        private final int[] viewport = new int[4], scissor = new int[4], texture = new int[2], sampler = new int[2];
        private final boolean[] mask = new boolean[4];
        private final int program = GL33C.glGetInteger(GL33C.GL_CURRENT_PROGRAM);
        private final int vertexArray = GL33C.glGetInteger(GL33C.GL_VERTEX_ARRAY_BINDING);
        private final int drawBuffer = GL33C.glGetInteger(GL33C.GL_DRAW_FRAMEBUFFER_BINDING);
        private final int readBuffer = GL33C.glGetInteger(GL33C.GL_READ_FRAMEBUFFER_BINDING);
        private final int unit = GL33C.glGetInteger(GL33C.GL_ACTIVE_TEXTURE);
        private final int srcRgb = GL33C.glGetInteger(GL33C.GL_BLEND_SRC_RGB), dstRgb = GL33C.glGetInteger(GL33C.GL_BLEND_DST_RGB);
        private final int srcAlpha = GL33C.glGetInteger(GL33C.GL_BLEND_SRC_ALPHA), dstAlpha = GL33C.glGetInteger(GL33C.GL_BLEND_DST_ALPHA);

        State() {
            for (int i = 0; i < SWITCHES.length; i++) enabled[i] = GL33C.glIsEnabled(SWITCHES[i]);
            GL33C.glGetIntegerv(GL33C.GL_VIEWPORT, viewport);
            GL33C.glGetIntegerv(GL33C.GL_SCISSOR_BOX, scissor);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer colors = stack.malloc(4);
                GL33C.glGetBooleanv(GL33C.GL_COLOR_WRITEMASK, colors);
                for (int i = 0; i < 4; i++) mask[i] = colors.get(i) != 0;
            }
            for (int i = 0; i < 2; i++) {
                GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + i);
                texture[i] = GL33C.glGetInteger(GL33C.GL_TEXTURE_BINDING_2D);
                sampler[i] = GL33C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            }
            GL33C.glActiveTexture(unit);
        }

        void restore() {
            for (int i = 0; i < SWITCHES.length; i++) {
                if (enabled[i]) GL33C.glEnable(SWITCHES[i]);
                else GL33C.glDisable(SWITCHES[i]);
            }
            GL33C.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GL33C.glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
            GL33C.glColorMask(mask[0], mask[1], mask[2], mask[3]);
            for (int i = 0; i < 2; i++) {
                GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + i);
                GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, texture[i]);
                GL33C.glBindSampler(i, sampler[i]);
            }
            GL33C.glActiveTexture(unit);
            GL33C.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GL33C.glUseProgram(program);
            GL33C.glBindVertexArray(vertexArray);
            GL33C.glBindFramebuffer(GL33C.GL_DRAW_FRAMEBUFFER, drawBuffer);
            GL33C.glBindFramebuffer(GL33C.GL_READ_FRAMEBUFFER, readBuffer);
        }
    }
}
*///?}
