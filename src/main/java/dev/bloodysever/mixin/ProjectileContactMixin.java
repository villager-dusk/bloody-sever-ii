package dev.bloodysever.mixin;
import dev.bloodysever.AttackContact;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Some beam mods replace their projectile damage source with a player melee source. */
@Mixin(value=Projectile.class,remap=false)
public abstract class ProjectileContactMixin {
    @Inject(method={"onHit(Lnet/minecraft/world/phys/HitResult;)V","m_6532_(Lnet/minecraft/world/phys/HitResult;)V"},at=@At("HEAD")) private void beginContact(HitResult hit,CallbackInfo ci){AttackContact.begin((Projectile)(Object)this,hit);}
    @Inject(method={"onHit(Lnet/minecraft/world/phys/HitResult;)V","m_6532_(Lnet/minecraft/world/phys/HitResult;)V"},at=@At("RETURN")) private void endContact(HitResult hit,CallbackInfo ci){AttackContact.end();}
}
