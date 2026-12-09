package dev.bloodysever.mixin;

import dev.bloodysever.*;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HumanoidArmorLayer.class,remap=false)
public abstract class VanillaArmorMixin {
    // Forge adds this method under the same name in development and production.
    @Inject(method="getArmorModelHook",at=@At("RETURN"))
    private void hideMissing(LivingEntity wearer,ItemStack item,EquipmentSlot slot,HumanoidModel<?> original,CallbackInfoReturnable<Model> result){
        if(!FallbackAnatomy.supports(wearer) || !(result.getReturnValue() instanceof HumanoidModel<?> model))return;
        int mask=Wounds.mask(wearer);
        if((mask&Limb.HEAD.bit())!=0){model.head.visible=false;model.hat.visible=false;}
        if((mask&Limb.LEFT_ARM.bit())!=0)model.leftArm.visible=false;
        if((mask&Limb.RIGHT_ARM.bit())!=0)model.rightArm.visible=false;
        if((mask&Limb.LEFT_LEG.bit())!=0)model.leftLeg.visible=false;
        if((mask&Limb.RIGHT_LEG.bit())!=0)model.rightLeg.visible=false;
    }
}
