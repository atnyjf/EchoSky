package echosky.mixin;
import echosky.EchoSky;
import net.minecraft.client.gui.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Hud.class)
public class HudMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void echosky$hud(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta, CallbackInfo ci) { EchoSky.hud(g); }
}
