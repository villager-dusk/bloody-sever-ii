package dev.bloodysever;

import java.util.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Server-side posed human volumes validate contact and estimate the fragment's physical pivot. */
public final class CutVolumes {
    public record Result(CutHistory.Operation operation,Vec3 center,double bodyDrop,double size){}
    public record Opening(Limb region,Vec3 center,Vec3 normal){}
    public static Vec3 remainderCenter(LivingEntity e,Limb region,WeaponSlice cut){
        var patch=Bones.patch(e);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);
        var input=posed(arm,poses,Wounds.mask(e),Wounds.data(e).getCompound("Slices"));input.removeIf(f->f.region()!=region);var faces=CutMesh.clip(input,Map.of(region,CutHistory.plane(cut,arm,poses)),false,true);
        Vec3 sum=Vec3.ZERO;int count=0;for(var f:faces)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){sum=sum.add(v.point());count++;}
        return e.position().add(0,-BodySupport.drop(e),0).add(OpenMatrix4f.transform(Bones.modelWorld(patch,1),count==0?Vec3.ZERO:sum.scale(1.0/count)));
    }
    public static List<Opening> openings(LivingEntity e){
        Map<String,Vec3[]> sums=new LinkedHashMap<>();Map<String,Limb> regions=new HashMap<>();Map<String,Double> areas=new HashMap<>();
        for(var f:remaining(e))if(f.cap()){
            var t=f.triangle();var n=t.a().normal();double area=t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2;if(area<1E-8)continue;
            String key=f.region()+":"+Math.round(n.x*1000)+":"+Math.round(n.y*1000)+":"+Math.round(n.z*1000)+":"+Math.round(t.a().point().dot(n)*1000);
            var sum=sums.computeIfAbsent(key,k->new Vec3[]{Vec3.ZERO,n});sum[0]=sum[0].add(t.a().point().add(t.b().point()).add(t.c().point()).scale(area/3));areas.merge(key,area,Double::sum);regions.put(key,f.region());
        }
        var model=Bones.modelWorld(Bones.patch(e),1);List<Opening> result=new ArrayList<>();
        sums.forEach((key,sum)->result.add(new Opening(regions.get(key),e.position().add(0,-BodySupport.drop(e),0).add(OpenMatrix4f.transform(model,sum[0].scale(1/areas.get(key)))),WeaponSlice.direction(model,sum[1]))));return result;
    }
    private static void box(List<CutMesh.Face> faces,Limb region,int half,OpenMatrix4f skin,double x0,double y0,double z0,double x1,double y1,double z1){
        var vertices=new PlanarCut.Vertex[8];for(int i=0;i<8;i++)vertices[i]=new PlanarCut.Vertex(OpenMatrix4f.transform(skin,new Vec3((i&1)==0?x0:x1,(i&2)==0?y0:y1,(i&4)==0?z0:z1)),new Vec3(0,1,0),0,0);
        for(int[] f:new int[][]{{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}}){faces.add(new CutMesh.Face(new PlanarCut.Triangle(vertices[f[0]],vertices[f[1]],vertices[f[2]]),region,false,BodySegments.bit(region,half)));faces.add(new CutMesh.Face(new PlanarCut.Triangle(vertices[f[0]],vertices[f[2]],vertices[f[3]]),region,false,BodySegments.bit(region,half)));}
    }
    public static List<CutMesh.Face> remaining(LivingEntity e){
        var patch=Bones.patch(e);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);
        return posed(arm,poses,Wounds.mask(e),Wounds.data(e).getCompound("Slices"));
    }
    public static List<CutMesh.Face> posed(yesman.epicfight.api.model.Armature arm,OpenMatrix4f[] poses,int missing,net.minecraft.nbt.CompoundTag slices){
        if(ModelAnatomy.supports(arm))return ModelAnatomy.posed(arm,poses,missing,slices);
        var history=CutHistory.read(slices);int partial=0;for(var operation:history)partial|=operation.mask();
        List<CutMesh.Face> faces=new ArrayList<>();
        for(var l:Limb.values()){
            if((missing&~partial&l.bit())!=0)continue;
            String[] joints=l==Limb.TORSO?new String[]{"Torso","Chest"}:l==Limb.HEAD?new String[]{"Head"}:new String[]{l.root,l.end};
            for(int half=0;half<joints.length;half++){
                var j=arm.searchJointByName(joints[half]);var skin=OpenMatrix4f.mul(poses[j.getId()],j.getToOrigin(),null);
                double x=l==Limb.RIGHT_ARM?.375:l==Limb.LEFT_ARM?-.375:l==Limb.RIGHT_LEG?.125:l==Limb.LEFT_LEG?-.125:0;
                if(l==Limb.HEAD)box(faces,l,half,skin,-.25,1.5,-.25,.25,2,.25);
                else if(l==Limb.TORSO)box(faces,l,half,skin,-.25,half==0?.75:1.125,-.125,.25,half==0?1.125:1.5,.125);
                else {boolean leg=l==Limb.LEFT_LEG || l==Limb.RIGHT_LEG;double low=(leg?0:.75)+(half==0?.375:0);box(faces,l,half,skin,x-.125,low,-.125,x+.125,low+.375,.125);}
            }
        }
        for(var op:history)faces=CutMesh.retain(faces,op,arm,poses,true);
        return faces;
    }
    public static Result prepare(LivingEntity e,Limb primary,WeaponSlice cut){
        if(!CutHistory.available(e,primary))return null;
        var patch=Bones.patch(e);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);
        var split=CutBalance.choose(posed(arm,poses,Wounds.mask(e),Wounds.data(e).getCompound("Slices")),arm,poses,primary,cut,SeverConfig.MULTI_CUTS.get(),l->CutHistory.available(e,l),true);if(split==null)return null;
        var op=split.operation();var kept=split.kept();var removed=split.removed();
        double x0=1E9,y0=1E9,z0=1E9,x1=-1E9,y1=-1E9,z1=-1E9,bodyBottom=1E9;
        var model=Bones.modelWorld(patch,1);
        for(var f:removed)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){var p=OpenMatrix4f.transform(model,v.point());x0=Math.min(x0,p.x);y0=Math.min(y0,p.y);z0=Math.min(z0,p.z);x1=Math.max(x1,p.x);y1=Math.max(y1,p.y);z1=Math.max(z1,p.z);}
        for(var f:kept)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c()))bodyBottom=Math.min(bodyBottom,OpenMatrix4f.transform(model,v.point()).y);
        // The model-space matrices already include the -X/-Z world-axis correction.
        Vec3 center=e.position().add(0,-BodySupport.drop(e),0).add(new Vec3((x0+x1)/2,(y0+y1)/2,(z0+z1)/2));
        return new Result(op,center,Math.max(0,Math.min(1.8,bodyBottom)),Math.max(.1,Math.min(3,Math.max(x1-x0,Math.max(y1-y0,z1-z0)))));
    }
}


