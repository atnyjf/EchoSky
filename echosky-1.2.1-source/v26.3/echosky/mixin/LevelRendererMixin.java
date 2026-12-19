package echosky.mixin;
import echosky.EchoSky;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Shadow @Final private LevelRenderState levelRenderState;
    @Inject(method = "render", at = @At("HEAD"))
    private void echosky$clouds(CallbackInfo ci) { levelRenderState.cloudColor = echosky.Skies.cloud(levelRenderState.cloudColor); }
    @Inject(method = "submitFeatures", at = @At("TAIL"))
    private void echosky$lyrics(LevelRenderState state, SubmitNodeCollector out, boolean outline, CallbackInfo ci) { EchoSky.world(out, state.cameraRenderState); }
}
