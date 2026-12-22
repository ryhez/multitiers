package com.multitiers.client.glass;

//? if >=1.21.6 {
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? if <26.3 {
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
//?} else {
/*import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
*///?}
//? if <26.2 {
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.OptionalInt;
//?}
//? if <26.1 {
import com.mojang.blaze3d.platform.DepthTestFunction;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
*///?}
//? if >=26.1 <26.3 {
/*import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.textures.GpuSampler;
*///?}
//? if 26.2 {
/*import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
*///?}
//? if >=26.2
//import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Glass for the deferred GUI renderer (1.21.6 and later). Each shape is one GUI quad with its own shader.
 * The background is copied and blurred by {@link #capture} in the middle of the GUI pass, before the
 * first glass quad is drawn.
 */
public final class GlassRenderer {
    private GlassRenderer() {}

    private static final String NAMESPACE = "multitiers";
    private static final Logger LOGGER = LoggerFactory.getLogger("MultiTiers glass");

    /** Blur textures are 1/2 and 1/4 of the window: soft, while the world behind stays recognizable. */
    private static final int BLUR_LEVELS = 2;
    /** Sizes travel as short vertex attributes, so they are scaled to keep fractions. */
    private static final float FIXED = 8;

    //? if <26.2 {
    private static final VertexFormat FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV0", VertexFormatElement.UV0)
            .add("UV1", VertexFormatElement.UV1)
            .add("UV2", VertexFormatElement.UV2)
            .add("Normal", VertexFormatElement.NORMAL)
            .padding(1)
            .build();
    //?} else {
    /*private static final VertexFormat FORMAT = DefaultVertexFormat.ENTITY; // the same six attributes
    *///?}

    private static final RenderPipeline SHAPE = shapePipeline();
    private static final RenderPipeline BLUR_DOWN = blurPipeline("down");
    private static final RenderPipeline BLUR_UP = blurPipeline("up");

    private static RenderPipeline shapePipeline() {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/glass"))
                .withVertexShader(id("core/glass"))
                .withFragmentShader(id("core/glass"));
        //? if <26.2 {
        builder.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withSampler("Sampler0")
                .withSampler("Sampler1")
                .withVertexFormat(FORMAT, VertexFormat.Mode.QUADS);
        //?} else {
        /*builder.withBindGroupLayout(sampler(sampler(BindGroupLayout.builder()
                        .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                        .withUniform("Projection", UniformType.UNIFORM_BUFFER), "Sampler0"), "Sampler1").build())
                .withVertexBinding(0, FORMAT)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
        *///?}
        //? if <26.1 {
        builder.withBlend(BlendFunction.TRANSLUCENT)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false);
        //?} else
        //builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
        return builder.build();
    }

    private static RenderPipeline blurPipeline(String step) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/glass_blur_" + step))
                .withVertexShader(id("core/glass_blur"))
                .withFragmentShader(id("core/glass_blur_" + step));
        //? if <26.2 {
        builder.withSampler("Sampler0")
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
        //?} else {
        /*builder.withBindGroupLayout(sampler(BindGroupLayout.builder(), "Sampler0").build())
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
        *///?}
        //? if <26.1 {
        builder.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false);
        //?} else
        //builder.withColorTargetState(ColorTargetState.DEFAULT);
        return builder.build();
    }

    //? if 26.2 {
    /*private static BindGroupLayout.Builder sampler(BindGroupLayout.Builder layout, String name) { return layout.withSampler(name); }
    *///?} else if >=26.3 {
    /*private static BindGroupLayout.Builder sampler(BindGroupLayout.Builder layout, String name) {
        return layout.withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER);
    }
    *///?}

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }

    private record Layer(GpuTexture texture, GpuTextureView view) {}

    /** The sharp copy of the frame, then the blur levels from large to small; null while released. */
    private static Layer[] layers;
    private static TextureSetup setup;
    private static boolean active;
    private static boolean failed;
    private static boolean logged;

    static boolean active() { return active; }

    static void begin(GuiGraphics ctx) {
        active = false;
        if (failed) return;
        try {
            // Cached by the game; checked every frame because a resource reload compiles again.
            for (RenderPipeline pipeline : new RenderPipeline[]{SHAPE, BLUR_DOWN, BLUR_UP}) {
                if (!compiled(pipeline)) {
                    warn("shader " + pipeline.getLocation() + " did not compile", null);
                    return;
                }
            }
            RenderTarget main = mainTarget();
            if (layers == null || layers[0].texture().getWidth(0) != main.width || layers[0].texture().getHeight(0) != main.height) {
                release();
                allocate(main.width, main.height);
            }
            // Everything submitted before this point is behind the glass.
            ctx.nextStratum();
            try {
                ctx.blurBeforeThisStratum();
            } catch (IllegalStateException alreadyRequested) {
                // Another mod asked for the blur earlier in this frame; capture() runs at that point instead.
            }
            active = true;
        } catch (Throwable error) {
            fail(error);
        }
    }

    private static boolean compiled(RenderPipeline pipeline) {
        //? if <26.3 {
        return RenderSystem.getDevice().precompilePipeline(pipeline).isValid();
        //?} else
        //return RenderSystem.getCompiledPipelineNullable(pipeline) != null;
    }

    private static RenderTarget mainTarget() {
        //? if <26.2 {
        return Minecraft.getInstance().getMainRenderTarget();
        //?} else
        //return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }

    private static void allocate(int width, int height) throws ReflectiveOperationException {
        GpuDevice device = RenderSystem.getDevice();
        Layer[] made = new Layer[1 + BLUR_LEVELS];
        for (int i = 0; i < made.length; i++) {
            GpuTexture texture = device.createTexture(NAMESPACE + " glass " + i,
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                    /*? if <26.2 {*/TextureFormat.RGBA8/*?} else {*//*GpuFormat.RGBA8_UNORM*//*?}*/, Math.max(1, width >> i), Math.max(1, height >> i), 1, 1);
            //? if <26.1 {
            if (!Samplers.SEPARATE) {
                texture.setTextureFilter(FilterMode.LINEAR, false);
                texture.setAddressMode(AddressMode.CLAMP_TO_EDGE);
            }
            //?}
            made[i] = new Layer(texture, device.createTextureView(texture));
        }
        layers = made;
        setup = Samplers.setup(made[0].view(), made[1].view());
    }

    static void release() {
        active = false;
        if (layers == null) return;
        Layer[] old = layers;
        layers = null;
        setup = null;
        // The current frame may still hold these textures, so they are closed once the GPU is done with it.
        RenderSystem.queueFencedTask(() -> {
            for (Layer layer : old) {
                layer.view().close();
                layer.texture().close();
            }
        });
    }

    /** Called where the game blurs the frame; returns true when the glass took this frame's blur. */
    public static boolean capture() {
        if (!active) return false;
        active = false;
        if (layers == null) return false;
        try {
            RenderTarget main = mainTarget();
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToTexture(main.getColorTexture(), layers[0].texture(), 0, 0, 0, 0, 0,
                    layers[0].texture().getWidth(0), layers[0].texture().getHeight(0));
            for (int i = 1; i <= BLUR_LEVELS; i++) blur(encoder, BLUR_DOWN, layers[i - 1], layers[i]);
            for (int i = BLUR_LEVELS; i > 1; i--) blur(encoder, BLUR_UP, layers[i], layers[i - 1]);
            return true;
        } catch (Throwable error) {
            fail(error);
            return false;
        }
    }

    private static void blur(CommandEncoder encoder, RenderPipeline pipeline, Layer from, Layer to) throws ReflectiveOperationException {
        try (RenderPass pass = encoder.createRenderPass(() -> NAMESPACE + " glass blur", to.view(),
                /*? if <26.2 {*/OptionalInt/*?} else {*//*Optional*//*?}*/.empty())) {
            //? if <26.3 {
            pass.setPipeline(pipeline);
            //?} else
            //pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            Samplers.bind(pass, "Sampler0", from.view());
            // Before 1.21.9 a draw without a vertex buffer throws; the shader does not read it.
            //? if <1.21.9
            //pass.setVertexBuffer(0, RenderSystem.getQuadVertexBuffer());
            //? if <26.2 {
            pass.draw(0, 3);
            //?} else
            //pass.draw(3, 1, 0, 0);
        }
    }

    static void draw(GuiGraphics ctx, float x, float y, float w, float h, float radius, int tint, Glass.Style style) {
        if (!active || w <= 0 || h <= 0) return;
        GlassCanvas canvas = (GlassCanvas) (Object) ctx;
        Shape shape = new Shape(new Matrix3x2f(ctx.pose()), x, y, w, h, Math.min(radius, Math.min(w, h) / 2),
                tint, style, setup, canvas.glass$scissor());
        if (shape.bounds() != null) canvas.glass$submit(shape);
    }

    private static void fail(Throwable error) {
        failed = true;
        active = false;
        warn("rendering failed", error);
    }

    private static void warn(String reason, Throwable error) {
        if (logged) return;
        logged = true;
        LOGGER.error("Glass is off, screens use a flat fill: {}", reason, error);
    }

    private record Shape(Matrix3x2f pose, float x, float y, float w, float h, float radius, int tint, Glass.Style style,
                         TextureSetup textureSetup, ScreenRectangle scissorArea, ScreenRectangle bounds)
            implements GuiElementRenderState {
        Shape(Matrix3x2f pose, float x, float y, float w, float h, float radius, int tint, Glass.Style style,
              TextureSetup setup, ScreenRectangle scissor) {
            this(pose, x, y, w, h, radius, tint, style, setup, scissor, bounds(pose, x, y, w, h, margin(style), scissor));
        }

        /** Room around the shape for its shadow and the antialiased edge. */
        private static float margin(Glass.Style style) { return 1 + style.shadow() * 1.5f; }

        private static ScreenRectangle bounds(Matrix3x2f pose, float x, float y, float w, float h, float m, ScreenRectangle scissor) {
            // shortcut: assumes the pose only moves and scales, upgrade if a rotated screen needs glass
            Vector2f a = pose.transformPosition(x - m, y - m, new Vector2f());
            Vector2f b = pose.transformPosition(x + w + m, y + h + m, new Vector2f());
            int left = (int) Math.floor(a.x), top = (int) Math.floor(a.y);
            ScreenRectangle area = new ScreenRectangle(left, top, (int) Math.ceil(b.x) - left, (int) Math.ceil(b.y) - top);
            return scissor == null ? area : scissor.intersection(area);
        }

        @Override public RenderPipeline pipeline() { return SHAPE; }

        //? if >=1.21.9 {
        @Override public void buildVertices(VertexConsumer out) {
            float z = 0;
        //?} else
        //@Override public void buildVertices(VertexConsumer out, float z) {
            float m = margin(style);
            float hw = w / 2, hh = h / 2;
            vertex(out, z, -hw - m, -hh - m);
            vertex(out, z, -hw - m, hh + m);
            vertex(out, z, hw + m, hh + m);
            vertex(out, z, hw + m, -hh - m);
        }

        private void vertex(VertexConsumer out, float z, float localX, float localY) {
            Vector2f p = pose.transformPosition(x + w / 2 + localX, y + h / 2 + localY, new Vector2f());
            out.addVertex(p.x, p.y, z).setColor(tint).setUv(localX, localY)
                    .setUv1(Math.round(w / 2 * FIXED), Math.round(h / 2 * FIXED))
                    .setUv2(Math.round(radius * FIXED), style.shadow())
                    .setNormal(style.frost(), style.refraction(), style.rim());
        }
    }

    //? if <26.1 {
    /**
     * 1.21.11 moved filtering from textures to separate sampler objects. One jar runs on both sides of that
     * change, so the newer calls are found by their types (names differ between a dev run and a real game).
     */
    private static final class Samplers {
        private static final Constructor<?> SETUP = TextureSetup.class.getDeclaredConstructors()[0];
        static final boolean SEPARATE = SETUP.getParameterCount() == 6;
        private static Object linear;
        private static Method bind;

        static TextureSetup setup(GpuTextureView first, GpuTextureView second) throws ReflectiveOperationException {
            if (!SEPARATE) return (TextureSetup) SETUP.newInstance(first, second, null);
            return (TextureSetup) SETUP.newInstance(first, second, null, linear(), linear(), null);
        }

        static void bind(RenderPass pass, String name, GpuTextureView view) throws ReflectiveOperationException {
            if (!SEPARATE) {
                pass.bindSampler(name, view);
                return;
            }
            if (bind == null) bind = find(RenderPass.class, void.class, String.class, GpuTextureView.class, SETUP.getParameterTypes()[3]);
            bind.invoke(pass, name, view, linear());
        }

        private static Object linear() throws ReflectiveOperationException {
            if (linear == null) {
                Method create = find(GpuDevice.class, SETUP.getParameterTypes()[3], AddressMode.class, AddressMode.class,
                        FilterMode.class, FilterMode.class, int.class, OptionalDouble.class);
                linear = create.invoke(RenderSystem.getDevice(), AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            return linear;
        }

        private static Method find(Class<?> owner, Class<?> result, Class<?>... parameters) throws NoSuchMethodException {
            for (Method method : owner.getMethods()) {
                if (method.getReturnType() == result && java.util.Arrays.equals(method.getParameterTypes(), parameters)) return method;
            }
            throw new NoSuchMethodException(owner.getName() + " returning " + result.getName());
        }
    }
    //?} else {
    /*private static final class Samplers {
        private static GpuSampler linear;

        private static GpuSampler linear() {
            if (linear == null) {
                linear = RenderSystem.getDevice().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            return linear;
        }

        static TextureSetup setup(GpuTextureView first, GpuTextureView second) {
            return TextureSetup.doubleTexture(first, linear(), second, linear());
        }

        static void bind(RenderPass pass, String name, GpuTextureView view) {
            //? if <26.3 {
            pass.bindTexture(name, view, linear());
            //?} else
            //pass.setUniform(name, view, linear());
        }
    }
    *///?}
}
//?}
