package echosky.mixin;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.commands.RenderPass;
import echosky.*;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Shadow @Final private RenderSystem.AutoStorageIndexBuffer quadIndices;
    @Shadow private void renderStars(RenderPass pass, float brightness, PoseStack pose) {}
    @Shadow private void renderSunMoonAndStars(RenderPass pass, PoseStack pose, float sun, float moon, float star, MoonPhase phase, float rain, float stars) {}

    @Inject(method = "prepare", at = @At("HEAD"))
    private void echosky$prepare(SkyRenderState s, CallbackInfo ci) { EchoSky.skyPrepare(); }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void echosky$render(SkyRenderState s, RenderPass pass, Vector4f fog, CallbackInfo ci) {
        if (s.skybox != DimensionType.Skybox.OVERWORLD || !Skies.active()) return;
        try {
            if (!Skies.drawDome(pass, quadIndices)) return;
            PoseStack pose = new PoseStack();
            if (Skies.sun() > .5f) renderSunMoonAndStars(pass, pose, s.sunAngle, s.moonAngle, s.starAngle, s.moonPhase, s.rainBrightness, s.starBrightness);
            float stars = Skies.stars();
            if (stars > .02f) {
                pose.rotateDegrees(Axis.YP, -90);
                pose.rotateDegrees(Axis.XP, Skies.time() * .25f);
                renderStars(pass, stars, pose);
            }
            ci.cancel();
        } catch (Throwable t) { EchoSky.skyFail(t); }
    }
}
