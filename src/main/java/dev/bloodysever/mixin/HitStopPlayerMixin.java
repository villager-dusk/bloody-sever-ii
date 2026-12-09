package dev.bloodysever.mixin;
import dev.bloodysever.HitStop;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Constant-speed skills can override getPlaySpeed; pause the animation clock itself. */
@Mixin(value=AnimationPlayer.class,remap=false)
public abstract class HitStopPlayerMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void cutPause(LivingEntityPatch<?> patch,CallbackInfo ci){var player=(AnimationPlayer)(Object)this;if(HitStop.factor(patch.getOriginal(),player.getAnimation())<1){float time=player.getElapsedTime();player.setElapsedTime(time,time);ci.cancel();}}
}
