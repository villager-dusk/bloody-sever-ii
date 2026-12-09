package dev.bloodysever;

import java.lang.reflect.Field;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.collider.Collider;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

public final class WeaponTrajectory {
    private record Timing(long tick,AttackAnimation attack,AttackAnimation.Phase phase,float from,float to,java.util.Set<java.util.UUID> hits){}
    private static final java.util.Map<LivingEntity,Timing> CONTACTS=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final ThreadLocal<AttackAnimation> DAMAGE_ANIMATION=new ThreadLocal<>();
    public static void damageAnimation(AttackAnimation attack){if(attack==null)DAMAGE_ANIMATION.remove();else DAMAGE_ANIMATION.set(attack);}
    public static boolean contacted(LivingEntity attacker,net.minecraft.world.entity.Entity target){var t=CONTACTS.get(attacker);return t!=null && t.tick==attacker.level().getGameTime() && t.hits.contains(target.getUUID());}
    public static void contact(LivingEntity attacker,AttackAnimation attack,AttackAnimation.Phase phase,float from,float to,java.util.List<net.minecraft.world.entity.Entity> hits){var ids=new java.util.HashSet<java.util.UUID>();for(var e:hits)ids.add(e.getUUID());CONTACTS.put(attacker,new Timing(attacker.level().getGameTime(),attack,phase,from,to,ids));}
    private static Timing timing(LivingEntity attacker){
        var patch=Bones.patch(attacker);if(patch==null)return null;var player=patch.getAnimator().getPlayerFor(null);if(player==null)return null;
        var requested=DAMAGE_ANIMATION.get();var current=player.getAnimation().get().getRealAnimation().get();var noted=CONTACTS.get(attacker);
        AttackAnimation attack=requested!=null?requested:current instanceof AttackAnimation a?a:null;if(attack==null)return null;
        if(noted!=null && noted.tick==attacker.level().getGameTime() && noted.attack==attack && (requested!=null || Math.abs(player.getElapsedTime()-noted.to)<.002F))return noted;
        var phase=attack.getPhaseByTime(player.getElapsedTime());return new Timing(attacker.level().getGameTime(),attack,phase,player.getPrevElapsedTime(),player.getElapsedTime(),java.util.Set.of());
    }
    /** Invisible/root-driven slashes have no visible blade at impact. Use their actual collision plane. */
    private static Vec3 rootNormal(LivingEntity attacker,Timing timing,net.minecraft.world.entity.Entity target,Vec3 point){
        if(target==null || !timing.hits.contains(target.getUUID()))return null;
        for(var pair:timing.phase.getColliders())if(pair.getFirst().getName().equals("Root") && pair.getSecond()!=null){
            var patch=Bones.patch(attacker);var pose=new yesman.epicfight.api.animation.Pose();pose.putJointData("Root",yesman.epicfight.api.animation.JointTransform.empty());timing.attack.modifyPose(timing.attack,pose,patch,timing.to,1);
            var local=pose.orElseEmpty("Root").getAnimationBoundMatrix(patch.getArmature().rootJoint,new OpenMatrix4f()).removeTranslation();
            var probe=new SeveredLimb(BloodySever.LIMB.get(),attacker.level());probe.setBoundingBox(new AABB(point,point).inflate(.12));
            var parts=colliderParts(pair.getSecond());boolean multiple=pair.getSecond() instanceof yesman.epicfight.api.collider.MultiCollider<?>;
            int samples=multiple?Math.max(parts.size(),Math.round((parts.size()+timing.attack.getProperty(yesman.epicfight.api.animation.property.AnimationProperty.AttackAnimationProperty.EXTRA_COLLIDERS).orElse(0))*timing.attack.getPlaySpeed(patch,timing.attack))):1;
            for(int i=0;i<samples;i++){float partial=samples==1?1:i/(float)(samples-1);var template=parts.get(samples==1?0:Math.min(parts.size()-1,(int)(partial*(parts.size()-1))));if(!(template instanceof yesman.epicfight.api.collider.OBBCollider))continue;
                double x=patch.getXOld()+(attacker.getX()-patch.getXOld())*partial,y=patch.getYOld()+(attacker.getY()-patch.getYOld())*partial,z=patch.getZOld()+(attacker.getZ()-patch.getZOld())*partial;
                var matrix=OpenMatrix4f.mul(OpenMatrix4f.createTranslation((float)-x,(float)y,(float)-z).mulBack(patch.getModelMatrix(partial)),local,null);
                var collider=(yesman.epicfight.api.collider.OBBCollider)template.deepCopy();collider.transform(matrix);if(!collider.isCollide(probe))continue;
                Vec3 axis=colliderCutAxis((yesman.epicfight.api.collider.OBBCollider)template);
                if(axis!=null)return WeaponSlice.direction(OpenMatrix4f.createScale(-1,1,-1).mulBack(matrix),axis);
            }
        }return null;
    }
    static Vec3 colliderCutAxis(yesman.epicfight.api.collider.OBBCollider collider){
        var size=collider.serialize(null).getList("size",net.minecraft.nbt.Tag.TAG_DOUBLE);
        if(size.size()!=3)return null;
        double x=Math.abs(size.getDouble(0)),y=Math.abs(size.getDouble(1)),z=Math.abs(size.getDouble(2));
        if(!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || Math.max(x,Math.max(y,z))==0)return null;
        if(y<=x && y<=z)return new Vec3(0,1,0);
        return x<=z?new Vec3(1,0,0):new Vec3(0,0,1);
    }
    @SuppressWarnings("unchecked") public static java.util.List<Collider> colliderParts(Collider collider){if(collider instanceof yesman.epicfight.api.collider.MultiCollider<?>){try{var f=yesman.epicfight.api.collider.MultiCollider.class.getDeclaredField("colliders");f.setAccessible(true);return (java.util.List<Collider>)f.get(collider);}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}return java.util.List.of(collider);}
    public static Sweep captureAt(LivingEntity attacker,Vec3 point,SeveredLimb target){var timing=timing(attacker);if(timing!=null){var normal=rootNormal(attacker,timing,target,point);if(normal!=null)return new Sweep(point,normal,.5);}return captureAt(attacker,point);}
    private static final Field BOUNDS=field("outerAABB"),CENTER=field("modelCenter");
    private static Field field(String name){try{var f=Collider.class.getDeclaredField(name);f.setAccessible(true);return f;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}
    public record Contact(Vec3 axisPoint,Vec3 bladePoint,double distance,double axisFraction){}
    public record Sweep(Vec3 point,Vec3 normal,double distance){}
    private record Blade(Vec3 base,Vec3 end,Vec3 normal){}
    private record Cached(long tick,float from,float to,Vec3 position,AttackAnimation attack,java.util.List<Blade> blades){}
    private static final java.util.Map<LivingEntity,Cached> CORPSE_SWEEPS=new java.util.WeakHashMap<>();
    /** A frozen corpse has no live target patch; sample the weapon against a point inside its retained region. */
    public static Sweep captureAt(LivingEntity attacker,Vec3 point){
        if(!Bones.nativeSkeleton(attacker))return null;var patch=Bones.patch(attacker);var player=patch.getAnimator().getPlayerFor(null);
        var timing=timing(attacker);if(timing==null)return null;var attack=timing.attack;var phase=timing.phase;
        float now=timing.to;float from=Math.max(phase.preDelay,timing.from),to=Math.min(phase.contact,now);
        from=Math.max(phase.start,Math.min(from,phase.preDelay-.14F));
        // Include wind-up before rejecting a zero-width first contact, as with Battojutsu at .75s.
        if(to-from<.001F)return null;
        var hand=phase.hand==null?net.minecraft.world.InteractionHand.MAIN_HAND:phase.hand;var joint=patch.getArmature().searchJointByName(hand==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R");if(joint==null)return null;
        double length=.9;try{var collider=patch.getColliderMatching(hand);if(collider!=null){var box=(AABB)BOUNDS.get(collider);var center=(Vec3)CENTER.get(collider);if(box!=null)length=Math.max(.35,Math.min(3,box.getZsize()+Math.abs(center.z)));}}catch(IllegalAccessException e){throw new IllegalStateException(e);}
        var cached=CORPSE_SWEEPS.get(attacker);
        if(cached==null || cached.tick!=attacker.level().getGameTime() || cached.from!=from || cached.to!=to || cached.attack!=attack || !cached.position.equals(attacker.position())){
            java.util.List<Blade> blades=new java.util.ArrayList<>();Vec3 previousBase=null,previousEnd=null;
            for(int i=0;i<=8;i++){float f=i/8F;var pose=attack.getPoseByTime(patch,from+(to-from)*f,f);var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,f),patch.getArmature().getBindedTransformFor(pose,joint),null);Vec3 base=attacker.position().add(OpenMatrix4f.transform(matrix,Vec3.ZERO)),end=attacker.position().add(OpenMatrix4f.transform(matrix,new Vec3(0,0,-length)));
                if(previousBase!=null){Vec3 normal=end.subtract(base).cross(end.subtract(previousEnd).add(base.subtract(previousBase)).scale(.5));if(normal.lengthSqr()>1E-10)blades.add(new Blade(base,end,normal.normalize()));}previousBase=base;previousEnd=end;
            }cached=new Cached(attacker.level().getGameTime(),from,to,attacker.position(),attack,blades);CORPSE_SWEEPS.put(attacker,cached);
        }
        Vec3 best=null;double distance=.75*.75;for(var blade:cached.blades){var contact=closest(point,point,blade.base,blade.end);if(contact.distance()<distance){distance=contact.distance();best=blade.normal;}}
        return best==null?null:new Sweep(point,best,distance);
    }
    public static Contact closest(Vec3 a,Vec3 b,Vec3 c,Vec3 d){
        Vec3 u=b.subtract(a),v=d.subtract(c),w=a.subtract(c);
        double aa=u.lengthSqr(),bb=u.dot(v),cc=v.lengthSqr(),dd=u.dot(w),ee=v.dot(w),den=aa*cc-bb*bb;
        double s=den>1E-10?Math.max(0,Math.min(1,(bb*ee-cc*dd)/den)):0;
        double t=cc>1E-10?Math.max(0,Math.min(1,(bb*s+ee)/cc)):0;
        s=aa>1E-10?Math.max(0,Math.min(1,(bb*t-dd)/aa)):0;
        t=cc>1E-10?Math.max(0,Math.min(1,(bb*s+ee)/cc)):0;
        Vec3 p=a.add(u.scale(s)),q=c.add(v.scale(t));return new Contact(p,q,p.distanceToSqr(q),s);
    }
    public static WeaponSlice capture(LivingEntity attacker,LivingEntity victim,Limb limb){
        if(attacker==null || !Bones.nativeSkeleton(attacker) || !Bones.nativeSkeleton(victim))return null;
        var patch=Bones.patch(attacker);var player=patch.getAnimator().getPlayerFor(null);
        var timing=timing(attacker);if(timing==null)return null;var attack=timing.attack;var phase=timing.phase;
        if(DAMAGE_ANIMATION.get()!=null){var point=Bones.limbCenter(Bones.patch(victim),limb,1);var normal=rootNormal(attacker,timing,victim,point);if(normal!=null)return at(victim,limb,point,normal,.5);}
        float now=timing.to;float from=Math.max(phase.preDelay,timing.from),to=Math.min(phase.contact,now);
        from=Math.max(phase.start,Math.min(from,phase.preDelay-.14F));
        if(to-from<.001F)return null;
        return sample(attacker,victim,limb,attack,phase,from,to,timing);
    }
    /** Read-only estimate of a future contact window; shares the actual cutting sampler. */
    public static WeaponSlice preview(LivingEntity attacker,LivingEntity victim,Limb limb,AttackAnimation attack,AttackAnimation.Phase phase){
        if(attacker==null || !Bones.nativeSkeleton(attacker) || !Bones.nativeSkeleton(victim) || attack==null || phase==null)return null;
        float from=Math.max(phase.start,phase.preDelay-.14F),to=phase.contact;
        return to-from<.001F?null:sample(attacker,victim,limb,attack,phase,from,to,null);
    }
    private static WeaponSlice sample(LivingEntity attacker,LivingEntity victim,Limb limb,AttackAnimation attack,AttackAnimation.Phase phase,float from,float to,Timing timing){
        var patch=Bones.patch(attacker);
        String tool=phase.hand==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R";
        var joint=patch.getArmature().searchJointByName(tool);if(joint==null)return null;
        double length=.9;
        try{var collider=patch.getColliderMatching(phase.hand);if(collider!=null){var box=(AABB)BOUNDS.get(collider);var center=(Vec3)CENTER.get(collider);if(box!=null)length=Math.max(.35,Math.min(3,box.getZsize()+Math.abs(center.z)));}}
        catch(IllegalAccessException ex){throw new IllegalStateException(ex);}
        Vec3 root=Bones.world(Bones.patch(victim),limb.root,1),tip;
        if(limb==Limb.HEAD)tip=root.add(0,.4*(victim.isBaby()?.5:1),0);
        else if(limb==Limb.TORSO)tip=Bones.world(Bones.patch(victim),"Chest",1).add(0,.2,0);
        else if(limb==Limb.LEFT_ARM || limb==Limb.RIGHT_ARM)tip=Bones.world(Bones.patch(victim),limb==Limb.LEFT_ARM?"Tool_L":"Tool_R",1);
        else{Vec3 knee=Bones.world(Bones.patch(victim),limb.end,1);tip=root.add(knee.subtract(root).scale(2));}
        // Intersect the finite limb axis with its retained half-spaces before sampling a repeat strike.
        Vec3 originalRoot=root,originalTip=tip;double low=0,high=1;
        for(var operation:CutHistory.get(victim)){
            var cut=operation.planes().get(limb);if(cut==null)continue;var frame=cut.worldFrame(victim,limb,1,false);
            double a=root.subtract(frame.center()).dot(frame.normal()),b=tip.subtract(frame.center()).dot(frame.normal());
            if(a>0 && b>0)return null;
            if(a*b<0){double fraction=a/(a-b);if(a>0)low=Math.max(low,fraction);else high=Math.min(high,fraction);}
        }
        if(high-low<.015)return null;root=originalRoot.lerp(originalTip,low);tip=originalRoot.lerp(originalTip,high);
        Contact best=null;Vec3 bestNormal=null,previousTip=null,previousRoot=null;
        for(int sample=0;sample<=8;sample++){
            float f=sample/8F,time=from+(to-from)*f;
            var pose=attack.getPoseByTime(patch,time,f);
            var world=OpenMatrix4f.mul(Bones.modelWorld(patch,f),patch.getArmature().getBindedTransformFor(pose,joint),null);
            Vec3 base=attacker.position().add(OpenMatrix4f.transform(world,Vec3.ZERO));
            Vec3 end=attacker.position().add(OpenMatrix4f.transform(world,new Vec3(0,0,-length)));
            if(previousTip!=null){
                var contact=closest(root,tip,base,end);
                Vec3 motion=end.subtract(previousTip).add(base.subtract(previousRoot)).scale(.5);
                Vec3 n=end.subtract(base).cross(motion);
                if(n.lengthSqr()>1E-10 && (best==null || contact.distance()<best.distance())){best=contact;bestNormal=n.normalize();}
            }
            previousTip=end;previousRoot=base;
        }
        if(best==null || best.distance()>.75*.75){if(timing!=null && DAMAGE_ANIMATION.get()!=null){var point=root.lerp(tip,.5);var normal=rootNormal(attacker,timing,victim,point);if(normal!=null)return at(victim,limb,point,normal,.5);}return null;}
        return at(victim,limb,best.axisPoint(),bestNormal,low+(high-low)*best.axisFraction());
    }
    /** Also used by deterministic geometry fixtures and explicit trajectory tests. */
    public static WeaponSlice at(LivingEntity victim,Limb limb,Vec3 point,Vec3 normal,double fraction){
        var patch=Bones.patch(victim);if(patch==null || normal.lengthSqr()<1E-10)return null;
        String driver=limb==Limb.TORSO?"Torso":limb==Limb.HEAD?"Head":fraction>.5?limb.end:limb.root;
        Vec3 distal=limb==Limb.HEAD?point.add(0,1,0):limb==Limb.LEFT_ARM || limb==Limb.RIGHT_ARM?Bones.world(patch,limb==Limb.LEFT_ARM?"Tool_L":"Tool_R",1):Bones.world(patch,limb.end,1).add(Bones.world(patch,limb.end,1).subtract(Bones.world(patch,limb.root,1)));
        Vec3 n=normal.normalize();if(limb==Limb.TORSO)distal=Bones.world(patch,"Chest",1).add(0,.3,0);if(n.dot(distal.subtract(point))<0)n=n.scale(-1);
        var world=OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,driver,1),null);
        Vec3 relative=point.subtract(victim.position().add(0,-BodySupport.drop(victim),0));
        var inverse=OpenMatrix4f.invert(world,null);if(inverse==null)return null;
        double support=(limb==Limb.LEFT_LEG || limb==Limb.RIGHT_LEG) && n.y<-.2?Math.max(0,point.y-victim.getY()):0;
        return new WeaponSlice(driver,OpenMatrix4f.transform(inverse,relative),WeaponSlice.direction(inverse,n),support);
    }
}
