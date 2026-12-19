package echosky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.Identifier;

/** Everything that differs between game versions. This one is for 26.3. */
class Platform {
    private static final RenderPipeline DOME = RenderPipeline.builder()
            .withLocation("pipeline/echosky_dome").withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color").withFragmentShader("core/position_color")
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS).build();
    private static class Tex extends AbstractTexture {
        Tex(Identifier id, int w, int h, int mips) {
            texture = RenderSystem.getDevice().createTexture(id::toString, 5, GpuFormat.RGBA8_UNORM, w, h, 1, mips);
            textureView = RenderSystem.getDevice().createTextureView(texture);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, mips > 1);
        }
    }
    static void domePipeline(RenderPass pass) { pass.setPipeline(RenderSystem.getCompiledPipeline(DOME)); }
    static GpuTexture texture(Identifier id, int w, int h) { return texture(id, w, h, 1); }
    static GpuTexture texture(Identifier id, int w, int h, int mips) {
        Tex t = new Tex(id, w, h, mips);
        Minecraft.getInstance().getTextureManager().register(id, t);
        return t.getTexture();
    }
    static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, float u, float v, int w, int h, int sw, int sh, int tw, int th, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, sw, sh, tw, th, color);
    }
}
