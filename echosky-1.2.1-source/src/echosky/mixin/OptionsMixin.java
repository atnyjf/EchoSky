package echosky.mixin;
import echosky.EchoSky;
import java.util.Arrays;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Options.class)
public class OptionsMixin {
    @Shadow @Final @Mutable public KeyMapping[] keyMappings;
    @Inject(method = "load()V", at = @At("HEAD"))
    private void echosky$keys(CallbackInfo ci) {
        KeyMapping[] add = EchoSky.keys();
        if (keyMappings == null || Arrays.asList(keyMappings).contains(add[0])) return;
        KeyMapping[] all = Arrays.copyOf(keyMappings, keyMappings.length + add.length);
        System.arraycopy(add, 0, all, keyMappings.length, add.length);
        keyMappings = all;
    }
}
