package dev.bloodysever;

import net.minecraft.nbt.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** A cutting plane in the struck joint's local coordinates. Positive side falls off. */
public record WeaponSlice(String driver,Vec3 point,Vec3 normal,double supportDrop) {
    public static WeaponSlice get(LivingEntity entity,Limb limb){return read(Wounds.data(entity).getCompound("Slices").getCompound(limb.name()));}
    public static void put(LivingEntity entity,Limb limb,WeaponSlice cut){
        var data=Wounds.data(entity);var slices=data.getCompound("Slices");slices.put(limb.name(),cut.save());data.put("Slices",slices);
    }
    public CompoundTag save(){
        var tag=new CompoundTag();tag.putString("Joint",driver);write(tag,"P",point);write(tag,"N",normal);tag.putDouble("SupportDrop",supportDrop);return tag;
    }
    public static WeaponSlice read(CompoundTag tag){
        if(!tag.contains("Joint",Tag.TAG_STRING))return null;
        Vec3 p=readVector(tag,"P"),n=readVector(tag,"N");
        if(!finite(p) || !finite(n) || n.lengthSqr()<1E-10 || p.lengthSqr()>10000)return null;
        double drop=tag.getDouble("SupportDrop");
        return new WeaponSlice(tag.getString("Joint"),p,Math.abs(n.lengthSqr()-1)<1E-12?n:n.normalize(),Double.isFinite(drop)?Math.max(0,Math.min(4,drop)):0);
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x)&&Double.isFinite(v.y)&&Double.isFinite(v.z);}
    private static void write(CompoundTag t,String key,Vec3 v){t.putDouble(key+"X",v.x);t.putDouble(key+"Y",v.y);t.putDouble(key+"Z",v.z);}
    private static Vec3 readVector(CompoundTag t,String key){return new Vec3(t.getDouble(key+"X"),t.getDouble(key+"Y"),t.getDouble(key+"Z"));}
    public static Vec3 direction(OpenMatrix4f matrix,Vec3 direction){return OpenMatrix4f.transform(matrix,direction).subtract(OpenMatrix4f.transform(matrix,Vec3.ZERO)).normalize();}
    public CutGeometry.Frame modelFrame(OpenMatrix4f driverPose,Limb limb,boolean detached){
        Vec3 center=OpenMatrix4f.transform(driverPose,point),n=direction(driverPose,normal);
        Vec3 u=n.cross(Math.abs(n.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize().scale(limb==Limb.HEAD?.245:.123);
        Vec3 v=n.cross(u).normalize().scale(limb==Limb.HEAD?.245:.123);
        return new CutGeometry.Frame(center,u,v,detached?n.scale(-1):n);
    }
    public CutGeometry.Frame worldFrame(LivingEntity entity,Limb limb,float partial,boolean detached){
        var patch=Bones.patch(entity);var joint=Bones.joint(patch,driver,partial);
        return modelFrame(joint,limb,detached).transform(Bones.modelWorld(patch,partial)).translated(entity.position().add(0,-BodySupport.drop(entity),0));
    }
}
