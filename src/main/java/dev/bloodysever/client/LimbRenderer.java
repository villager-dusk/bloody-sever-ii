package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.*;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import yesman.epicfight.client.ClientEngine;
import yesman.epicfight.api.client.model.*;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;

public class LimbRenderer extends EntityRenderer<SeveredLimb> {
    private final Map<SeveredLimb,LivingEntity> previews=new WeakHashMap<>();
    public LimbRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=.18F;}
    private LivingEntity source(SeveredLimb e){
        return previews.computeIfAbsent(e,k->{
            if(k.sourceUuid!=null && k.level().getPlayerByUUID(k.sourceUuid)!=null)return k.level().getPlayerByUUID(k.sourceUuid);
            if(k.sourceType.equals(new ResourceLocation("minecraft","player")) && k.level() instanceof net.minecraft.client.multiplayer.ClientLevel level)
                return new net.minecraft.client.player.RemotePlayer(level,new com.mojang.authlib.GameProfile(k.sourceUuid==null?new UUID(0,0):k.sourceUuid,"Severed"));
            Entity x=EntityType.byString(k.sourceType.toString()).map(t->t.create(k.level())).orElse(null);
            if(x instanceof LivingEntity living){if(living instanceof net.minecraft.world.entity.Mob m)m.setBaby(k.baby);return living;}return null;
        });
    }
    @Override public ResourceLocation getTextureLocation(SeveredLimb e){var src=source(e);return src==null?new ResourceLocation("minecraft","textures/entity/zombie/zombie.png"):Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(src).getTextureLocation(src);}
    @Override @SuppressWarnings({"rawtypes","unchecked"})
    public void render(SeveredLimb e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        var src=source(e);if(src==null)return;
        if(e.vanillaFallback){
            stack.pushPose();stack.translate(0,e.pivotHeight,0);
            stack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial,e.yRotO,e.getYRot())));
            stack.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(partial,e.xRotO,e.getXRot())));
            stack.mulPose(Axis.ZP.rotationDegrees(e.rollAt(partial)));
            try{VanillaFallbackRendering.renderDrop(e,src,stack,buffers,light);}finally{stack.popPose();}
            return;
        }
        if(e.frozen.length==0)return;
        var patch=Bones.patch(src);if(patch==null)return;
        PatchedEntityRenderer renderer=ClientEngine.getInstance().renderEngine.getEntityRenderer(src);
        if(renderer==null)return;
        SkinnedMesh mesh=(SkinnedMesh)renderer.getMeshProvider(patch).get();
        if(patch.getArmature().getJointNumber()!=e.frozen.length)return;
        stack.pushPose();
        stack.translate(0,e.pivotHeight,0);
        stack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial,e.yRotO,e.getYRot())));
        stack.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(partial,e.xRotO,e.getXRot())));
        stack.mulPose(Axis.ZP.rotationDegrees(e.rollAt(partial)));
        RenderContext.only(e,buffers,mesh);
        try {
            mesh.draw(stack,buffers,RenderType.entityCutoutNoCull(getTextureLocation(e)),light,1,1,1,1,OverlayTexture.NO_OVERLAY,patch.getArmature(),e.frozen);
            if(mesh instanceof yesman.epicfight.client.mesh.HumanoidMesh humanoid)
                LimbArmorRenderer.render(e,src,humanoid,stack,buffers,light,partial);
            if(!e.corpseCaps.isEmpty())SliceRenderer.corpseCaps(e,stack,buffers,patch.getArmature(),light);
            if(!e.corpse && (e.slice==null || e.manualCutCap))CutSurface.draw(stack,buffers,new CutGeometry.Frame(e.cutOffset,e.cutU,e.cutV,e.normal),light,(e.priorSlices.getInt("GunRuptures")&e.limb.bit())!=0);
        }
        finally{RenderContext.end();stack.popPose();}
        super.render(e,yaw,partial,stack,buffers,light);
    }
}

