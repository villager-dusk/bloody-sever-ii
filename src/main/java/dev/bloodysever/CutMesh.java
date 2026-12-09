package dev.bloodysever;

import java.util.*;

/** Clip the already cut surface, including old caps, so repeat cuts never regenerate material. */
public final class CutMesh {
    public record Face(PlanarCut.Triangle triangle,Limb region,boolean cap,int segment){
        public Face(PlanarCut.Triangle triangle,Limb region,boolean cap){this(triangle,region,cap,BodySegments.bit(region,0));}
    }
    public static List<Face> retain(List<Face> faces,CutHistory.Operation op,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,boolean caps){
        var kept=clip(faces,planes(op,arm,poses),false,caps);if(op.detachedRemainders()!=0 || op.detachedSegments()!=0)kept.removeIf(f->(op.detachedRemainders()&f.region.bit())!=0 || (op.detachedSegments()&f.segment())!=0);return kept;
    }
    public static List<Face> retainForRender(List<Face> faces,CutHistory.Operation op,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,boolean caps){
        var kept=clipForRender(faces,planes(op,arm,poses),false,caps);kept.removeIf(f->(op.detachedRemainders()&f.region.bit())!=0 || (op.detachedSegments()&f.segment())!=0);return kept;
    }
    public static List<Face> clip(List<Face> input,Map<Limb,PlanarCut.Plane> planes,boolean positive,boolean caps){
        return clip(input,planes,positive,caps,false);
    }
    public static List<Face> clipForRender(List<Face> input,Map<Limb,PlanarCut.Plane> planes,boolean positive,boolean caps){
        return clip(input,planes,positive,caps,true);
    }
    private static List<Face> clip(List<Face> input,Map<Limb,PlanarCut.Plane> planes,boolean positive,boolean caps,boolean joinSkinSegments){
        List<Face> result=new ArrayList<>();Map<Integer,List<PlanarCut.Segment>> edges=new HashMap<>();Map<Integer,Limb> regions=new HashMap<>();Set<Integer> existingCaps=new HashSet<>();
        Map<Integer,List<Face>> sources=new HashMap<>();
        Map<Integer,PlanarCut.Plane> groupedPlanes=new LinkedHashMap<>();Map<Limb,Integer> planeKeys=new EnumMap<>(Limb.class);Map<Integer,List<PlanarCut.Triangle>> covered=new HashMap<>();
        if(joinSkinSegments)for(var entry:planes.entrySet()){
            int key=-1;for(var group:groupedPlanes.entrySet())if(group.getValue().normal().dot(entry.getValue().normal())>1-1E-8 && Math.abs(group.getValue().distance(entry.getValue().point()))<1E-4){key=group.getKey();break;}
            if(key<0){key=groupedPlanes.size();groupedPlanes.put(key,entry.getValue());}planeKeys.put(entry.getKey(),key);
        }
        for(var face:input){
            var plane=planes.get(face.region);if(plane==null){if(!positive)result.add(face);continue;}
            var t=face.triangle;
            boolean coplanar=Math.abs(plane.distance(t.a().point()))<1E-7 && Math.abs(plane.distance(t.b().point()))<1E-7 && Math.abs(plane.distance(t.c().point()))<1E-7;
            if(coplanar && t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).dot(plane.normal())*(positive?1:-1)>1E-12)continue;
            int key=joinSkinSegments?planeKeys.get(face.region):face.segment();
            if(coplanar)existingCaps.add(key);
            if(coplanar && joinSkinSegments)covered.computeIfAbsent(key,k->new ArrayList<>()).add(t);
            var pieces=PlanarCut.triangles(PlanarCut.clip(t.a(),t.b(),t.c(),plane,positive));for(var piece:pieces){boolean bloody=face.cap || caps && coplanar;result.add(new Face(bloody && !face.cap?PlanarCut.bloodyFace(piece,plane.normal().scale(positive?-1:1)):piece,face.region,bloody,face.segment));}
            if(caps && !pieces.isEmpty()){var edge=PlanarCut.intersection(t.a(),t.b(),t.c(),plane);if(edge!=null){edges.computeIfAbsent(key,k->new ArrayList<>()).add(edge);regions.put(key,face.region);sources.computeIfAbsent(key,k->new ArrayList<>()).add(face);}}
        }
        if(caps)edges.forEach((key,segments)->{if(!joinSkinSegments && existingCaps.contains(key))return;var region=regions.get(key);var plane=joinSkinSegments?groupedPlanes.get(key):planes.get(region);var n=plane.normal().scale(positive?-1:1);var generated=PlanarCut.caps(segments,n,joinSkinSegments?1E-4:1E-5);
            if(joinSkinSegments)for(var old:covered.getOrDefault(key,List.of())){var uncovered=new ArrayList<PlanarCut.Triangle>();for(var t:generated)uncovered.addAll(PlanarCut.subtract(t,old,n));generated=uncovered;}
            for(var t:generated){int segment=key;var materialRegion=region;if(joinSkinSegments){var center=t.a().point().add(t.b().point()).add(t.c().point()).scale(1/3.0);var source=sources.get(key).stream().min(Comparator.comparingDouble(f->MaterialConnections.distance(center,f.triangle()))).orElseThrow();segment=source.segment();materialRegion=source.region();}result.add(new Face(t,materialRegion,true,segment));}});
        // A plane exactly on an elbow/knee can leave the neighboring half as
        // one coplanar sheet. It has no material thickness and must not become
        // an extra rigid body (or contribute origin-dependent signed volume).
        var depth=new HashMap<Integer,Double>();
        for(var face:result){var plane=planes.get(face.region());if(plane==null)continue;for(var v:List.of(face.triangle().a(),face.triangle().b(),face.triangle().c()))depth.merge(face.segment(),Math.abs(plane.distance(v.point())),Math::max);}
        result.removeIf(f->depth.containsKey(f.segment()) && depth.get(f.segment())<1E-5);
        return result;
    }
    public static Map<Limb,PlanarCut.Plane> planes(CutHistory.Operation op,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses){
        Map<Limb,PlanarCut.Plane> result=new EnumMap<>(Limb.class);op.planes().forEach((l,p)->{var plane=CutHistory.plane(p,arm,poses);if(plane!=null)result.put(l,plane);});return result;
    }
}
