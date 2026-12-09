package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import dev.bloodysever.client.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Capture actual renderer output, including armor passes, independently of the camera. */
final class SliceRenderChecks {
    private static final class Counter implements VertexConsumer {
        final List<Vec3> points=new ArrayList<>();double x,y,z;
        public VertexConsumer vertex(double x,double y,double z){this.x=x;this.y=y;this.z=z;return this;}
        public VertexConsumer color(int r,int g,int b,int a){return this;}
        public VertexConsumer uv(float u,float v){return this;}
        public VertexConsumer overlayCoords(int u,int v){return this;}
        public VertexConsumer uv2(int u,int v){return this;}
        public VertexConsumer normal(float x,float y,float z){return this;}
        public void endVertex(){points.add(new Vec3(x,y,z));}
        public void defaultColor(int r,int g,int b,int a){}
        public void unsetDefaultColor(){}
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    static void run(Minecraft mc){
        int checked=0;
        for(var entity:mc.level.entitiesForRendering())if(entity instanceof SeveredLimb drop && drop.slice!=null){
            Map<RenderType,Counter> passes=new IdentityHashMap<>();MultiBufferSource buffer=type->passes.computeIfAbsent(type,k->new Counter());
            var renderer=mc.getEntityRenderDispatcher().getRenderer(drop);renderer.render(drop,0,1,new PoseStack(),buffer,0xF000F0);
            var source=(net.minecraft.world.entity.LivingEntity)net.minecraft.world.entity.EntityType.byString(drop.sourceType.toString()).orElseThrow().create(mc.level);
            var armature=Bones.patch(source).getArmature();int driver=armature.searchJointByName(drop.slice.driver()).getId();
            Vec3 point=OpenMatrix4f.transform(drop.frozen[driver],drop.slice.point()).add(0,drop.pivotHeight,0),normal=WeaponSlice.direction(drop.frozen[driver],drop.slice.normal());
            int armor=0,skin=0;
            for(var pass:passes.entrySet()){
                var vertices=pass.getValue().points;
                if(vertices.size()%(pass.getKey().mode()==VertexFormat.Mode.QUADS?4:3)!=0)throw new AssertionError("Incomplete triangle in "+pass.getKey());
                for(Vec3 vertex:vertices)if(!Double.isFinite(vertex.lengthSqr()) || vertex.subtract(point).dot(normal)<-.0021)throw new AssertionError("Detached vertex crossed plane: "+drop.limb+" pass="+pass.getKey()+" point="+vertex+" plane="+point);
                if(pass.getKey().toString().contains("models/armor")){
                    armor+=vertices.size();
                    double minY=vertices.stream().mapToDouble(p->p.y).min().orElse(0),maxY=vertices.stream().mapToDouble(p->p.y).max().orElse(0);
                    System.out.println("SLICE_ARMOR_BOUNDS "+drop.limb+" y="+minY+".."+maxY);
                    if(maxY-minY>1.1)throw new AssertionError("Detached armor unexpectedly spans an entire body");
                }else skin+=vertices.size();
            }
            if(armor==0 || skin==0)throw new AssertionError("Missing clipped skin or armor: "+drop.limb+" armor="+armor+" skin="+skin);
            if(RenderContext.current()!=null)throw new AssertionError("Render context leaked after sliced limb");
            System.out.println("BLOODYSEVER_SLICE_RENDER_PASS "+drop.limb+" skinVertices="+skin+" armorVertices="+armor);checked++;
        }
        if(checked!=5)throw new AssertionError("Expected five partial limb render checks, got "+checked);
    }
}

