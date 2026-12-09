package dev.bloodysever;

import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** A cross section attached to the surviving skin, not to the missing bone. */
public final class CutGeometry {
    public record Frame(Vec3 center,Vec3 u,Vec3 v,Vec3 normal) {
        public Frame transform(OpenMatrix4f m) {
            Vec3 zero=OpenMatrix4f.transform(m,Vec3.ZERO);
            return new Frame(OpenMatrix4f.transform(m,center),
                OpenMatrix4f.transform(m,u).subtract(zero),
                OpenMatrix4f.transform(m,v).subtract(zero),
                OpenMatrix4f.transform(m,normal).subtract(zero).normalize());
        }
        public Frame translated(Vec3 d){return new Frame(center.add(d),u,v,normal);}
    }
    public static Frame frame(LivingEntityPatch<?> p,Limb limb,float partial,boolean detached) {
        return frame(p.getArmature(),p.getAnimator().getPose(partial),limb,detached);
    }
    public static Frame frame(yesman.epicfight.api.model.Armature arm,yesman.epicfight.api.animation.Pose pose,Limb limb,boolean detached) {
        Vec3 center,u,v,n;
        String driver;
        switch(limb) {
            case TORSO -> {
                center=new Vec3(0,1.125,0);u=new Vec3(.245,0,0);v=new Vec3(0,0,.123);n=new Vec3(0,1,0);driver="Torso";
            }
            case LEFT_ARM,RIGHT_ARM -> {
                double side=limb==Limb.RIGHT_ARM?1:-1;
                // Measured from Epic Fight's biped mesh, not its approximate
                // skeleton pivots: torso sides x=+/-.25, shoulder y=1.375.
                center=new Vec3(side*.25,1.375,0);
                u=new Vec3(0,0,.123);v=new Vec3(0,.123,0);n=new Vec3(side,0,0);
                driver=detached?limb.root:"Chest";
            }
            case HEAD -> {
                center=new Vec3(0,1.5,0);u=new Vec3(.245,0,0);v=new Vec3(0,0,detached?.245:.123);n=new Vec3(0,1,0);
                driver=detached?"Head":"Chest";
            }
            default -> {
                center=new Vec3(limb==Limb.RIGHT_LEG?.125:-.125,.75,0);u=new Vec3(.123,0,0);v=new Vec3(0,0,.123);n=new Vec3(0,-1,0);
                driver=detached?limb.root:"Torso";
            }
        }
        if(detached)n=n.scale(-1);
        var joint=arm.searchJointByName(driver);
        var posed=arm.getBindedTransformFor(pose,joint);
        var skin=OpenMatrix4f.mul(posed,joint.getToOrigin(),null);
        return new Frame(center,u,v,n).transform(skin);
    }
}
