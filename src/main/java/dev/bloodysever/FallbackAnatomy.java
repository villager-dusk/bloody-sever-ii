package dev.bloodysever;

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Server-side body plan for ordinary vanilla-style models without an EF patch. */
public final class FallbackAnatomy {
    public static boolean supports(LivingEntity e){
        if(Bones.patch(e)!=null)return false;
        if(e instanceof net.minecraft.world.entity.decoration.ArmorStand)return true;
        return e instanceof Animal || e instanceof Mob && e.getType().getDimensions().height>e.getType().getDimensions().width*1.4;
    }
    public static boolean quadruped(LivingEntity e){return e instanceof Animal && !(e instanceof Chicken) && !(e instanceof Parrot);}
    public static double scale(LivingEntity e){return e.isBaby()?.5:1;}
    public static double height(LivingEntity e){return e.getType().getDimensions().height*scale(e);}
    public static double width(LivingEntity e){return e.getType().getDimensions().width*scale(e);}
    public static double supportHeight(LivingEntity e){return height(e)*(quadruped(e)?.45:.4);}
    public static int supportMask(LivingEntity e){return Limb.LEFT_LEG.bit()|Limb.RIGHT_LEG.bit()|(quadruped(e)?Limb.LEFT_ARM.bit()|Limb.RIGHT_ARM.bit():0);}
    private static Vec3 rotate(LivingEntity e,Vec3 v){return v.yRot((float)-Math.toRadians(e.yBodyRot));}
    public static Vec3 localCenter(LivingEntity e,Limb l){
        double w=width(e),h=height(e),side=l==Limb.LEFT_ARM || l==Limb.LEFT_LEG?1:-1;
        if(quadruped(e))return switch(l){
            case HEAD -> new Vec3(0,h*.8,-w*.6);
            case LEFT_ARM,RIGHT_ARM -> new Vec3(side*w*.3,h*.23,-w*.35);
            default -> new Vec3(side*w*.3,h*.23,w*.35);
        };
        return switch(l){
            case HEAD -> new Vec3(0,h*.88,0);
            case LEFT_ARM,RIGHT_ARM -> new Vec3(side*w*.6,h*.6,0);
            default -> new Vec3(side*w*.22,h*.2,0);
        };
    }
    public static Vec3 center(LivingEntity e,Limb l){return e.position().add(0,-BodySupport.drop(e),0).add(rotate(e,localCenter(e,l)));}
    public static CutGeometry.Frame frame(LivingEntity e,Limb l,boolean detached){
        double w=width(e),h=height(e),side=l==Limb.LEFT_ARM || l==Limb.LEFT_LEG?1:-1;
        Vec3 c,n,u,v;
        if(l==Limb.HEAD){
            c=quadruped(e)?new Vec3(0,h*.78,-w*.35):new Vec3(0,h*.75,0);
            n=quadruped(e)?new Vec3(0,0,-1):new Vec3(0,1,0);
            u=new Vec3(w*.25,0,0);v=quadruped(e)?new Vec3(0,h*.13,0):new Vec3(0,0,w*.2);
        }else if(quadruped(e)){
            c=new Vec3(side*w*.3,supportHeight(e),(l==Limb.LEFT_ARM || l==Limb.RIGHT_ARM?-.35:.35)*w);
            n=new Vec3(0,-1,0);u=new Vec3(w*.13,0,0);v=new Vec3(0,0,w*.13);
        }else if(l==Limb.LEFT_ARM || l==Limb.RIGHT_ARM){
            c=new Vec3(side*w*.5,h*.69,0);n=new Vec3(side,0,0);u=new Vec3(0,0,w*.2);v=new Vec3(0,h*.06,0);
        }else{
            c=new Vec3(side*w*.22,supportHeight(e),0);n=new Vec3(0,-1,0);u=new Vec3(w*.2,0,0);v=new Vec3(0,0,w*.2);
        }
        if(detached)n=n.scale(-1);
        return new CutGeometry.Frame(e.position().add(0,-BodySupport.drop(e),0).add(rotate(e,c)),rotate(e,u),rotate(e,v),rotate(e,n));
    }
    public static Bones.Hit select(LivingEntity attacker,LivingEntity target,int missing){
        if(!supports(target))return null;
        Vec3 eye=attacker.getEyePosition(),look=Vec3.directionFromRotation(attacker.getXRot(),attacker.getYRot());
        if(target.getBoundingBox().getCenter().subtract(eye).dot(look)<=0 && SeverConfig.AIM_ASSIST.get())return null;
        var patch=Bones.patch(attacker);
        Vec3 weapon=patch!=null && Bones.nativeSkeleton(attacker)?Bones.world(patch,Bones.attackingHand(attacker)==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R",1):eye.add(look.scale(.6));
        Bones.Hit closest=null,aimed=null;double bestRay=Double.MAX_VALUE;
        for(Limb l:Limb.values()){
            if(l==Limb.TORSO)continue;
            if((missing&l.bit())!=0)continue;
            Vec3 point=center(target,l);double distance=point.distanceToSqr(weapon);
            var candidate=new Bones.Hit(l,"vanilla:"+l.name(),point,distance);
            if(closest==null || distance<closest.distanceSquared())closest=candidate;
            var ray=Bones.raySegment(eye,look,frame(target,l,false).center(),point);
            double radius=width(target)*(l==Limb.HEAD?.3:.2)+SeverConfig.AIM_TOLERANCE.get();
            if(ray.depth()>0 && ray.distanceSquared()<radius*radius && ray.distanceSquared()<bestRay){bestRay=ray.distanceSquared();aimed=candidate;}
        }
        return SeverConfig.AIM_ASSIST.get() && aimed!=null?aimed:closest;
    }
}
