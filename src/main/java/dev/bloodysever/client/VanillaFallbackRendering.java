package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.client.event.RenderLivingEvent;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class VanillaFallbackRendering {
    private record RenderState(LivingEntity entity,Map<ModelPart,Boolean> flags,double drop){}
    private static final Deque<RenderState> STATES=new ArrayDeque<>();
    public static boolean shouldHide(ModelPart part){return !STATES.isEmpty() && STATES.peek().flags.containsKey(part);}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void before(RenderLivingEvent.Pre<?,?> event){
        LivingEntity e=event.getEntity();int mask=Wounds.mask(e);
        if(mask==0 || !FallbackAnatomy.supports(e))return;
        var model=event.getRenderer().getModel();var groups=VanillaParts.groups(model);
        if((mask&FallbackAnatomy.supportMask(e))==FallbackAnatomy.supportMask(e)){
            double actual=VanillaParts.remainingBottom(model,mask)*FallbackAnatomy.scale(e);
            if(Math.abs(Wounds.data(e).getDouble("VisualDrop")-actual)>.001){Wounds.data(e).putDouble("VisualDrop",actual);e.refreshDimensions();}
        }
        Map<ModelPart,Boolean> old=new IdentityHashMap<>();
        groups.forEach((l,list)->{if((mask&l.bit())!=0)for(var entry:list){old.put(entry.part(),entry.part().visible);entry.part().visible=false;}});
        double drop=BodySupport.drop(e);event.getPoseStack().pushPose();event.getPoseStack().translate(0,-drop,0);
        STATES.push(new RenderState(e,old,drop));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void after(RenderLivingEvent.Post<?,?> event){
        if(STATES.isEmpty() || STATES.peek().entity!=event.getEntity())return;
        RenderState state=STATES.pop();state.flags.forEach((p,visible)->p.visible=visible);
        var stack=event.getPoseStack();stack.translate(0,state.drop,0);
        LivingEntity e=event.getEntity();
        for(Limb l:Limb.values())if((Wounds.mask(e)&l.bit())!=0){
            var world=FallbackAnatomy.frame(e,l,false);
            CutSurface.draw(stack,event.getMultiBufferSource(),world.translated(e.position().scale(-1)),event.getPackedLight());
        }
        stack.popPose();
    }
    private record FrozenPart(ModelPart part,Matrix4f parent){}
    private record Snapshot(List<FrozenPart> parts,ResourceLocation texture,Matrix4f base,VanillaLimbArmor armor){}
    private static final Map<SeveredLimb,Snapshot> SNAPSHOTS=new WeakHashMap<>();
    @SuppressWarnings({"rawtypes","unchecked"})
    private static Snapshot snapshot(SeveredLimb drop,LivingEntity preview){
        LivingEntity source=preview;
        for(var entity:Minecraft.getInstance().level.entitiesForRendering())if(entity instanceof LivingEntity l && l.getUUID().equals(drop.sourceUuid)){source=l;break;}
        var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(source);
        if(!(renderer instanceof LivingEntityRenderer living))return new Snapshot(List.of(),renderer.getTextureLocation(source),new Matrix4f(),null);
        EntityModel model=living.getModel();
        model.young=drop.baby;model.setupAnim(source,0,0,source.tickCount,0,0);
        var entries=VanillaParts.groups(model).getOrDefault(drop.limb,List.of());
        Matrix4f base=new Matrix4f().translation((float)drop.fallbackSourceOffset.x,(float)(drop.fallbackSourceOffset.y-drop.fallbackBodyDrop),(float)drop.fallbackSourceOffset.z)
            .rotateY((float)Math.toRadians(180-drop.fallbackYaw)).scale(-1,-1,1);
        if(drop.baby)base.scale(.5F);
        base.translate(0,-1.501F,0);
        List<FrozenPart> parts=new ArrayList<>();
        for(var entry:entries){var part=VanillaParts.copy(entry.part());part.visible=true;parts.add(new FrozenPart(part,new Matrix4f(base).mul(entry.parent())));}
        return new Snapshot(parts,renderer.getTextureLocation(source),base,VanillaLimbArmor.freeze(model,drop.limb));
    }
    public static void renderDrop(SeveredLimb drop,LivingEntity source,PoseStack stack,MultiBufferSource buffers,int light){
        var snapshot=SNAPSHOTS.computeIfAbsent(drop,k->snapshot(k,source));
        var consumer=buffers.getBuffer(RenderType.entityCutoutNoCull(snapshot.texture));
        for(var p:snapshot.parts){stack.pushPose();stack.mulPoseMatrix(p.parent);p.part.render(stack,consumer,light,OverlayTexture.NO_OVERLAY);stack.popPose();}
        if(snapshot.armor!=null){stack.pushPose();try{stack.mulPoseMatrix(snapshot.base);snapshot.armor.renderDrop(drop,source,stack,buffers,light);}finally{stack.popPose();}}
        CutSurface.draw(stack,buffers,new CutGeometry.Frame(drop.cutOffset,drop.cutU,drop.cutV,drop.normal),light);
    }
}
