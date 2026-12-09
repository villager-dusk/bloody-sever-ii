package dev.bloodysever.mixin;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Event 60 is exclusively the vanilla white death poof. Keep removal/loot/XP intact. */
@Mixin(value=LivingEntity.class,remap=false)
public abstract class DeathParticlesMixin {
    @Inject(method={"handleEntityEvent(B)V","m_7822_(B)V"},at=@At("HEAD"),cancellable=true)
    private void noDeathPoof(byte event,CallbackInfo ci){if(event==60)ci.cancel();}
}
