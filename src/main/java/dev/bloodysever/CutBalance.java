package dev.bloodysever;
import java.util.*;
import net.minecraft.world.phys.Vec3;
/** Living cuts retain the pelvis connection; free corpses retain the larger connected side. */
public final class CutBalance {
    public record Partition(CutHistory.Operation operation,PlanarCut.Plane plane,List<CutMesh.Face> kept,List<CutMesh.Face> removed){}
    public static Partition choose(List<CutMesh.Face> input,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,Limb primary,WeaponSlice cut,boolean multi,java.util.function.Predicate<Limb> allowed){
        return choose(input,arm,poses,primary,cut,multi,allowed,false);
    }
    public static Partition choose(List<CutMesh.Face> input,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,Limb primary,WeaponSlice cut,boolean multi,java.util.function.Predicate<Limb> allowed,boolean rooted){
        var a=partition(input,arm,poses,primary,cut,multi,allowed,rooted);var b=partition(input,arm,poses,primary,flip(cut),multi,allowed,rooted);
        if(rooted){if(!keepsRoot(a,arm,poses))a=null;if(!keepsRoot(b,arm,poses))b=null;}
        else{if(!balanced(a,input,arm,poses))a=null;if(!balanced(b,input,arm,poses))b=null;}
        var best=a==null?b:b==null?a:volume(b.kept)>volume(a.kept)+1E-6?b:a;
        return best;
    }
    private static boolean keepsRoot(Partition split,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses){
        if(split==null)return false;var plane=CutMesh.planes(split.operation(),arm,poses).get(Limb.TORSO);if(plane==null)return true;
        var root=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(poses[arm.searchJointByName("Torso").getId()],Vec3.ZERO);
        return plane.distance(root)<=.006 && split.kept().stream().anyMatch(f->f.segment()==BodySegments.bit(Limb.TORSO,0));
    }
    private static boolean balanced(Partition split,List<CutMesh.Face> input,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses){if(split==null)return false;double retained=volume(split.kept);if(volume(split.removed)>retained+1E-6)return false;
        if(split.operation.detachedRemainders()!=0){var negative=CutMesh.clip(input,CutMesh.planes(split.operation,arm,poses),false,true);for(var region:Limb.values())if((split.operation.detachedRemainders()&region.bit())!=0 && volume(negative.stream().filter(f->f.region()==region).toList())>retained+1E-6)return false;}return true;}
    private static Partition partition(List<CutMesh.Face> input,yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.utils.math.OpenMatrix4f[] poses,Limb primary,WeaponSlice cut,boolean multi,java.util.function.Predicate<Limb> allowed,boolean rooted){
        var plane=CutHistory.plane(cut,arm,poses);if(plane==null)return null;Map<Limb,double[]> spans=new EnumMap<>(Limb.class);
        for(var f:input)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){var range=spans.computeIfAbsent(f.region(),l->new double[]{1E9,-1E9});double d=plane.distance(v.point());range[0]=Math.min(range[0],d);range[1]=Math.max(range[1],d);}
        var range=spans.get(primary);if(range==null || range[0]>-.008 || range[1]<.008)return null;
        Map<Limb,WeaponSlice> cuts=new EnumMap<>(Limb.class);
        for(var region:spans.keySet())if((multi || region==primary) && allowed.test(region) && spans.get(region)[1]>.008){String driver=region==primary?cut.driver():region.root;var j=arm.searchJointByName(driver);if(j==null)continue;var inverse=yesman.epicfight.api.utils.math.OpenMatrix4f.invert(poses[j.getId()],null);cuts.put(region,new WeaponSlice(driver,yesman.epicfight.api.utils.math.OpenMatrix4f.transform(inverse,plane.point()),WeaponSlice.direction(inverse,plane.normal()),cut.supportDrop()));}
        if(!cuts.containsKey(primary))return null;cuts.put(primary,cut);var operation=new CutHistory.Operation(cuts);var planes=CutMesh.planes(operation,arm,poses);var kept=CutMesh.clip(input,planes,false,true);var removed=CutMesh.clip(input,planes,true,true);int orphan=0;
        // Only material physically attached to a retained torso can stay on a living body.
        // Upper/lower limbs are separate nodes: a folded shin can lie on the kept
        // side of the plane while its entire knee connection lies on the removed side.
        int detachedSegments=0;
        if(input.stream().anyMatch(f->f.region()==Limb.TORSO)){
            var blocked=MaterialConnections.blocked(planes,arm,poses,false);
            var groups=MaterialConnections.segmentGroups(kept,blocked.attachments(),blocked.bends());int attached=0;double largest=-1;
            for(int group:groups)if((BodySegments.regionMask(group)&Limb.TORSO.bit())!=0){double size=volume(kept.stream().filter(f->(f.segment()&group)!=0).toList());if(rooted && (group&BodySegments.bit(Limb.TORSO,0))!=0){attached=group;break;}if(size>largest){largest=size;attached=group;}}
            if(attached!=0)for(var face:kept)if((face.segment()&attached)==0)detachedSegments|=face.segment();
        }
        for(var region:spans.keySet()){
            int mask=0;for(var face:kept)if(face.region()==region)mask|=face.segment();
            if(mask!=0 && (mask&~detachedSegments)==0)orphan|=region.bit();
        }
        int detached=detachedSegments;kept.removeIf(f->(f.segment()&detached)!=0);
        if(kept.isEmpty() || removed.isEmpty())return null;
        return new Partition(new CutHistory.Operation(cuts,orphan,detachedSegments),plane,kept,removed);
    }
    public static double volume(List<CutMesh.Face> faces){
        Map<Integer,Vec3> origins=new HashMap<>();Map<Integer,Double> sums=new HashMap<>();
        for(var f:faces)origins.putIfAbsent(f.segment(),f.triangle().a().point());
        for(var f:faces){var t=f.triangle();var o=origins.get(f.segment());sums.merge(f.segment(),t.a().point().subtract(o).dot(t.b().point().subtract(o).cross(t.c().point().subtract(o)))/6,Double::sum);}
        return sums.values().stream().mapToDouble(Math::abs).sum();
    }
    public static boolean reverse(List<CutMesh.Face> input,Map<Limb,PlanarCut.Plane> planes){
        double removed=volume(CutMesh.clip(input,planes,true,true)),kept=volume(CutMesh.clip(input,planes,false,true));
        return removed>kept+1E-6;
    }
    public static WeaponSlice flip(WeaponSlice s){return new WeaponSlice(s.driver(),s.point(),s.normal().scale(-1),0);}
}
