package dev.bloodysever;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.LivingEntity;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Each strike is one composite fragment, with a joint-local plane for every affected region. */
public final class CutHistory {
    public record Operation(Map<Limb,WeaponSlice> planes,int detachedRemainders,int detachedSegments) {
        public Operation(Map<Limb,WeaponSlice> planes){this(planes,0,0);}
        public Operation(Map<Limb,WeaponSlice> planes,int detachedRemainders){this(planes,detachedRemainders,0);}
        public Operation {planes=Collections.unmodifiableMap(new EnumMap<>(planes));}
        public int mask(){int mask=0;for(var l:planes.keySet())mask|=l.bit();return mask;}
        public CompoundTag save(){var tag=new CompoundTag();planes.forEach((l,p)->tag.put(l.name(),p.save()));if(detachedRemainders!=0)tag.putInt("DetachedRemainders",detachedRemainders);if(detachedSegments!=0)tag.putInt("DetachedSegments",detachedSegments);return tag;}
    }
    public static List<Operation> read(CompoundTag slices){
        List<Operation> result=new ArrayList<>();
        if(slices.contains("Operations",Tag.TAG_LIST)){
            var list=slices.getList("Operations",Tag.TAG_COMPOUND);
            for(int i=0;i<Math.min(160,list.size());i++){Map<Limb,WeaponSlice> planes=new EnumMap<>(Limb.class);var tag=list.getCompound(i);for(var l:Limb.values()){var p=WeaponSlice.read(tag.getCompound(l.name()));if(p!=null)planes.put(l,p);}if(!planes.isEmpty())result.add(new Operation(planes,tag.getInt("DetachedRemainders")&63,tag.getInt("DetachedSegments")&BodySegments.ALL));}
        }else for(var l:Limb.values()){var p=WeaponSlice.read(slices.getCompound(l.name()));if(p!=null)result.add(new Operation(Map.of(l,p)));}
        return result;
    }
    public static List<Operation> get(LivingEntity e){return read(Wounds.data(e).getCompound("Slices"));}
    public static int count(LivingEntity e,Limb limb){return (int)get(e).stream().filter(op->op.planes.containsKey(limb)).count();}
    public static int partialMask(LivingEntity e){int mask=0;for(var op:get(e))mask|=op.mask();return mask;}
    public static int selectionMask(LivingEntity e){return Wounds.mask(e)&~(SeverConfig.WEAPON_CUTS.get()?partialMask(e):0);}
    public static boolean available(LivingEntity e,Limb l){
        if(l==Limb.TORSO && (!SeverConfig.WEAPON_CUTS.get() || !Bones.nativeSkeleton(e)))return false;
        if((Wounds.mask(e)&l.bit())==0)return true;
        if(!SeverConfig.WEAPON_CUTS.get())return false;int count=count(e,l);return count>0 && count<SeverConfig.MAX_CUTS.get();
    }
    public static void append(LivingEntity e,Operation operation){
        var data=Wounds.data(e);data.put("Slices",appended(data.getCompound("Slices"),operation));
    }
    public static CompoundTag appended(CompoundTag old,Operation operation){var slices=old.copy();var list=new ListTag();read(old).forEach(op->list.add(op.save()));list.add(operation.save());slices.put("Operations",list);operation.planes.forEach((l,p)->slices.put(l.name(),p.save()));return slices;}
    public static PlanarCut.Plane plane(WeaponSlice cut,Armature arm,OpenMatrix4f[] poses){
        var joint=arm.searchJointByName(cut.driver());if(joint==null || joint.getId()>=poses.length)return null;
        var pose=poses[joint.getId()];return new PlanarCut.Plane(OpenMatrix4f.transform(pose,cut.point()),WeaponSlice.direction(pose,cut.normal()));
    }
}

