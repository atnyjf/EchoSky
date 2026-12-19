package echosky.mixin;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import echosky.*;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import org.joml.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Shadow @Final private RenderSystem.AutoStorageIndexBuffer quadIndices;
    @Shadow private void renderStars(RenderPass pass, float brightness, PoseStack pose) {}
    @Unique private boolean echosky$drawn;

    @Inject(method = "render", at = @At("HEAD"))
    private void echosky$prepare(GpuBufferSlice fog, SkyRenderState s, CallbackInfo ci) { echosky$drawn = false; EchoSky.skyPrepare(); }
    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void echosky$dome(RenderPass pass, Vector3fc color, CallbackInfo ci) {
        if (!Skies.active()) return;
        try { if (Skies.drawDome(pass, quadIndices)) { echosky$drawn = true; ci.cancel(); } } catch (Throwable t) { EchoSky.skyFail(t); }
    }
    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void echosky$sunrise(RenderPass pass, PoseStack pose, float angle, Vector4fc color, CallbackInfo ci) { if (echosky$drawn) ci.cancel(); }
    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void echosky$dark(RenderPass pass, CallbackInfo ci) { if (echosky$drawn) ci.cancel(); }
    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void echosky$stars(RenderPass pass, PoseStack pose, float sun, float moon, float star, MoonPhase phase, float rain, float stars, CallbackInfo ci) {
        if (!echosky$drawn) return;
        float amount = Skies.stars();
        if (amount > .02f) {
            PoseStack own = new PoseStack();
            own.rotateDegrees(Axis.YP, -90);
            own.rotateDegrees(Axis.XP, Skies.time() * .25f);
            renderStars(pass, amount, own);
        }
        if (Skies.sun() <= .5f) ci.cancel(); // day skies keep the normal sun and moon
    }
}
