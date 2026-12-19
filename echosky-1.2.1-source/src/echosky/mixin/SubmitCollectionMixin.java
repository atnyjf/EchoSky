package echosky.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import echosky.World3D;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.phase.*;
import net.minecraft.client.renderer.feature.submit.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(SubmitNodeCollection.class)
public class SubmitCollectionMixin {
    @Shadow @Final public TranslucentFeatureRenderPhase seeThrough;
    // See-through text crashes in the normal transparent stage when "improved transparency" is on.
    @WrapOperation(method = "submitCustomGeometry", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/phase/SimpleFeatureRenderPhase;submit(Lnet/minecraft/client/renderer/feature/submit/SubmitNode;)V"))
    private void echosky$seeThrough(SimpleFeatureRenderPhase phase, SubmitNode node, Operation<Void> original) {
        if (World3D.submittingSeeThrough && node instanceof TranslucentSubmit t) seeThrough.submit(t);
        else original.call(phase, node);
    }
}
