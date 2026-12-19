package echosky.mixin;
import echosky.*;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.*;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void echosky$fog(Camera camera, int dist, DeltaTracker delta, float dark, ClientLevel level, boolean boss, CallbackInfoReturnable<FogData> cir) {
        if (!Skies.active() || !Config.get.fog || camera.getFogType() != FogType.NONE || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
        int c = Skies.current().rgb(2);
        cir.getReturnValue().color.set((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1f);
    }
}
