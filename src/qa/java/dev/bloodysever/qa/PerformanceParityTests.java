package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class PerformanceParityTests {
    static PlanarCut.Vertex v(Random r){return new PlanarCut.Vertex(new Vec3(r.nextDouble()*4-2,r.nextDouble()*4-2,r.nextDouble()*4-2),new Vec3(r.nextDouble(),r.nextDouble(),r.nextDouble()).normalize(),r.nextDouble(),r.nextDouble());}
    static ReferencePlanarCut.Vertex old(PlanarCut.Vertex v){return new ReferencePlanarCut.Vertex(v.point(),v.normal(),v.u(),v.v());}
    static boolean same(PlanarCut.Vertex v,ReferencePlanarCut.Vertex b){return v.point().equals(b.point()) && v.normal().equals(b.normal()) && Double.doubleToLongBits(v.u())==Double.doubleToLongBits(b.u()) && Double.doubleToLongBits(v.v())==Double.doubleToLongBits(b.v());}
    @GameTest(template="empty",batch="performance_parity",timeoutTicks=20)
    public static void seededClippingAndIntersectionsMatchOriginalBits(GameTestHelper h){
        var r=new Random(230);int vertices=0;
        for(int i=0;i<20000;i++){
            var a=v(r);var b=v(r);var c=v(r);var p=new Vec3(r.nextDouble()-.5,r.nextDouble()-.5,r.nextDouble()-.5);var n=new Vec3(r.nextDouble()-.5,r.nextDouble()-.5,r.nextDouble()-.5).normalize();
            if(i%8==0)p=a.point();if(i%16==0)n=new Vec3(0,1,0);if(i%64==0){b=new PlanarCut.Vertex(a.point().add(1E-8,0,0),a.normal(),0,0);c=a;}
            var plane=new PlanarCut.Plane(p,n);var reference=new ReferencePlanarCut.Plane(p,n);
            h.assertTrue(Double.doubleToLongBits(plane.distance(a.point()))==Double.doubleToLongBits(reference.distance(a.point())),"Plane distance changed bits");
            for(boolean positive:new boolean[]{false,true}){
                var actual=PlanarCut.clip(a,b,c,plane,positive);var expected=ReferencePlanarCut.clip(old(a),old(b),old(c),reference,positive);
                h.assertTrue(actual.size()==expected.size(),"Clip vertex count changed at "+i);
                for(int k=0;k<actual.size();k++){h.assertTrue(same(actual.get(k),expected.get(k)),"Clip point/normal/UV/order changed at "+i);vertices++;}
            }
            var x=PlanarCut.intersection(a,b,c,plane);var y=ReferencePlanarCut.intersection(old(a),old(b),old(c),reference);
            h.assertTrue(x==null?y==null:y!=null && x.a().equals(y.a()) && x.b().equals(y.b()),"Intersection changed at "+i);
        }
        System.out.println("PERF230_PLANAR_PARITY_PASS triangles=20000 verified_vertices="+vertices);h.succeed();
    }
    static SeveredLimb body(GameTestHelper h,Random r){
        var e=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());e.corpse=true;e.setPos(h.absoluteVec(new Vec3(3.5,2.5,3.5)));
        for(int i=0;i<48;i++)e.bodyPoints.add(new Vec3(r.nextDouble()*1.5-.75,r.nextDouble()*.2-.1,r.nextDouble()*.5-.25));
        e.bodyMass=.8;e.bodyInertia=.13;e.setXRot(r.nextFloat()*120);e.setYRot(r.nextFloat()*180);e.roll(r.nextFloat()*180);e.setDeltaMovement(new Vec3(r.nextDouble()*.3-.15,-.07,r.nextDouble()*.3-.15));e.angularVelocity=new Vec3(.02,.03,.04);return e;
    }
    static void identical(GameTestHelper h,SeveredLimb a,SeveredLimb b,String step){
        h.assertTrue(a.position().equals(b.position()) && a.getDeltaMovement().equals(b.getDeltaMovement()) && a.angularVelocity.equals(b.angularVelocity),"Physics position/momentum differs: "+step);
        h.assertTrue(a.getXRot()==b.getXRot() && a.getYRot()==b.getYRot() && a.roll()==b.roll() && a.restTicks==b.restTicks && a.onGround()==b.onGround() && a.horizontalCollision==b.horizontalCollision && a.verticalCollision==b.verticalCollision && a.getBoundingBox().equals(b.getBoundingBox()),"Physics rotation/contact/rest/bounds differs: "+step);
    }
    @GameTest(template="empty",batch="performance_parity",timeoutTicks=20)
    public static void repeatedCollisionMotionMatchesOriginalStepForStep(GameTestHelper h){
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)h.setBlock(x,1,z,Blocks.STONE);
        h.setBlock(4,2,3,Blocks.OAK_FENCE);h.setBlock(2,2,3,Blocks.STONE_SLAB);
        var r=new Random(230);long reference=0,optimized=0;
        for(int trial=0;trial<24;trial++){
            var a=body(h,r);var tag=new net.minecraft.nbt.CompoundTag();a.saveWithoutId(tag);var b=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());b.load(tag);
            for(int tick=0;tick<32;tick++){
                a.age=b.age=tick;long start=System.nanoTime();ReferenceRigidBody.tick(a);reference+=System.nanoTime()-start;start=System.nanoTime();RigidBody.tick(b);optimized+=System.nanoTime()-start;identical(h,a,b,trial+":"+tick);
            }
        }
        System.out.println("PERF230_PHYSICS_PARITY_PASS trials=24 ticks=768 reference_ms="+reference/1E6+" optimized_ms="+optimized/1E6);h.succeed();
    }
}
