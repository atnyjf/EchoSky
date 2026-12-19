package echosky.mixin;
import net.minecraft.client.renderer.feature.submit.TranslucentSubmit;
import org.spongepowered.asm.mixin.Mixin;
/** Lets our 3D text join the game's see-through stage, which only takes this type. */
@Mixin(targets = "net.minecraft.client.renderer.feature.CustomFeatureRenderer$Submit")
public abstract class CustomSubmitMixin implements TranslucentSubmit {
    @Override public float distanceToCameraSq() { return 0; }
}
