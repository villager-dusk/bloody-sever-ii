package dev.bloodysever;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Contact and cutting for the four explicitly mapped non-humanoid EF models. */
public final class ModelCuts {
    private ModelCuts(){}
    private static List<CutMesh.Face> remaining(LivingEntity e){var p=Bones.patch(e);return ModelAnatomy.posed(p.getArmature(),p.getArmature().getPoseAsTransformMatrix(p.getAnimator().getPose(1),false),Wounds.mask(e),Wounds.data(e).getCompound("Slices"));}
    public static CutBalance.Partition partition(List<CutMesh.Face> faces,yesman.epicfight.api.model.Armature arm,OpenMatrix4f[] poses,Limb primary,WeaponSlice cut){
        var plane=CutHistory.plane(cut,arm,poses);Map<Limb,WeaponSlice> cuts=new EnumMap<>(Limb.class);cuts.put(primary,cut);
        if(SeverConfig.MULTI_CUTS.get())for(var region:Limb.values())if(region!=primary && region!=Limb.TORSO){
            double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;for(var face:faces)if(face.region()==region)for(var v:List.of(face.triangle().a(),face.triangle().b(),face.triangle().c())){double d=plane.distance(v.point());low=Math.min(low,d);high=Math.max(high,d);}
            if(low<-.008 && high>.008){String root=ModelAnatomy.root(arm,region);var inverse=OpenMatrix4f.invert(poses[arm.searchJointByName(root).getId()],null);cuts.put(region,new WeaponSlice(root,OpenMatrix4f.transform(inverse,plane.point()),WeaponSlice.direction(inverse,plane.normal()),0));}
        }
        var operation=new CutHistory.Operation(cuts);var planes=CutMesh.planes(operation,arm,poses);var kept=CutMesh.clip(faces,planes,false,true);var removed=CutMesh.clip(faces,planes,true,true);
        if(kept.isEmpty() || removed.isEmpty())return null;
        if(CutBalance.volume(removed)>CutBalance.volume(kept)+1E-6){cuts.replaceAll((l,s)->CutBalance.flip(s));cut=cuts.get(primary);operation=new CutHistory.Operation(cuts);planes=CutMesh.planes(operation,arm,poses);kept=CutMesh.clip(faces,planes,false,true);removed=CutMesh.clip(faces,planes,true,true);}
        return new CutBalance.Partition(operation,CutHistory.plane(cut,arm,poses),kept,removed);
    }
    public static Bones.Hit select(LivingEntity attacker,LivingEntity target){
        var patch=Bones.patch(target);var matrix=Bones.modelWorld(patch,1);var origin=target.position();Vec3 eye=attacker.getEyePosition(),look=attacker.getLookAngle();Bones.Hit aimed=null,nearest=null;double depth=Double.POSITIVE_INFINITY,distance=Double.POSITIVE_INFINITY;
        for(var face:remaining(target)){
            var l=face.region();if(l==Limb.TORSO || !CutHistory.available(target,l))continue;var t=face.triangle();Vec3 a=origin.add(OpenMatrix4f.transform(matrix,t.a().point())),b=origin.add(OpenMatrix4f.transform(matrix,t.b().point())),c=origin.add(OpenMatrix4f.transform(matrix,t.c().point()));
            Vec3 center=a.add(b).add(c).scale(1/3.0);double d=MaterialConnections.distance(eye,new PlanarCut.Triangle(new PlanarCut.Vertex(a,Vec3.ZERO,0,0),new PlanarCut.Vertex(b,Vec3.ZERO,0,0),new PlanarCut.Vertex(c,Vec3.ZERO,0,0)));
            if(d<distance){distance=d;nearest=new Bones.Hit(l,ModelAnatomy.root(patch.getArmature(),l),center,d);}
            double ray=Bones.rayTriangle(eye,look,a,b,c);if(ray>=0 && ray<depth){depth=ray;aimed=new Bones.Hit(l,ModelAnatomy.root(patch.getArmature(),l),eye.add(look.scale(ray)),d);}
        }return SeverConfig.AIM_ASSIST.get() && aimed!=null?aimed:nearest;
    }
    public static boolean sever(LivingEntity victim,Limb limb,LivingEntity attacker){
        if(!(victim.level() instanceof ServerLevel level) || limb==Limb.TORSO || !CutHistory.available(victim,limb))return false;
        var patch=Bones.patch(victim);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);var faces=remaining(victim);
        var material=faces.stream().filter(f->f.region()==limb).toList();if(material.isEmpty())return false;
        var model=Bones.modelWorld(patch,1);String driver=ModelAnatomy.root(arm,limb);var joint=arm.searchJointByName(driver);if(joint==null)return false;
        Vec3 center=Vec3.ZERO;int count=0;for(var face:material)for(var v:List.of(face.triangle().a(),face.triangle().b(),face.triangle().c())){center=center.add(v.point());count++;}center=center.scale(1.0/count);
        Vec3 attachment=OpenMatrix4f.transform(poses[joint.getId()],Vec3.ZERO),out=center.subtract(attachment).normalize();if(out.lengthSqr()<.5)out=new Vec3(0,1,0);
        Vec3 worldCenter=victim.position().add(OpenMatrix4f.transform(model,center));WeaponSlice cut=null;CutHistory.Operation operation=null;List<CutMesh.Face> removed=material;
        if(SeverConfig.WEAPON_CUTS.get()){
            Vec3 normal=out;var sweep=attacker==null?null:WeaponTrajectory.captureAt(attacker,worldCenter);
            if(sweep!=null){var inv=OpenMatrix4f.invert(model,null);normal=WeaponSlice.direction(inv,sweep.normal());if(normal.dot(out)<0)normal=normal.scale(-1);}
            var inverse=OpenMatrix4f.invert(poses[joint.getId()],null);if(inverse==null)return false;
            cut=new WeaponSlice(driver,OpenMatrix4f.transform(inverse,center),WeaponSlice.direction(inverse,normal),0);operation=new CutHistory.Operation(Map.of(limb,cut));
            var split=partition(faces,arm,poses,limb,cut);if(split==null)return false;operation=split.operation();cut=operation.planes().get(limb);removed=split.removed();
        }
        if(!ProgressiveCuts.allow(victim,limb,cut,attacker))return true;
        int previousMissing=Wounds.mask(victim);var previous=Wounds.data(victim).getCompound("Slices").copy();var drop=new SeveredLimb(BloodySever.LIMB.get(),level);
        Vec3 pivot=Vec3.ZERO;count=0;for(var face:removed)for(var v:List.of(face.triangle().a(),face.triangle().b(),face.triangle().c())){pivot=pivot.add(v.point());count++;}pivot=victim.position().add(OpenMatrix4f.transform(model,pivot.scale(1.0/count)));
        drop.initializeModel(victim,limb,pivot);drop.priorSlices=previous;drop.sourceMissing=previousMissing;
        Vec3 worldPoint=victim.position().add(OpenMatrix4f.transform(model,cut==null?attachment:center)),worldNormal=WeaponSlice.direction(model,cut==null?out:CutHistory.plane(cut,arm,poses).normal());
        drop.cutOffset=worldPoint.subtract(pivot);drop.normal=worldNormal.scale(-1);
        Vec3 u=worldNormal.cross(Math.abs(worldNormal.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize().scale(.12),v=worldNormal.cross(u).normalize().scale(.12);drop.cutU=u;drop.cutV=v;
        if(cut!=null){drop.slice=cut;drop.fragment=operation;CutHistory.append(victim,operation);}
        else drop.manualCutCap=true;
        if(operation==null)Wounds.add(victim,limb);else for(var l:operation.planes().keySet()){Wounds.add(victim,l);Wounds.data(victim).putLong(l.name(),level.getGameTime()+SeverConfig.BLEED_TICKS.get());}
        CorpseCuts.livingCut(attacker,victim);RigidBody.configure(drop,arm);
        Vec3 force=attacker==null?worldNormal:worldPoint.subtract(attacker.position()).normalize();drop.setDeltaMovement(force.scale(.22).add(0,.25,0));var spawned=FragmentPieces.spawn(level,drop,arm);
        if(operation==null)Blood.burst(level,victim,worldPoint,worldNormal);
        else for(var opening:CutVolumes.openings(victim))if(operation.planes().containsKey(opening.region()))Blood.burst(level,victim,opening.center(),opening.normal());
        for(var piece:spawned)Blood.burst(level,victim,CorpseCuts.world(piece,piece.cutOffset),RigidBody.rotate(piece.normal,piece.getYRot(),piece.getXRot(),piece.roll()));
        CutFeedback.success(level,worldPoint,attacker,victim);Network.sync(victim);return true;
    }
}
