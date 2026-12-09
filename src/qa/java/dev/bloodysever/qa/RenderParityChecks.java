package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import dev.bloodysever.client.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Compare the exact submitted vertex attributes against the untouched 2.2.1 implementation. */
public final class RenderParityChecks {
    static final class Capture implements VertexConsumer,MultiBufferSource {
        final List<Long> values=new ArrayList<>();int vertices;
        void f(float v){values.add((long)Float.floatToIntBits(v));}void d(double v){values.add(Double.doubleToLongBits(v));}
        public VertexConsumer getBuffer(RenderType type){values.add((long)type.toString().hashCode());return this;}
        public VertexConsumer vertex(double x,double y,double z){d(x);d(y);d(z);return this;}
        public VertexConsumer color(int r,int g,int b,int a){values.add((long)r);values.add((long)g);values.add((long)b);values.add((long)a);return this;}
        public VertexConsumer uv(float u,float v){f(u);f(v);return this;}
        public VertexConsumer overlayCoords(int u,int v){values.add((long)u);values.add((long)v);return this;}
        public VertexConsumer uv2(int u,int v){values.add((long)u);values.add((long)v);return this;}
        public VertexConsumer normal(float x,float y,float z){f(x);f(y);f(z);return this;}
        public void endVertex(){vertices++;values.add(-991L);}public void defaultColor(int r,int g,int b,int a){}public void unsetDefaultColor(){}
    }
    @SuppressWarnings({"rawtypes","unchecked"}) public static void run(Minecraft mc){
        try{
            var helper=Class.forName("dev.bloodysever.client.VertexTransforms");
            var position=helper.getDeclaredMethod("position",VertexConsumer.class,org.joml.Matrix4f.class,float.class,float.class,float.class);
            var normal=helper.getDeclaredMethod("normal",VertexConsumer.class,org.joml.Matrix3f.class,float.class,float.class,float.class);position.setAccessible(true);normal.setAccessible(true);
            var random=new Random(230);
            for(int i=0;i<512;i++){
                var matrix=new org.joml.Matrix4f().translate(random.nextFloat(),random.nextFloat(),random.nextFloat()).rotateXYZ(random.nextFloat(),random.nextFloat(),random.nextFloat()).scale(i%2==0?-1.2F:.7F,1.3F,.8F);
                var normals=new org.joml.Matrix3f(matrix);float x=random.nextFloat(),y=random.nextFloat(),z=random.nextFloat();
                var a=new Capture();var b=new Capture();a.vertex(matrix,x,y,z);a.normal(normals,x,y,z);position.invoke(null,b,matrix,x,y,z);normal.invoke(null,b,normals,x,y,z);
                if(!a.values.equals(b.values))throw new AssertionError("Reusable vertex transform changed float bits at "+i);
            }
            System.out.println("PERF230_TRANSFORM_PARITY_PASS matrices=512");
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        LivingEntity mob=null;for(var entity:mc.level.entitiesForRendering())if(entity instanceof LivingEntity living && !(entity instanceof net.minecraft.world.entity.player.Player)){mob=living;break;}
        if(mob==null)throw new AssertionError("No native model for render parity");
        var patch=Bones.patch(mob);var arm=patch.getArmature();yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer renderer=yesman.epicfight.client.ClientEngine.getInstance().renderEngine.getEntityRenderer(mob);
        var mesh=(yesman.epicfight.api.client.model.SkinnedMesh)renderer.getMeshProvider(patch).get();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);
        var actual=SliceRenderer.geometry(mesh,arm,poses);var expected=ReferenceSliceRenderer.geometry(mesh,arm,poses);
        if(!actual.equals(expected))throw new AssertionError("Skinned position/normal/UV/part order changed");
        var r=new Random(230);int vertices=0;boolean details=SeverConfig.BODY_DETAILS.get();
        try{
            for(int i=0;i<96;i++){
                SeverConfig.BODY_DETAILS.set(i%2==0);var n=new Vec3(0,0,-1);var center=new Vec3(r.nextDouble()*.3-.15,1+r.nextDouble()*.7,-.125);
                var stain=new BloodStains.Stain("Chest",center,n,.17F,0,i%24,new Vec3(1,.2,0),1.5F,i%3,i%4==0);
                var a=new Capture();var b=new Capture();long age=i%3==0?1150:i%3==1?40:400;
                ReferenceStainRenderer.drawAt(expected,new PoseStack(),a,true,0xF000F0,stain,center,n,age,new Vec3(1,.2,0));
                StainRenderer.drawAt(actual,new PoseStack(),b,true,0xF000F0,stain,center,n,age,new Vec3(1,.2,0));
                if(!a.values.equals(b.values))throw new AssertionError("Stain vertex/texture/color/UV/alpha changed at "+i+" vertices="+a.vertices+"/"+b.vertices);vertices+=a.vertices;
            }
        }finally{SeverConfig.BODY_DETAILS.set(details);}
        boolean rough=SeverConfig.ROUGH_CUTS.get();
        try{for(int i=0;i<192;i++){
            SeverConfig.ROUGH_CUTS.set(i%2==0);var center=new Vec3((i%8)*.01,1.2,0);var frame=new CutGeometry.Frame(center,new Vec3(.24,0,0),new Vec3(0,0,.12),new Vec3(0,1,0));
            var a=new Capture();var b=new Capture();ReferenceCutSurface.draw(new PoseStack(),a,frame,0xF000F0);CutSurface.draw(new PoseStack(),b,frame,0xF000F0);
            if(!a.values.equals(b.values))throw new AssertionError("Whole-cut cap attributes differ at "+i);
        }}finally{SeverConfig.ROUGH_CUTS.set(rough);}
        if(CutSurface.roughCacheHits==0)throw new AssertionError("Whole-cap cache never reused");
        System.out.println("PERF230_CAP_PARITY_PASS cases=192 cache_hits="+CutSurface.roughCacheHits);
        var tag=BloodStains.data(mob).copy();var cached=StainRenderer.read(mob,tag);tag.putString("MutationCheck","changed");
        if(StainRenderer.read(mob,tag)==cached)throw new AssertionError("Stain cache ignored in-place tag mutation");
        System.out.println("PERF230_STAIN_CACHE_INVALIDATION_PASS");
        System.out.println("PERF230_RENDER_PARITY_PASS mesh_triangles="+actual.size()+" stain_cases=96 exact_vertex_attributes="+vertices);
    }
}
