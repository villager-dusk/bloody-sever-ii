package dev.bloodysever.mixin;

import dev.bloodysever.client.RenderContext;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import yesman.epicfight.world.capabilities.entitypatch.boss.enderdragon.EnderDragonPatch;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=yesman.epicfight.client.renderer.patched.entity.PEnderDragonRenderer.class,remap=false)
public abstract class DragonRendererMixin {
    @Inject(method="render(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;Lyesman/epicfight/world/capabilities/entitypatch/boss/enderdragon/EnderDragonPatch;Lnet/minecraft/client/renderer/entity/EnderDragonRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("HEAD"))
    private void begin(EnderDragon e,EnderDragonPatch p,EnderDragonRenderer renderer,MultiBufferSource buffers,PoseStack stack,int light,float partial,CallbackInfo ci){RenderContext.begin(e,buffers);}
    @Inject(method="render(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;Lyesman/epicfight/world/capabilities/entitypatch/boss/enderdragon/EnderDragonPatch;Lnet/minecraft/client/renderer/entity/EnderDragonRenderer;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/PoseStack;IF)V",at=@At("RETURN"))
    private void end(EnderDragon e,EnderDragonPatch p,EnderDragonRenderer renderer,MultiBufferSource buffers,PoseStack stack,int light,float partial,CallbackInfo ci){RenderContext.end();}
}
