package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class CutCapGameTests {
    static List<CutMesh.Face> box(double bottom,double top,int segment){
        var p=new PlanarCut.Vertex[8];for(int i=0;i<8;i++)p[i]=new PlanarCut.Vertex(new Vec3((i&1)==0?-1:1,(i&2)==0?bottom:top,(i&4)==0?-1:1),new Vec3(0,1,0),0,0);
        var out=new ArrayList<CutMesh.Face>();for(var f:new int[][]{{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}}){out.add(new CutMesh.Face(new PlanarCut.Triangle(p[f[0]],p[f[1]],p[f[2]]),Limb.TORSO,false,segment));out.add(new CutMesh.Face(new PlanarCut.Triangle(p[f[0]],p[f[2]],p[f[3]]),Limb.TORSO,false,segment));}return out;
    }
    static double area(List<CutMesh.Face> faces){return faces.stream().filter(CutMesh.Face::cap).mapToDouble(f->{var t=f.triangle();return t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2;}).sum();}
    @GameTest(template="empty",batch="cut_caps",timeoutTicks=5)
    public static void renderContourCrossingSegmentLabelsIsClosed(GameTestHelper h){
        var faces=new ArrayList<CutMesh.Face>();for(var f:box(-1,1,BodySegments.bit(Limb.TORSO,0))){double y=(f.triangle().a().point().y+f.triangle().b().point().y+f.triangle().c().point().y)/3;faces.add(new CutMesh.Face(f.triangle(),f.region(),false,BodySegments.bit(Limb.TORSO,y>0?1:0)));}
        var plane=new PlanarCut.Plane(Vec3.ZERO,new Vec3(1,1,0).normalize());var out=CutMesh.clipForRender(faces,Map.of(Limb.TORSO,plane),false,true);h.assertTrue(Math.abs(area(out)-4*Math.sqrt(2))<1E-5,"Skin contour split by segment labels is still open: "+area(out));h.succeed();
    }
    @GameTest(template="empty",batch="cut_caps",timeoutTicks=5)
    public static void coplanarSkinAtJointBecomesBloodyWithoutDuplicateSeal(GameTestHelper h){
        var faces=new ArrayList<>(box(-1,0,BodySegments.bit(Limb.TORSO,0)));faces.addAll(box(0,1,BodySegments.bit(Limb.TORSO,1)));
        var out=CutMesh.clipForRender(faces,Map.of(Limb.TORSO,new PlanarCut.Plane(Vec3.ZERO,new Vec3(0,1,0))),false,true);
        h.assertTrue(Math.abs(area(out)-4)<1E-5,"Joint seal missing or doubled: "+area(out));h.assertTrue(out.stream().filter(f->Math.abs(f.triangle().a().point().y)<1E-7 && Math.abs(f.triangle().b().point().y)<1E-7 && Math.abs(f.triangle().c().point().y)<1E-7).allMatch(CutMesh.Face::cap),"Old internal skin texture remains on cut plane");h.succeed();
    }
    @GameTest(template="empty",batch="cut_caps",timeoutTicks=5)
    public static void floatingPointUvSeamsStillCloseTheCrossSection(GameTestHelper h){
        double x=.123455;var a=new Vec3(x,0,0);var b=new Vec3(x+1,0,0);var c=new Vec3(x+1,0,1);var d=new Vec3(x,0,1);
        var edges=List.of(new PlanarCut.Segment(a,b),new PlanarCut.Segment(b.add(2E-6,0,0),c),new PlanarCut.Segment(c.add(0,0,2E-6),d),new PlanarCut.Segment(d.add(-2E-6,0,0),a.add(2E-6,0,0)));
        var caps=PlanarCut.caps(edges,new Vec3(0,1,0),1E-4);double area=caps.stream().mapToDouble(t->t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2).sum();h.assertTrue(Math.abs(area-1)<1E-4,"Tiny skinned vertex differences left an open seal");h.succeed();
    }
    @GameTest(template="empty",batch="cut_caps",timeoutTicks=5)
    public static void partialExistingSealDoesNotSuppressTheOtherHalf(GameTestHelper h){
        var a=new PlanarCut.Vertex(new Vec3(0,0,0),new Vec3(0,1,0),0,0);var b=new PlanarCut.Vertex(new Vec3(1,0,0),new Vec3(0,1,0),1,0);var c=new PlanarCut.Vertex(new Vec3(0,0,1),new Vec3(0,1,0),0,1);
        var remaining=PlanarCut.subtract(new PlanarCut.Triangle(a,b,c),new PlanarCut.Triangle(a,b,a.lerp(c,.5)),new Vec3(0,1,0));double area=remaining.stream().mapToDouble(t->t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2).sum();h.assertTrue(Math.abs(area-.25)<1E-7,"Coplanar overlap removal erased uncovered seal area: "+area);h.succeed();
    }
}
