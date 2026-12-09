package dev.bloodysever.mixin;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ModelPart.class,remap=false)
public abstract class VanillaPartMixin {
    // Both official development and Forge production member names are explicit
    // so this hook does not depend on a runtime-only generated refmap.
    @Inject(method={"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V","m_104306_(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"},at=@At("HEAD"),cancellable=true)
    private void hideMissingPart(CallbackInfo ci){if(dev.bloodysever.client.VanillaFallbackRendering.shouldHide((ModelPart)(Object)this))ci.cancel();}
}
