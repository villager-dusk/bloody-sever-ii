package dev.bloodysever.client;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.ForgeMod;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** One aimed target, bounded surface contours, depth-tested and never sent to the server. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class CutPreviewRenderer {
    private static final int MAX_SEGMENTS=384,MAX_MESHES=8,MAX_TRIANGLES=6000;
    private static final List<PlanarCut.Segment> LINES=new ArrayList<>();
    private static final Set<SkinnedMesh> SEEN=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final MultiBufferSource.BufferSource BUFFERS=MultiBufferSource.immediate(new BufferBuilder(32768));
    private static LivingEntity target;
    private static CutPreview.Plan plan;
    private static Vec3 builtPosition=Vec3.ZERO;
    private static long lastBuild=Long.MIN_VALUE;
    public static long geometryBuilds;
    public static int segmentCount(){return LINES.size();}
    public static LivingEntity currentTarget(){return target;}
    public static void clear(){target=null;plan=null;LINES.clear();SEEN.clear();lastBuild=Long.MIN_VALUE;}

    public static LivingEntity pick(Player player) {
        if(player==null || !CutPreview.weapon(player))return null;
        double reach=Math.min(6,Math.max(0,player.getAttributeValue(ForgeMod.ENTITY_REACH.get())));
        Vec3 eye=player.getEyePosition(),look=player.getLookAngle(),end=eye.add(look.scale(reach));
        var block=player.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        double limit=block.getType()==HitResult.Type.MISS?reach*reach:Math.max(0,eye.distanceToSqr(block.getLocation())-.0001);
        var hit=ProjectileUtil.getEntityHitResult(player,eye,end,player.getBoundingBox().expandTowards(look.scale(reach)).inflate(.5),
            e->e.isPickable() && !e.isSpectator(),limit);
        return hit!=null && hit.getEntity() instanceof LivingEntity living && CutPreview.target(player,living)?living:null;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(!PreviewConfig.CUT_TRAJECTORY.get() || mc.level==null || mc.player==null || mc.player.isSpectator()){clear();return;}
        var next=pick(mc.player);long now=mc.level.getGameTime();
        if(next==null){clear();return;}
        if(next==target && now>=lastBuild && now-lastBuild<2)return;
        target=next;lastBuild=now;plan=CutPreview.plan(mc.player,next);LINES.clear();SEEN.clear();builtPosition=next.position();
        if(plan!=null && plan.fallback()!=null){
            var frame=plan.fallback();Vec3 u=frame.u().scale(1.04),v=frame.v().scale(1.04),c=frame.center();
            Vec3[] corners={c.add(u).add(v),c.subtract(u).add(v),c.subtract(u).subtract(v),c.add(u).subtract(v)};
            for(int i=0;i<4;i++)LINES.add(new PlanarCut.Segment(corners[i],corners[(i+1)%4]));
        }
    }
    /** Called by the existing EF mesh hook, without replacing the original mesh draw. */
    public static void capture(SkinnedMesh mesh,Armature arm,OpenMatrix4f[] poses) {
        if(!PreviewConfig.CUT_TRAJECTORY.get() || target==null || plan==null || plan.fallback()!=null || LINES.size()>=MAX_SEGMENTS)return;
        var selection=RenderContext.current();
        if(selection==null || selection.entity!=target || SEEN.contains(mesh) || SEEN.size()>=MAX_MESHES)return;
        int triangles=0;for(var part:mesh.getAllParts())triangles+=part.getVertices().size()/3;
        if(triangles>MAX_TRIANGLES){SEEN.add(mesh);return;}
        SEEN.add(mesh);geometryBuilds++;
        float partial=Minecraft.getInstance().getFrameTime();
        if(LINES.isEmpty())builtPosition=target.getPosition(partial);
        Vec3 origin=builtPosition.add(0,-BodySupport.drop(target),0);
        var world=Bones.modelWorld(Bones.patch(target),partial);
        Map<Limb,PlanarCut.Plane> planes=new EnumMap<>(Limb.class);
        plan.planes().forEach((limb,slice)->planes.put(limb,CutHistory.plane(slice,arm,poses)));
        var faces=SliceRenderer.clipped(mesh,arm,poses,selection);
        for(var face:faces){
            var plane=planes.get(face.region());if(plane==null)continue;
            var t=face.triangle();var segment=PlanarCut.intersection(t.a(),t.b(),t.c(),plane);if(segment==null)continue;
            Vec3 offset=t.a().normal().add(t.b().normal()).add(t.c().normal()).normalize().scale(.007);
            Vec3 a=origin.add(OpenMatrix4f.transform(world,segment.a().add(offset)));
            Vec3 b=origin.add(OpenMatrix4f.transform(world,segment.b().add(offset)));
            if(a.distanceToSqr(b)>1E-10)LINES.add(new PlanarCut.Segment(a,b));
            if(LINES.size()>=MAX_SEGMENTS)break;
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || !PreviewConfig.CUT_TRAJECTORY.get() || target==null || plan==null || LINES.isEmpty())return;
        var mc=Minecraft.getInstance();if(mc.level!=target.level() || !target.isAlive())return;
        var stack=event.getPoseStack();var camera=event.getCamera().getPosition();
        Vec3 movement=target.getPosition(event.getPartialTick()).subtract(builtPosition);
        stack.pushPose();stack.translate(movement.x-camera.x,movement.y-camera.y,movement.z-camera.z);
        try{
            var out=BUFFERS.getBuffer(RenderType.lines());var matrix=stack.last();
            for(var segment:LINES){
                Vec3 a=segment.a(),b=segment.b(),normal=b.subtract(a).normalize();
                out.vertex(matrix.pose(),(float)a.x,(float)a.y,(float)a.z).color(255,55,48,240).normal(matrix.normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
                out.vertex(matrix.pose(),(float)b.x,(float)b.y,(float)b.z).color(255,55,48,240).normal(matrix.normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
            }
            BUFFERS.endBatch(RenderType.lines());
        }finally{stack.popPose();}
    }
}
