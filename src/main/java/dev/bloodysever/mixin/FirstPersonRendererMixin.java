package dev.bloodysever.mixin;

import dev.bloodysever.client.RenderContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import yesman.epicfight.client.renderer.FirstPersonRenderer;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=FirstPersonRenderer.class,remap=false)
public abstract class FirstPersonRendererMixin {
    @Inject(method="render(Lnet/minecraft/client/player/LocalPlayer;Lyesman/epicfight/client/world/capabilites/entitypatch/player/LocalPlayerPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("HEAD"))
    private void begin(LocalPlayer e,LocalPlayerPatch p,LivingEntityRenderer<?,?> r,MultiBufferSource b,PoseStack s,int light,float partial,CallbackInfo ci){RenderContext.begin(e,b);}
    @Inject(method="render(Lnet/minecraft/client/player/LocalPlayer;Lyesman/epicfight/client/world/capabilites/entitypatch/player/LocalPlayerPatch;Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("RETURN"))
    private void end(LocalPlayer e,LocalPlayerPatch p,LivingEntityRenderer<?,?> r,MultiBufferSource b,PoseStack s,int light,float partial,CallbackInfo ci){RenderContext.end();}
}
