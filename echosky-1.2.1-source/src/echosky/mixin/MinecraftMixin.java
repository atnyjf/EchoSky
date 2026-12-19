package echosky.mixin;
import echosky.EchoSky;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void echosky$tick(CallbackInfo ci) { EchoSky.tick((Minecraft) (Object) this); }
}
