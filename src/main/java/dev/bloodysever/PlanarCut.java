package dev.bloodysever;

import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Triangle clipping and closed cross-section caps; shared by both MC versions. */
public final class PlanarCut {
    private static final double EPS=1E-7;
    public record Plane(Vec3 point,Vec3 normal){public double distance(Vec3 p){return (p.x-point.x)*normal.x+(p.y-point.y)*normal.y+(p.z-point.z)*normal.z;}}
    public record Vertex(Vec3 point,Vec3 normal,double u,double v){
        public Vertex lerp(Vertex other,double t){return new Vertex(point.lerp(other.point,t),normal.lerp(other.normal,t).normalize(),u+(other.u-u)*t,v+(other.v-v)*t);}
    }
    public record Triangle(Vertex a,Vertex b,Vertex c){}
    public record Segment(Vec3 a,Vec3 b){}
    public static List<Vertex> clip(Vertex a,Vertex b,Vertex c,Plane plane,boolean positive){
        List<Vertex> result=new ArrayList<>(4);Vertex[] input={a,b,c};
        double sign=positive?1:-1;double[] distances={plane.distance(a.point)*sign,plane.distance(b.point)*sign,plane.distance(c.point)*sign};
        for(int i=0;i<3;i++){
            Vertex previous=input[(i+2)%3],current=input[i];
            double dp=distances[(i+2)%3],dc=distances[i];
            boolean oldInside=dp>=-EPS,newInside=dc>=-EPS;
            if(oldInside!=newInside){double t=dp/(dp-dc);result.add(previous.lerp(current,Math.max(0,Math.min(1,t))));}
            if(newInside)result.add(current);
        }
        return result;
    }
    public static Segment intersection(Vertex a,Vertex b,Vertex c,Plane plane){
        Vertex[] input={a,b,c};List<Vec3> points=new ArrayList<>(3);
        boolean above=false,below=false;double[] distances={plane.distance(a.point),plane.distance(b.point),plane.distance(c.point)};
        for(double d:distances){above|=d>EPS;below|=d<-EPS;}
        if(!above && !below)return null;
        for(int i=0;i<3;i++){
            Vec3 p=input[i].point,q=input[(i+1)%3].point;double dp=distances[i],dq=distances[(i+1)%3];
            if(Math.abs(dp)<=EPS)add(points,p);
            else if(dp*dq<0)add(points,p.lerp(q,dp/(dp-dq)));
        }
        return points.size()==2 && points.get(0).distanceToSqr(points.get(1))>EPS*EPS?new Segment(points.get(0),points.get(1)):null;
    }
    private static void add(List<Vec3> points,Vec3 point){for(var p:points)if(p.distanceToSqr(point)<EPS*EPS)return;points.add(point);}
    public static List<Triangle> triangles(List<Vertex> polygon){
        List<Triangle> result=new ArrayList<>();
        for(int i=1;i+1<polygon.size();i++)if(polygon.get(i).point.subtract(polygon.get(0).point).cross(polygon.get(i+1).point.subtract(polygon.get(0).point)).lengthSqr()>1E-16)
            result.add(new Triangle(polygon.get(0),polygon.get(i),polygon.get(i+1)));
        return result;
    }
    private record Key(long x,long y,long z){static Key of(Vec3 v){return new Key(Math.round(v.x*100000),Math.round(v.y*100000),Math.round(v.z*100000));}}
    private record Edge(Key a,Key b){Edge reverse(){return new Edge(b,a);}}
    public static Triangle bloodyFace(Triangle t,Vec3 outward){return capLoop(new ArrayList<>(List.of(t.a().point(),t.b().point(),t.c().point())),outward.normalize()).stream().findFirst().orElse(t);}
    /** Subtract an already present coplanar face without suppressing other openings. */
    public static List<Triangle> subtract(Triangle subject,Triangle covered,Vec3 n){
        Vec3 a=covered.a().point(),b=covered.b().point(),c=covered.c().point();if(b.subtract(a).cross(c.subtract(a)).dot(n)<0){var swap=b;b=c;c=swap;}
        var corners=List.of(a,b,c);var inside=new ArrayList<Vertex>(List.of(subject.a(),subject.b(),subject.c()));List<Triangle> output=new ArrayList<>();
        for(int i=0;i<3 && !inside.isEmpty();i++){
            var start=corners.get(i);var plane=new Plane(start,corners.get((i+1)%3).subtract(start).cross(n).normalize());var next=new ArrayList<Vertex>();
            for(var t:triangles(inside)){output.addAll(triangles(clip(t.a(),t.b(),t.c(),plane,true)));}
            for(int j=0;j<inside.size();j++){var previous=inside.get((j+inside.size()-1)%inside.size());var current=inside.get(j);double dp=plane.distance(previous.point()),dc=plane.distance(current.point());boolean old=dp<=EPS,now=dc<=EPS;if(old!=now)next.add(previous.lerp(current,dp/(dp-dc)));if(now)next.add(current);}
            inside=next;
        }
        return output;
    }
    /** UV seams and separate skin weights may differ by a few float ULPs. */
    public static List<Triangle> caps(List<Segment> segments,Vec3 outward,double weld){
        record Cell(long x,long y,long z){}
        Map<Cell,List<Vec3>> cells=new HashMap<>();List<Segment> snapped=new ArrayList<>(segments.size());
        for(var edge:segments){var points=new Vec3[2];int index=0;for(var p:List.of(edge.a(),edge.b())){
            long x=(long)Math.floor(p.x/weld),y=(long)Math.floor(p.y/weld),z=(long)Math.floor(p.z/weld);Vec3 found=null;
            search:for(long dx=-1;dx<=1;dx++)for(long dy=-1;dy<=1;dy++)for(long dz=-1;dz<=1;dz++)for(var candidate:cells.getOrDefault(new Cell(x+dx,y+dy,z+dz),List.of()))if(candidate.distanceToSqr(p)<=weld*weld){found=candidate;break search;}
            if(found==null){found=p;cells.computeIfAbsent(new Cell(x,y,z),k->new ArrayList<>()).add(p);}points[index++]=found;
        }snapped.add(new Segment(points[0],points[1]));}
        return caps(snapped,outward);
    }
    public static List<Triangle> caps(List<Segment> segments,Vec3 outward){
        Map<Key,Vec3> points=new LinkedHashMap<>();Map<Key,Set<Key>> neighbours=new LinkedHashMap<>();Set<Edge> unused=new LinkedHashSet<>();
        for(var segment:segments){
            Key a=Key.of(segment.a),b=Key.of(segment.b);if(a.equals(b))continue;
            points.putIfAbsent(a,segment.a);points.putIfAbsent(b,segment.b);
            if(unused.remove(new Edge(b,a)) || unused.remove(new Edge(a,b))){
                neighbours.getOrDefault(a,Collections.emptySet()).remove(b);neighbours.getOrDefault(b,Collections.emptySet()).remove(a);continue;
            }
            unused.add(new Edge(a,b));
            neighbours.computeIfAbsent(a,k->new LinkedHashSet<>()).add(b);neighbours.computeIfAbsent(b,k->new LinkedHashSet<>()).add(a);
        }
        List<Triangle> result=new ArrayList<>();
        while(!unused.isEmpty()){
            Edge first=unused.iterator().next();unused.remove(first);Key start=first.a,current=first.b;
            List<Vec3> loop=new ArrayList<>();loop.add(points.get(start));int budget=segments.size()+1;
            while(!current.equals(start) && budget-->0){
                loop.add(points.get(current));Key next=null;
                for(Key candidate:neighbours.getOrDefault(current,Set.of()))if(unused.remove(new Edge(current,candidate)) || unused.remove(new Edge(candidate,current))){next=candidate;break;}
                if(next==null)break;current=next;
            }
            if(current.equals(start) && loop.size()>=3)result.addAll(capLoop(loop,outward.normalize()));
        }
        return result;
    }
    private static List<Triangle> capLoop(List<Vec3> loop,Vec3 n){
        Vec3 u=n.cross(Math.abs(n.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize(),v=n.cross(u).normalize();
        double minX=Double.POSITIVE_INFINITY,minY=minX,maxX=Double.NEGATIVE_INFINITY,maxY=maxX;
        for(Vec3 p:loop){double x=p.dot(u),y=p.dot(v);minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);}
        double area=0;for(int i=0;i<loop.size();i++){Vec3 a=loop.get(i),b=loop.get((i+1)%loop.size());area+=a.dot(u)*b.dot(v)-b.dot(u)*a.dot(v);}
        if(area<0)Collections.reverse(loop);
        List<Vertex> vertices=new ArrayList<>();
        for(Vec3 p:loop)vertices.add(new Vertex(p,n,(p.dot(u)-minX)/Math.max(1E-8,maxX-minX),(p.dot(v)-minY)/Math.max(1E-8,maxY-minY)));
        List<Triangle> output=new ArrayList<>();int attempts=vertices.size()*vertices.size();
        while(vertices.size()>3 && attempts-->0){
            boolean ear=false;
            for(int i=0;i<vertices.size();i++){
                int before=(i+vertices.size()-1)%vertices.size(),after=(i+1)%vertices.size();
                Vertex a=vertices.get(before),b=vertices.get(i),c=vertices.get(after);
                if(turn(a.point,b.point,c.point,n)<=EPS){
                    if(Math.abs(turn(a.point,b.point,c.point,n))<=EPS){vertices.remove(i);ear=true;break;}
                    continue;
                }
                boolean contains=false;
                for(int j=0;j<vertices.size();j++)if(j!=before && j!=i && j!=after){Vec3 p=vertices.get(j).point;if(turn(a.point,b.point,p,n)>=-EPS && turn(b.point,c.point,p,n)>=-EPS && turn(c.point,a.point,p,n)>=-EPS){contains=true;break;}}
                if(contains)continue;
                output.add(new Triangle(a,b,c));vertices.remove(i);ear=true;break;
            }
            if(!ear)break;
        }
        if(vertices.size()==3 && turn(vertices.get(0).point,vertices.get(1).point,vertices.get(2).point,n)>EPS)output.add(new Triangle(vertices.get(0),vertices.get(1),vertices.get(2)));
        return output;
    }
    private static double turn(Vec3 a,Vec3 b,Vec3 c,Vec3 normal){return b.subtract(a).cross(c.subtract(b)).dot(normal);}
}
