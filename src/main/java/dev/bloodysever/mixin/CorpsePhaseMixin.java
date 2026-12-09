package dev.bloodysever.mixin;
import java.util.List;
import dev.bloodysever.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Phase collision is shared by EF and addons that override hurtCollidingEntities. */
@Mixin(value=AttackAnimation.Phase.class,remap=false)
public abstract class CorpsePhaseMixin {
    @Inject(method="getCollidingEntities",at=@At("RETURN"))
    private void corpseHits(LivingEntityPatch<?> patch,AttackAnimation animation,float from,float to,float speed,CallbackInfoReturnable<List<Entity>> ci){
        WeaponTrajectory.contact(patch.getOriginal(),animation,(AttackAnimation.Phase)(Object)this,from,to,ci.getReturnValue());
        if(!patch.getOriginal().level().isClientSide && patch.getOriginal() instanceof Player player)
            for(var body:player.level().getEntitiesOfClass(SeveredLimb.class,player.getBoundingBox().inflate(8),e->!e.isRemoved()))CorpseCuts.attack(body,player,true);
    }
}
