package dev.bloodysever;

import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Render-only relief and torn lips. Original cap boundaries remain sealed against the skin. */
public final class RoughCutGeometry {
    private RoughCutGeometry() {}
    public static final int MAX_EXTRA_TRIANGLES=768;
    public static final double MAX_RELIEF=.018;
    private record Point(long x,long y,long z) implements Comparable<Point>{
        Point(Vec3 v){this(Math.round(v.x*100000),Math.round(v.y*100000),Math.round(v.z*100000));}
        public int compareTo(Point p){int c=Long.compare(x,p.x);if(c==0)c=Long.compare(y,p.y);return c==0?Long.compare(z,p.z):c;}
    }
    private record Edge(Point a,Point b){
        static Edge of(Vec3 a,Vec3 b){var x=new Point(a);var y=new Point(b);return x.compareTo(y)<=0?new Edge(x,y):new Edge(y,x);}
    }
    private static final class Boundary {
        final PlanarCut.Vertex a,b;final CutMesh.Face face;int count=1;
        Boundary(PlanarCut.Vertex a,PlanarCut.Vertex b,CutMesh.Face face){this.a=a;this.b=b;this.face=face;}
    }
    public static List<CutMesh.Face> apply(List<CutMesh.Face> input){return SeverConfig.ROUGH_CUTS.get()?sculpt(input):input;}
    public static List<CutMesh.Face> sculpt(List<CutMesh.Face> input){
        int caps=(int)input.stream().filter(CutMesh.Face::cap).count();if(caps==0)return input;
        List<CutMesh.Face> result=new ArrayList<>(input.size()+Math.min(MAX_EXTRA_TRIANGLES,caps*15));
        Map<Edge,Boundary> boundaries=new LinkedHashMap<>();int budget=MAX_EXTRA_TRIANGLES;
        int detail=caps<=40?4:caps<=80?3:1;
        for(var face:input){
            if(!face.cap()){result.add(face);continue;}
            var t=face.triangle();var vertices=List.of(t.a(),t.b(),t.c());
            for(int i=0;i<3;i++){
                var a=vertices.get(i);var b=vertices.get((i+1)%3);var edge=Edge.of(a.point(),b.point());var old=boundaries.get(edge);
                if(old==null)boundaries.put(edge,new Boundary(a,b,face));else old.count++;
            }
            int extra=detail==1?2:detail*detail-1;
            if(budget<extra){result.add(face);continue;}
            budget-=extra;
            double phase=(face.region().ordinal()+1)*1.73+(face.segment()+1)*.137;
            for(var triangle:relief(t,detail,phase))result.add(new CutMesh.Face(triangle,face.region(),true,face.segment()));
        }
        int lips=0;
        for(var edge:boundaries.values()){
            if(edge.count!=1 || lips>=16 || budget==0 || edge.a.point().distanceToSqr(edge.b.point())<.025*.025)continue;
            Vec3 normal=edge.face.triangle().a().normal().normalize();
            var a=edge.a.lerp(edge.b,.34);var b=edge.a.lerp(edge.b,.66);var middle=a.lerp(b,.5);
            Vec3 outside=b.point().subtract(a.point()).normalize().cross(normal).normalize();
            double variation=.65+.35*Math.sin((lips+1)*2.17);
            var tip=new PlanarCut.Vertex(middle.point().add(outside.scale(.009*variation)).add(normal.scale(.014*variation)),normal,middle.u(),middle.v());
            result.add(new CutMesh.Face(oriented(a,b,tip,normal),edge.face.region(),true,edge.face.segment()));
            lips++;budget--;
        }
        return result;
    }
    /** Boundary vertices have exactly zero displacement; only the cap interior gains relief. */
    public static List<PlanarCut.Triangle> relief(PlanarCut.Triangle t,int detail,double phase){
        Vec3 n=t.a().normal().add(t.b().normal()).add(t.c().normal()).normalize();
        if(n.lengthSqr()<.5)n=t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).normalize();
        List<PlanarCut.Triangle> output=new ArrayList<>();
        if(detail<=1){
            var center=vertex(t,1.0/3,1.0/3,n,MAX_RELIEF*(.4+.6*Math.sin(phase)));
            output.add(oriented(t.a(),t.b(),center,n));output.add(oriented(t.b(),t.c(),center,n));output.add(oriented(t.c(),t.a(),center,n));return output;
        }
        PlanarCut.Vertex[][] grid=new PlanarCut.Vertex[detail+1][detail+1];
        for(int i=0;i<=detail;i++)for(int j=0;j<=detail-i;j++){
            double u=i/(double)detail,v=j/(double)detail;
            double edge=Math.min(u,Math.min(v,1-u-v));
            double height=edge<=1E-9?0:MAX_RELIEF*(.3+.7*Math.sin(phase+i*1.7+j*2.3))*Math.min(1,edge*detail);
            grid[i][j]=vertex(t,u,v,n,height);
        }
        for(int i=0;i<detail;i++)for(int j=0;j<detail-i;j++){
            output.add(oriented(grid[i][j],grid[i+1][j],grid[i][j+1],n));
            if(i+j<detail-1)output.add(oriented(grid[i+1][j],grid[i+1][j+1],grid[i][j+1],n));
        }
        return output;
    }
    private static PlanarCut.Vertex vertex(PlanarCut.Triangle t,double u,double v,Vec3 normal,double height){
        double w=1-u-v;Vec3 p=t.a().point().scale(w).add(t.b().point().scale(u)).add(t.c().point().scale(v)).add(normal.scale(height));
        return new PlanarCut.Vertex(p,normal,t.a().u()*w+t.b().u()*u+t.c().u()*v,t.a().v()*w+t.b().v()*u+t.c().v()*v);
    }
    private static PlanarCut.Triangle oriented(PlanarCut.Vertex a,PlanarCut.Vertex b,PlanarCut.Vertex c,Vec3 facing){
        Vec3 n=b.point().subtract(a.point()).cross(c.point().subtract(a.point())).normalize();
        if(n.dot(facing)<0){var swap=b;b=c;c=swap;n=n.scale(-1);}
        return new PlanarCut.Triangle(new PlanarCut.Vertex(a.point(),n,a.u(),a.v()),new PlanarCut.Vertex(b.point(),n,b.u(),b.v()),new PlanarCut.Vertex(c.point(),n,c.u(),c.v()));
    }
}
