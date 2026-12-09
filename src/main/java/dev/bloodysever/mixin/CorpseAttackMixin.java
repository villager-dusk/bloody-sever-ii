package dev.bloodysever.mixin;

import java.util.List;
import dev.bloodysever.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=AttackAnimation.class,remap=false)
public abstract class CorpseAttackMixin {
    @Inject(method="begin",at=@At("RETURN"))
    private void startCorpseSwing(LivingEntityPatch<?> patch,CallbackInfo ci){if(!patch.getOriginal().level().isClientSide)CorpseCuts.begin(patch.getOriginal());}
    @Inject(method="getPlaySpeed",at=@At("RETURN"),cancellable=true)
    private void cuttingPause(LivingEntityPatch<?> patch,yesman.epicfight.api.animation.types.DynamicAnimation animation,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> ci){ci.setReturnValue(ci.getReturnValueF()*HitStop.factor(patch.getOriginal(),animation.getAccessor()));}
}
