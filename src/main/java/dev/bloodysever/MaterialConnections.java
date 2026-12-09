package dev.bloodysever;

import java.util.*;
import net.minecraft.world.phys.*;

/** Connectivity of the remaining posed anatomical material, evaluated only when splitting. */
public final class MaterialConnections {
    private static final double EPS=.006;
    public static List<Integer> groups(List<CutMesh.Face> faces){
        return segmentGroups(faces).stream().map(BodySegments::regionMask).toList();
    }
    public static List<Integer> segmentGroups(List<CutMesh.Face> faces){
        return segmentGroups(faces,0);
    }
    public static List<Integer> segmentGroups(List<CutMesh.Face> faces,int blockedAttachments){
        return segmentGroups(faces,blockedAttachments,0);
    }
    public static List<Integer> segmentGroups(List<CutMesh.Face> faces,int blockedAttachments,int blockedBends){
        var regions=new TreeMap<Integer,List<PlanarCut.Triangle>>();
        for(var face:faces){var t=face.triangle();if(t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).lengthSqr()>1E-14)regions.computeIfAbsent(Integer.numberOfTrailingZeros(face.segment()),k->new ArrayList<>()).add(t);}
        regions.keySet().removeIf(segment->CutBalance.volume(faces.stream().filter(f->f.segment()==(1<<segment)).toList())<1E-9);
        var remaining=new TreeSet<Integer>(regions.keySet());var result=new ArrayList<Integer>();
        while(!remaining.isEmpty()){
            var start=remaining.iterator().next();remaining.remove(start);int mask=1<<start;var queue=new ArrayDeque<Integer>();queue.add(start);
            while(!queue.isEmpty()){
                var region=queue.remove();for(var candidate:new ArrayList<>(remaining)){
                    if(!BodySegments.adjacent(region,candidate))continue;
                    if(region/2==candidate/2 && (blockedBends&Limb.values()[region/2].bit())!=0)continue;
                    int regionMask=BodySegments.regionMask((1<<region)|(1<<candidate));
                    if((regionMask&Limb.TORSO.bit())!=0 && (regionMask&blockedAttachments)!=0)continue;
                    if(touch(regions.get(region),regions.get(candidate))){remaining.remove(candidate);queue.add(candidate);mask|=1<<candidate;}
                }
            }
            result.add(mask);
        }
        return result;
    }
    public record Blocks(int attachments,int bends){public Blocks plus(Blocks b){return new Blocks(attachments|b.attachments,bends|b.bends);}}
    public static Blocks blocked(Map<Limb,PlanarCut.Plane> planes,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,boolean positive){
        int attachments=0,bends=0;double sign=positive?-1:1;
        for(var region:Limb.values()){
            var own=planes.get(region);var parent=region==Limb.TORSO?null:planes.get(Limb.TORSO);
            var root=arm.searchJointByName(region.root);var point=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(poses[root.getId()],Vec3.ZERO);
            if(region!=Limb.TORSO && (own!=null && own.distance(point)*sign>.006 || parent!=null && parent.distance(point)*sign>.006))attachments|=region.bit();
            if(own!=null && region!=Limb.HEAD){var end=arm.searchJointByName(region.end);point=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(poses[end.getId()],Vec3.ZERO);if(own.distance(point)*sign>.006)bends|=region.bit();}
        }
        return new Blocks(attachments,bends);
    }
    private static AABB bounds(PlanarCut.Triangle t){var a=t.a().point();var b=t.b().point();var c=t.c().point();return new AABB(Math.min(a.x,Math.min(b.x,c.x)),Math.min(a.y,Math.min(b.y,c.y)),Math.min(a.z,Math.min(b.z,c.z)),Math.max(a.x,Math.max(b.x,c.x)),Math.max(a.y,Math.max(b.y,c.y)),Math.max(a.z,Math.max(b.z,c.z)));}
    private static boolean touch(List<PlanarCut.Triangle> a,List<PlanarCut.Triangle> b){
        for(var first:a){var box=bounds(first).inflate(EPS);for(var second:b)if(box.intersects(bounds(second)) && trianglesTouch(first,second))return true;}return false;
    }
    private static boolean trianglesTouch(PlanarCut.Triangle a,PlanarCut.Triangle b){
        var av=List.of(a.a().point(),a.b().point(),a.c().point());var bv=List.of(b.a().point(),b.b().point(),b.c().point());
        for(int i=0;i<3;i++){
            if(distance(av.get(i),b)<EPS*EPS || distance(bv.get(i),a)<EPS*EPS)return true;
            if(crosses(av.get(i),av.get((i+1)%3),b) || crosses(bv.get(i),bv.get((i+1)%3),a))return true;
            for(int j=0;j<3;j++)if(segments(av.get(i),av.get((i+1)%3),bv.get(j),bv.get((j+1)%3))<EPS*EPS)return true;
        }
        return false;
    }
    private static boolean crosses(Vec3 a,Vec3 b,PlanarCut.Triangle t){var delta=b.subtract(a);double length=delta.length();if(length<1E-9)return false;double depth=Bones.rayTriangle(a,delta.scale(1/length),t.a().point(),t.b().point(),t.c().point());return depth>=0 && depth<=length+1E-7;}
    private static double segment(Vec3 p,Vec3 a,Vec3 b){var d=b.subtract(a);double q=d.lengthSqr();return p.distanceToSqr(a.add(d.scale(q<1E-14?0:Math.max(0,Math.min(1,p.subtract(a).dot(d)/q)))));}
    public static double distance(Vec3 p,PlanarCut.Triangle t){
        Vec3 a=t.a().point(),b=t.b().point(),c=t.c().point(),ab=b.subtract(a),ac=c.subtract(a),n=ab.cross(ac);double nn=n.lengthSqr();
        if(nn>1E-14){Vec3 projected=p.subtract(n.scale(p.subtract(a).dot(n)/nn));double d0=ab.cross(projected.subtract(a)).dot(n),d1=c.subtract(b).cross(projected.subtract(b)).dot(n),d2=a.subtract(c).cross(projected.subtract(c)).dot(n);if(d0>=-1E-10 && d1>=-1E-10 && d2>=-1E-10){double d=p.subtract(a).dot(n);return d*d/nn;}}
        return Math.min(segment(p,a,b),Math.min(segment(p,b,c),segment(p,c,a)));
    }
    private static double segments(Vec3 p,Vec3 q,Vec3 a,Vec3 b){
        Vec3 u=q.subtract(p),v=b.subtract(a),w=p.subtract(a);double aa=u.dot(u),bb=u.dot(v),cc=v.dot(v),dd=u.dot(w),ee=v.dot(w),den=aa*cc-bb*bb;
        double s=den>1E-14?Math.max(0,Math.min(1,(bb*ee-cc*dd)/den)):0;
        double t=cc>1E-14?Math.max(0,Math.min(1,(bb*s+ee)/cc)):0;
        if(aa>1E-14)s=Math.max(0,Math.min(1,(bb*t-dd)/aa));return p.add(u.scale(s)).distanceToSqr(a.add(v.scale(t)));
    }
}
