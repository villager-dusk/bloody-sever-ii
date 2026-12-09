package dev.bloodysever.mixin;

import dev.bloodysever.client.RenderContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=PatchedLivingEntityRenderer.class,remap=false)
public abstract class LivingRendererMixin {
    @Inject(method="mulPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;Lyesman/epicfight/api/model/Armature;Lnet/minecraft/world/entity/LivingEntity;Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;F)V",at=@At("HEAD"))
    private void lowerBody(PoseStack stack,yesman.epicfight.api.model.Armature armature,LivingEntity e,LivingEntityPatch<?> patch,float partial,CallbackInfo ci){stack.translate(0,-dev.bloodysever.BodySupport.drop(e),0);}
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("HEAD"))
    private void begin(LivingEntity e,LivingEntityPatch<?> p,LivingEntityRenderer<?,?> r,MultiBufferSource b,PoseStack s,int light,float partial,CallbackInfo ci){RenderContext.begin(e,b);}
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("RETURN"))
    private void end(LivingEntity e,LivingEntityPatch<?> p,LivingEntityRenderer<?,?> r,MultiBufferSource b,PoseStack s,int light,float partial,CallbackInfo ci){RenderContext.end();}
}
