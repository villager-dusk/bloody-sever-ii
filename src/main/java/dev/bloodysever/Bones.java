package dev.bloodysever;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.*;
import yesman.epicfight.api.utils.math.*;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.model.armature.HumanoidArmature;

public final class Bones {
    public static net.minecraft.world.InteractionHand attackingHand(LivingEntity entity) {
        var p=patch(entity);
        var hand=p==null?null:p.getAttackingHand();
        // Epic Fight returns null during link animations and vanilla attacks.
        return hand==null?net.minecraft.world.InteractionHand.MAIN_HAND:hand;
    }
    public static LivingEntityPatch<?> patch(LivingEntity e) {
        return EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
    }
    public static boolean supported(LivingEntity e) {
        return nativeSkeleton(e) || ModelAnatomy.supports(e) || FallbackAnatomy.supports(e);
    }
    public static boolean nativeSkeleton(LivingEntity e) {
        var p=patch(e);
        return p!=null && p.getArmature() instanceof HumanoidArmature;
    }
    // Epic Fight's collider coordinates invert X/Z. Match its model transform,
    // then convert once to Minecraft world coordinates for both participants.
    public static OpenMatrix4f modelWorld(LivingEntityPatch<?> p, float partial) {
        return OpenMatrix4f.createScale(-1,1,-1).mulBack(p.getModelMatrix(partial));
    }
    public static OpenMatrix4f joint(LivingEntityPatch<?> p, String name, float partial) {
        Joint j=p.getArmature().searchJointByName(name);
        if(j==null) return null;
        return p.getArmature().getBindedTransformFor(p.getAnimator().getPose(partial),j);
    }
    public static Vec3 local(LivingEntityPatch<?> p, String name, float partial) {
        var m=joint(p,name,partial);
        return m==null?Vec3.ZERO:OpenMatrix4f.transform(m,Vec3.ZERO);
    }
    public static Vec3 world(LivingEntityPatch<?> p, String name, float partial) {
        return p.getOriginal().position().add(0,-BodySupport.drop(p.getOriginal()),0).add(OpenMatrix4f.transform(modelWorld(p,partial),local(p,name,partial)));
    }
    public static Vec3 direction(LivingEntityPatch<?> p,Limb limb,float partial) {
        return worldFrame(p,limb,partial,false).normal();
    }
    public static CutGeometry.Frame worldFrame(LivingEntityPatch<?> p,Limb limb,float partial,boolean detached) {
        return CutGeometry.frame(p,limb,partial,detached).transform(modelWorld(p,partial)).translated(p.getOriginal().position().add(0,-BodySupport.drop(p.getOriginal()),0));
    }
    public static Vec3 limbCenter(LivingEntityPatch<?> p,Limb limb,float partial){
        Vec3 bind=switch(limb){
            case HEAD -> new Vec3(0,1.75,0);
            case LEFT_ARM -> new Vec3(-.375,1.125,0);
            case RIGHT_ARM -> new Vec3(.375,1.125,0);
            case LEFT_LEG -> new Vec3(-.125,.375,0);
            case RIGHT_LEG -> new Vec3(.125,.375,0);
            case TORSO -> new Vec3(0,1.125,0);
        };
        var j=p.getArmature().searchJointByName(limb.root);
        var skin=OpenMatrix4f.mul(joint(p,limb.root,partial),j.getToOrigin(),null);
        return p.getOriginal().position().add(0,-BodySupport.drop(p.getOriginal()),0).add(OpenMatrix4f.transform(modelWorld(p,partial),OpenMatrix4f.transform(skin,bind)));
    }
    public record Hit(Limb limb,String joint,Vec3 point,double distanceSquared) {}
    public record RayDistance(double distanceSquared,double depth) {}
    /** Closest approach between a forward eye ray and a finite limb segment. */
    public static RayDistance raySegment(Vec3 eye,Vec3 look,Vec3 start,Vec3 end) {
        Vec3 d=look.normalize(),v=end.subtract(start),w=eye.subtract(start);
        double c=v.lengthSqr();
        if(c<1.0E-10){double depth=Math.max(0,start.subtract(eye).dot(d));return new RayDistance(start.distanceToSqr(eye.add(d.scale(depth))),depth);}
        double b=d.dot(v),dd=d.dot(w),e=v.dot(w),den=c-b*b;
        double depth=den>1.0E-10?(b*e-c*dd)/den:0;
        double u=Math.max(0,Math.min(1,(e+b*Math.max(0,depth))/c));
        depth=Math.max(0,start.add(v.scale(u)).subtract(eye).dot(d));
        u=Math.max(0,Math.min(1,(e+b*depth)/c));
        depth=Math.max(0,start.add(v.scale(u)).subtract(eye).dot(d));
        return new RayDistance(start.add(v.scale(u)).distanceToSqr(eye.add(d.scale(depth))),depth);
    }
    public static Hit selectHit(LivingEntity attacker,LivingEntity target,int missing) {
        if(ModelAnatomy.supports(target))return ModelCuts.select(attacker,target);
        if(!nativeSkeleton(target))return FallbackAnatomy.select(attacker,target,missing);
        if(SeverConfig.WEAPON_CUTS.get())return selectRemaining(attacker,target);
        Hit fallback=closest(attacker,target,missing);
        if(fallback==null || !SeverConfig.AIM_ASSIST.get())return fallback;
        // Camera yaw/pitch come from the player's movement packets. The living
        // entity's animated head yaw can lag or be altered by combat animations.
        Vec3 eye=attacker.getEyePosition(),look=Vec3.directionFromRotation(attacker.getXRot(),attacker.getYRot()).normalize();
        // A successful sweep can damage entities behind the player; those
        // must not acquire an aimed dismemberment from an infinite line.
        if(target.getBoundingBox().getCenter().subtract(eye).dot(look)<=0)return null;
        var p=patch(target);var a=patch(attacker);
        Vec3 weapon=world(a,attackingHand(attacker)==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R",1);
        Hit best=null;double bestDepth=Double.MAX_VALUE;
        for(Limb l:Limb.values()) {
            if(!CutHistory.available(target,l) || (missing&l.bit())!=0)continue;
            Vec3 start=world(p,l.root,1),end;
            if(l==Limb.HEAD){var m=joint(p,l.root,1);end=target.position().add(0,-BodySupport.drop(target),0).add(OpenMatrix4f.transform(modelWorld(p,1),OpenMatrix4f.transform(m,new Vec3(0,.48,0))));}
            else if(l==Limb.TORSO)end=world(p,"Chest",1).add(0,.2,0);
            else if(l==Limb.LEFT_ARM || l==Limb.RIGHT_ARM)end=world(p,l==Limb.LEFT_ARM?"Tool_L":"Tool_R",1);
            else {Vec3 knee=world(p,l.end,1);end=start.add(knee.subtract(start).scale(2));}
            double radius=(l==Limb.HEAD || l==Limb.TORSO?.24:.125)*(target.isBaby()?.5:1)+SeverConfig.AIM_TOLERANCE.get();
            var ray=raySegment(eye,look,start,end);
            if(ray.depth()<=0 || ray.distanceSquared()>radius*radius)continue;
            double contact=Math.max(0,ray.depth()-Math.sqrt(Math.max(0,radius*radius-ray.distanceSquared())));
            // Pick the first aimed limb. Weapon-bone distance breaks overlaps.
            Hit candidate=null;
            for(Joint j:p.getArmature().rootJoint.getAllJoints())if(l.contains(p.getArmature(),j)){
                Vec3 pos=world(p,j.getName(),1);double dist=pos.distanceToSqr(weapon);
                if(candidate==null || dist<candidate.distanceSquared())candidate=new Hit(l,j.getName(),pos,dist);
            }
            if(candidate!=null && (contact<bestDepth-0.02 || Math.abs(contact-bestDepth)<=0.02 && (best==null || candidate.distanceSquared()<best.distanceSquared()))){best=candidate;bestDepth=contact;}
        }
        return best==null?fallback:best;
    }
    private static Hit selectRemaining(LivingEntity attacker,LivingEntity target){
        Vec3 eye=attacker.getEyePosition(),look=Vec3.directionFromRotation(attacker.getXRot(),attacker.getYRot()).normalize();
        if(target.getBoundingBox().getCenter().subtract(eye).dot(look)<=0 && SeverConfig.AIM_ASSIST.get())return null;
        var a=patch(attacker);var t=patch(target);Vec3 weapon=nativeSkeleton(attacker)?world(a,attackingHand(attacker)==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R",1):eye.add(look.scale(.6));
        Hit closest=null,aimed=null;double depth=Double.POSITIVE_INFINITY;
        var model=modelWorld(t,1);var origin=target.position().add(0,-BodySupport.drop(target),0);
        for(var face:CutVolumes.remaining(target)){
            var l=face.region();if(!CutHistory.available(target,l))continue;
            var triangle=face.triangle();Vec3 x=origin.add(OpenMatrix4f.transform(model,triangle.a().point())),y=origin.add(OpenMatrix4f.transform(model,triangle.b().point())),z=origin.add(OpenMatrix4f.transform(model,triangle.c().point()));
            Vec3 center=x.add(y).add(z).scale(1.0/3);double dist=center.distanceToSqr(weapon);
            var candidate=new Hit(l,l.root,center,dist);if(closest==null || dist<closest.distanceSquared())closest=candidate;
            double ray=rayTriangle(eye,look,x,y,z);if(ray>=0 && ray<depth){depth=ray;aimed=new Hit(l,l.root,eye.add(look.scale(ray)),dist);}
        }
        return SeverConfig.AIM_ASSIST.get() && aimed!=null?aimed:closest;
    }
    public static double rayTriangle(Vec3 origin,Vec3 direction,Vec3 a,Vec3 b,Vec3 c){
        Vec3 ab=b.subtract(a),ac=c.subtract(a),p=direction.cross(ac);double det=ab.dot(p);if(Math.abs(det)<1E-10)return -1;
        Vec3 s=origin.subtract(a);double u=s.dot(p)/det;if(u<0 || u>1)return -1;Vec3 q=s.cross(ab);double v=direction.dot(q)/det;if(v<0 || u+v>1)return -1;
        double depth=ac.dot(q)/det;return depth>=0?depth:-1;
    }
    public static Hit closest(LivingEntity attacker,LivingEntity target,int missing) {
        if(ModelAnatomy.supports(target))return ModelCuts.select(attacker,target);
        if(!nativeSkeleton(target))return FallbackAnatomy.select(attacker,target,missing);
        var a=patch(attacker); var t=patch(target);
        if(a==null || t==null) return null;
        String tool=attackingHand(attacker)==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R";
        if(a.getArmature().searchJointByName(tool)==null) return null;
        Vec3 weapon=world(a,tool,1);
        Pose pose=t.getAnimator().getPose(1);
        var model=modelWorld(t,1);var origin=target.position().add(0,-BodySupport.drop(target),0);
        Hit best=null;
        for(Joint j:t.getArmature().rootJoint.getAllJoints()) {
            Limb limb=Limb.forJoint(t.getArmature(),j);
            // Rank only remaining detachable anatomy. Torso and helper joints
            // cannot win the minimum and block all later dismemberments.
            if(limb==null || !CutHistory.available(target,limb) || (missing & limb.bit())!=0) continue;
            Vec3 pos=origin.add(OpenMatrix4f.transform(model,
                OpenMatrix4f.transform(t.getArmature().getBindedTransformFor(pose,j),Vec3.ZERO)));
            double dist=pos.distanceToSqr(weapon);
            if(best==null || dist<best.distanceSquared) best=new Hit(limb,j.getName(),pos,dist);
        }
        return best;
    }
}
