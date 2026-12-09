package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import dev.bloodysever.client.RenderContext;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;

final class MultiCutRenderChecks {
    private static final class Capture implements VertexConsumer {
        final List<Vec3> points=new ArrayList<>();Vec3 current;
        public VertexConsumer vertex(double x,double y,double z){current=new Vec3(x,y,z);return this;}
        public VertexConsumer color(int r,int g,int b,int a){return this;}public VertexConsumer uv(float u,float v){return this;}public VertexConsumer overlayCoords(int u,int v){return this;}public VertexConsumer uv2(int u,int v){return this;}public VertexConsumer normal(float x,float y,float z){return this;}public void endVertex(){points.add(current);}public void defaultColor(int r,int g,int b,int a){}public void unsetDefaultColor(){}
    }
    @SuppressWarnings({"rawtypes","unchecked"}) static void run(Minecraft mc){
        int count=0,linked=0,negative=0,history=0;
        for(var entity:mc.level.entitiesForRendering())if(entity instanceof SeveredLimb drop && drop.fragment!=null){
            Map<RenderType,Capture> passes=new IdentityHashMap<>();MultiBufferSource buffer=t->passes.computeIfAbsent(t,k->new Capture());
            mc.getEntityRenderDispatcher().getRenderer(drop).render(drop,0,1,new PoseStack(),buffer,0xF000F0);
            var source=(net.minecraft.world.entity.LivingEntity)net.minecraft.world.entity.EntityType.byString(drop.sourceType.toString()).orElseThrow().create(mc.level);var arm=Bones.patch(source).getArmature();var plane=CutHistory.plane(drop.slice,arm,drop.frozen);
            var offset=new Vec3(0,drop.pivotHeight,0);int armor=0,skin=0;
            for(var pass:passes.entrySet()){
                if(pass.getValue().points.size()%(pass.getKey().mode()==VertexFormat.Mode.QUADS?4:3)!=0)throw new AssertionError("Incomplete emitted face");
                for(var p:pass.getValue().points){
                    if(!Double.isFinite(p.lengthSqr()) || p.lengthSqr()>36)throw new AssertionError("Corrupt composite vertex: "+p);
                    double distance=plane.distance(p.subtract(offset));if((drop.fragmentPositive?distance:-distance)<-.003)throw new AssertionError("Fragment crossed its final plane: "+drop.limb+" "+distance);
                }
                if(pass.getKey().toString().contains("models/armor"))armor+=pass.getValue().points.size();else skin+=pass.getValue().points.size();
            }
            if(armor==0 || skin==0)throw new AssertionError("Missing skin or armor in composite drop "+drop.limb);
            if(RenderContext.current()!=null)throw new AssertionError("Composite scope leaked");
            if(drop.fragment.planes().size()>1)linked++;if(!drop.fragmentPositive)negative++;if(!CutHistory.read(drop.priorSlices).isEmpty())history++;count++;
        }
        if(count<7 || linked==0 || negative<2 || history<4)throw new AssertionError("Incomplete multi-cut fixture count="+count+" linked="+linked+" negative="+negative+" prior="+history);
        System.out.println("BLOODYSEVER_MULTI_RENDER_PASS fragments="+count+" linked="+linked+" detachedRemainders="+negative+" historical="+history);
    }
}
