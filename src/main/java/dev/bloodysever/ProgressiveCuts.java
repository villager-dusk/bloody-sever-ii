package dev.bloodysever;

import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Server-only accumulated cutting work, stored in pose-independent anatomical coordinates. */
public final class ProgressiveCuts {
    private ProgressiveCuts() {}
    public static final String KEY="ProgressiveCuts";
    public static final double POSITION_TOLERANCE=.16;
    private static final int MAX_SITES=24;
    private static final ThreadLocal<Hit> CURRENT=new ThreadLocal<>();
    private static final Scope NOOP=()->{};
    private static final class Hit {
        final Player attacker;final double damage;final boolean epic;
        boolean pending;
        Vec3 woundPoint,cutNormal=new Vec3(0,1,0);
        Hit(Player attacker,double damage,boolean epic){this.attacker=attacker;this.damage=damage;this.epic=epic;}
    }
    public interface Scope extends AutoCloseable { @Override void close(); }
    public static Scope hit(Player attacker,double damage,boolean epic){
        if(!SeverConfig.PROGRESSIVE_CUTS.get())return NOOP;
        Hit previous=CURRENT.get();CURRENT.set(new Hit(attacker,damage,epic));
        return ()->{if(previous==null)CURRENT.remove();else CURRENT.set(previous);};
    }
    public static boolean pending(){return CURRENT.get()!=null && CURRENT.get().pending;}
    public static int hitsRequired(double damage){
        if(!Double.isFinite(damage) || damage<=0)return 4;
        return Math.max(2,Math.min(4,(int)Math.ceil(16.0/damage)));
    }
    private static CompoundTag root(Entity entity){
        var data=entity.getPersistentData();if(!data.contains(Wounds.KEY,Tag.TAG_COMPOUND))data.put(Wounds.KEY,new CompoundTag());
        return data.getCompound(Wounds.KEY);
    }
    public static void copy(Entity source,Entity destination){
        var data=source.getPersistentData().getCompound(Wounds.KEY);
        if(data.contains(KEY,Tag.TAG_COMPOUND))root(destination).put(KEY,data.getCompound(KEY).copy());
    }
    /** Bind-model coordinates are stable across joint drivers, animation, turning and corpse pivot changes. */
    public static Vec3 canonical(Armature arm,String driver,Vec3 jointPoint){
        var joint=arm.searchJointByName(driver);if(joint==null)return null;
        var bind=OpenMatrix4f.invert(joint.getToOrigin(),null);
        return bind==null?null:OpenMatrix4f.transform(bind,jointPoint);
    }
    public static Vec3 canonical(LivingEntity victim,Limb limb,WeaponSlice slice,LivingEntity attacker){
        var patch=Bones.patch(victim);
        if(Bones.nativeSkeleton(victim) || ModelAnatomy.supports(victim)){
            if(slice!=null)return canonical(patch.getArmature(),slice.driver(),slice.point());
            Vec3 point;
            var surface=attacker==null?null:BloodStains.surface(victim,attacker.getEyePosition(),attacker.getEyePosition().add(attacker.getLookAngle().scale(8)));
            if(surface!=null)point=surface.point();else point=BodySupport.cut(victim,limb,1,false).center();
            String root=ModelAnatomy.supports(patch.getArmature())?ModelAnatomy.root(patch.getArmature(),limb):limb.root;
            var world=OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,root,1),null);
            var inverse=OpenMatrix4f.invert(world,null);if(inverse==null)return null;
            return canonical(patch.getArmature(),root,OpenMatrix4f.transform(inverse,point.subtract(victim.position().add(0,-BodySupport.drop(victim),0))));
        }
        Vec3 point=FallbackAnatomy.center(victim,limb);
        if(attacker!=null){var contact=victim.getBoundingBox().clip(attacker.getEyePosition(),attacker.getEyePosition().add(attacker.getLookAngle().scale(8)));if(contact.isPresent())point=contact.get();}
        point=point.subtract(victim.position().add(0,-BodySupport.drop(victim),0));
        return point.yRot((float)Math.toRadians(victim.yBodyRot));
    }
    public static boolean allow(LivingEntity victim,Limb limb,WeaponSlice slice,LivingEntity attacker){
        var hit=CURRENT.get();if(!SeverConfig.PROGRESSIVE_CUTS.get() || hit==null)return true;
        var point=canonical(victim,limb,slice,attacker);
        if(slice!=null){var frame=slice.worldFrame(victim,limb,1,false);hit.woundPoint=frame.center();hit.cutNormal=frame.normal();}
        return allow(victim,limb,point,true);
    }
    public static boolean allowCorpse(SeveredLimb body,Limb limb,WeaponSlice slice,Armature arm){
        if(!SeverConfig.PROGRESSIVE_CUTS.get() || CURRENT.get()==null)return true;
        var hit=CURRENT.get();var joint=arm.searchJointByName(slice.driver());if(joint!=null){
            hit.woundPoint=CorpseCuts.world(body,OpenMatrix4f.transform(body.frozen[joint.getId()],slice.point()));
            hit.cutNormal=RigidBody.rotate(WeaponSlice.direction(body.frozen[joint.getId()],slice.normal()),body.getYRot(),body.getXRot(),body.roll());
        }
        return allow(body,limb,canonical(arm,slice.driver(),slice.point()),false);
    }
    static boolean allow(Entity victim,Limb limb,Vec3 point,boolean living){
        var hit=CURRENT.get();if(hit==null || !SeverConfig.PROGRESSIVE_CUTS.get())return true;
        if(!Double.isFinite(hit.damage) || hit.damage<=0){hit.pending=true;return false;}
        if(!(victim.level() instanceof ServerLevel level) || point==null || !Double.isFinite(point.lengthSqr()) || point.lengthSqr()>10000){hit.pending=true;return false;}
        if(living && hit.epic && CorpseCuts.cutInCurrentSwing(hit.attacker,victim.getUUID())){hit.pending=true;return false;}
        var data=root(victim).getCompound(KEY);long now=level.getGameTime();
        if(data.hasUUID("LastAttacker") && data.getUUID("LastAttacker").equals(hit.attacker.getUUID()) && data.getLong("LastTick")==now){hit.pending=true;return false;}
        var sites=data.getList("Sites",Tag.TAG_COMPOUND);while(sites.size()>MAX_SITES)sites.remove(0);
        CompoundTag site=null;double closest=POSITION_TOLERANCE*POSITION_TOLERANCE;
        for(int i=0;i<sites.size();i++){
            var entry=sites.getCompound(i);if(entry.getInt("Region")!=limb.ordinal())continue;
            double distance=new Vec3(entry.getDouble("X"),entry.getDouble("Y"),entry.getDouble("Z")).distanceToSqr(point);
            if(distance<=closest){closest=distance;site=entry;}
        }
        if(site==null){
            if(sites.size()>=MAX_SITES)sites.remove(0);site=new CompoundTag();site.putInt("Region",limb.ordinal());
            site.putDouble("X",point.x);site.putDouble("Y",point.y);site.putDouble("Z",point.z);sites.add(site);
        }
        double work=site.getDouble("Work");if(!Double.isFinite(work))work=0;
        work=Math.min(1,Math.max(0,work)+1.0/hitsRequired(hit.damage));
        int count=Math.min(4,Math.max(0,site.getInt("Hits"))+1);site.putDouble("Work",work);site.putInt("Hits",count);
        data.put("Sites",sites);data.putUUID("LastAttacker",hit.attacker.getUUID());data.putLong("LastTick",now);root(victim).put(KEY,data);
        if(living && hit.epic)CorpseCuts.livingCut(hit.attacker,(LivingEntity)victim);
        if(count>=2 && work>=1-1E-8 && level.random.nextDouble()<SeverConfig.CHANCE.get()){
            sites.remove(site);return true;
        }
        hit.pending=true;
        Vec3 woundAt=hit.woundPoint!=null?hit.woundPoint:victim instanceof LivingEntity owner?sliceWorld(owner,limb,point):victim.position();
        BloodStains.wound(victim,hit.attacker,limb,woundAt,hit.cutNormal);
        if(victim instanceof LivingEntity owner){
            Blood.spray(level,owner,woundAt,hit.attacker.getEyePosition().subtract(woundAt).normalize(),2,.14);
        }
        return false;
    }
    private static Vec3 sliceWorld(LivingEntity victim,Limb limb,Vec3 canonical){
        if(!Bones.nativeSkeleton(victim) && !ModelAnatomy.supports(victim))return FallbackAnatomy.center(victim,limb);
        var patch=Bones.patch(victim);String root=ModelAnatomy.supports(patch.getArmature())?ModelAnatomy.root(patch.getArmature(),limb):limb.root;var joint=patch.getArmature().searchJointByName(root);
        var posed=OpenMatrix4f.mul(Bones.joint(patch,root,1),joint.getToOrigin(),null);
        return victim.position().add(0,-BodySupport.drop(victim),0).add(OpenMatrix4f.transform(Bones.modelWorld(patch,1),OpenMatrix4f.transform(posed,canonical)));
    }
}
