package dev.bloodysever.mixin;

import dev.bloodysever.*;
import dev.bloodysever.client.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.client.renderer.patched.layer.WearableItemLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=WearableItemLayer.class,remap=false)
public abstract class WearableArmorMixin {
    @Inject(method="renderArmor",at=@At("HEAD"),cancellable=true)
    private void clippedArmor(PoseStack pose,MultiBufferSource buffers,int light,SkinnedMesh mesh,yesman.epicfight.api.model.Armature armature,float r,float g,float b,ResourceLocation texture,yesman.epicfight.api.utils.math.OpenMatrix4f[] matrices,CallbackInfo ci){
        if(SliceRenderer.handles()){
            SliceRenderer.draw(mesh,pose,buffers,RenderType.entityCutoutNoCull(texture),light,r,g,b,1,OverlayTexture.NO_OVERLAY,armature,matrices);ci.cancel();
        }
    }
    @Inject(method="getArmorModel",at=@At("RETURN"),cancellable=true)
    private void anatomy(HumanoidArmorLayer original,HumanoidModel model,Model forgeModel,LivingEntity wearer,ArmorItem item,ItemStack stack,EquipmentSlot slot,CallbackInfoReturnable<SkinnedMesh> result){
        if(RenderContext.active() && Bones.nativeSkeleton(wearer))result.setReturnValue(ArmorMeshParts.get(result.getReturnValue(),Bones.patch(wearer).getArmature()));
    }
}
