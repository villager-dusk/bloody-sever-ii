package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class MultiCutGameTests {
    private static void check(GameTestHelper h,boolean value,String message){if(!value)h.fail(message);}
    private static net.minecraft.world.entity.monster.Zombie zombie(GameTestHelper h){var z=EntityType.ZOMBIE.create(h.getLevel());z.setPos(h.absoluteVec(new Vec3(3,2,3)));z.setNoAi(true);z.setSilent(true);h.getLevel().addFreshEntity(z);return z;}
    private static WeaponSlice cut(LivingEntity e,Limb l,Vec3 bind,Vec3 n){var j=Bones.patch(e).getArmature().searchJointByName(l.root);return new WeaponSlice(l.root,OpenMatrix4f.transform(j.getToOrigin(),bind),WeaponSlice.direction(j.getToOrigin(),n),0);}
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=30)
    public static void multiRegionToggleRestrictsNewCutsAndPreservesSavedHistory(GameTestHelper h){
        var single=zombie(h);var linked=zombie(h);linked.setPos(linked.position().add(3,0,0));
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get(),multi=SeverConfig.MULTI_CUTS.get();try{
            SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(false);
            check(h,SeverEvents.sever(single,Limb.LEFT_ARM,null,cut(single,Limb.LEFT_ARM,new Vec3(-.375,1.0,0),new Vec3(0,-1,0))),"Single-region cut rejected");
            var op=CutHistory.get(single).get(0);check(h,op.mask()==Limb.LEFT_ARM.bit() && op.detachedRemainders()==0,"Disabled toggle still cut other regions");
            for(var l:Limb.values())if(l!=Limb.LEFT_ARM)check(h,CutHistory.count(single,l)==0,"Unstruck region consumed a cut");
            check(h,BodySupport.drop(single)==0,"Uncut legs stopped supporting the body");
            SeverConfig.MULTI_CUTS.set(true);check(h,SeverEvents.sever(linked,Limb.LEFT_ARM,null,cut(linked,Limb.LEFT_ARM,new Vec3(-.375,1.0,0),new Vec3(0,-1,0))),"Enabled linked cut rejected");
            check(h,Integer.bitCount(CutHistory.get(linked).get(0).mask())>1,"Enabled toggle restricted cut to one region");
            var saved=Wounds.data(linked).getCompound("Slices").copy();SeverConfig.MULTI_CUTS.set(false);check(h,Wounds.data(linked).getCompound("Slices").equals(saved),"Toggle changed existing cut history");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.MULTI_CUTS.set(multi);}});
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=80)
    public static void compositeFragmentHasScaledCollisionAndLandsOnSolidFloor(GameTestHelper h){
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)h.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var source=zombie(h);SeveredLimb[] part=new SeveredLimb[1];
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);
            check(h,SeverEvents.sever(source,Limb.TORSO,null,cut(source,Limb.TORSO,new Vec3(0,1.1,0),new Vec3(0,1,0))),"Composite physics fixture failed");
            part[0]=h.getLevel().getEntitiesOfClass(SeveredLimb.class,source.getBoundingBox().inflate(4),d->source.getUUID().equals(d.sourceUuid) && d.fragmentPositive).get(0);
            check(h,part[0].fragmentSize>.6 && Math.abs(part[0].getBbWidth()-part[0].fragmentSize)<1E-5,"Composite retained the old 0.3-block collision box");
            check(h,part[0].bodyPoints.size()>8 && part[0].pivotHeight==0,"Composite did not acquire centered surface contacts");
            part[0].setPos(h.absoluteVec(new Vec3(3.5,4,3.5)));part[0].setDeltaMovement(Vec3.ZERO);
        }finally{SeverConfig.WEAPON_CUTS.set(mode);}});
        h.runAtTickTime(65,()->{check(h,part[0]!=null && part[0].onGround(),"Composite did not land on floor");check(h,Math.abs(part[0].getBoundingBox().minY-h.absoluteVec(new Vec3(3.5,2,3.5)).y)<.08,"Composite sank through floor or hovered");h.succeed();});
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=30)
    public static void torsoCanBeSlicedRepeatedlyWithoutRegeneratingUpperBody(GameTestHelper h){
        var z=zombie(h);h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get();int limit=SeverConfig.MAX_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MAX_CUTS.set(3);
            double headVolume=CutBalance.volume(CutVolumes.remaining(z).stream().filter(f->f.region()==Limb.HEAD).toList());
            for(double y:new double[]{1.45,1.3,1.1})check(h,SeverEvents.sever(z,Limb.TORSO,null,cut(z,Limb.TORSO,new Vec3(0,y,0),new Vec3(0,1,0))),"Torso repeat rejected at "+y);
            check(h,CutHistory.count(z,Limb.TORSO)==3 && !CutHistory.available(z,Limb.TORSO),"Torso limit ignored");
            var data=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{var state=new Network.State(z.getId(),z.getUUID(),Wounds.mask(z),Wounds.data(z).getCompound("Slices"));Network.State.encode(state,data);var decoded=Network.State.decode(data);check(h,decoded.mask()==state.mask() && decoded.slices().equals(state.slices()),"Torso or history lost in body synchronization");}finally{data.release();}
            check(h,CutBalance.volume(CutVolumes.remaining(z).stream().filter(f->f.region()==Limb.HEAD).toList())<=headVolume+1E-5,"Repeated waist cuts regenerated head material");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.MAX_CUTS.set(limit);}});
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=30)
    public static void oneStrikeKeepsLargerConnectedSideAndDetachesAllOrphans(GameTestHelper h){
        var z=zombie(h);h.runAtTickTime(5,()->{
            boolean mode=SeverConfig.WEAPON_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);
                double original=CutBalance.volume(CutVolumes.remaining(z));
                check(h,SeverEvents.sever(z,Limb.TORSO,null,cut(z,Limb.TORSO,new Vec3(0,1.1,0),new Vec3(0,1,0))),"Torso slice rejected");
                var op=CutHistory.get(z).get(0);check(h,op.planes().containsKey(Limb.TORSO) && op.planes().containsKey(Limb.LEFT_ARM) && op.planes().containsKey(Limb.RIGHT_ARM) && op.planes().size()>3,"Strike detached only one region: "+op.planes().keySet());
                var drops=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(4),d->z.getUUID().equals(d.sourceUuid));
                check(h,drops.stream().filter(d->d.fragmentPositive).allMatch(d->MaterialConnections.segmentGroups(CorpseCuts.faces(d,CorpseCuts.armature(d))).size()==1),"A positive fragment still combines disconnected segments");
                double emitted=drops.stream().mapToDouble(d->CutBalance.volume(CorpseCuts.faces(d,CorpseCuts.armature(d)))).sum();
                check(h,Math.abs(CutBalance.volume(CutVolumes.remaining(z))+emitted-original)<1E-5,"Connected-component splitting duplicated or lost material");
                check(h,drops.stream().allMatch(d->MaterialConnections.segmentGroups(CorpseCuts.faces(d,CorpseCuts.armature(d))).size()==1),"A physical body still glues disconnected segments together");
                check(h,CutVolumes.remaining(z).stream().noneMatch(f->(f.region().bit()&op.detachedRemainders())!=0),"Unattached surfaces retained on body");
                for(var l:op.planes().keySet())check(h,CutHistory.count(z,l)==1,"Linked strike counted a region more than once");
                check(h,CutVolumes.remaining(z).stream().anyMatch(f->f.segment()==BodySegments.bit(Limb.TORSO,0)),"Living pelvis was detached instead of the struck upper body");h.succeed();
            }finally{SeverConfig.WEAPON_CUTS.set(mode);}
        });
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=30)
    public static void repeatedArmCutsObeyLimitAndPreservePreviousPieces(GameTestHelper h){
        var z=zombie(h);h.runAtTickTime(5,()->{
            boolean mode=SeverConfig.WEAPON_CUTS.get(),multi=SeverConfig.MULTI_CUTS.get();int limit=SeverConfig.MAX_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(false);SeverConfig.MAX_CUTS.set(3);
                for(double y:new double[]{1.0,1.18,1.34})check(h,SeverEvents.sever(z,Limb.LEFT_ARM,null,cut(z,Limb.LEFT_ARM,new Vec3(-.375,y,0),new Vec3(0,-1,0))),"Remaining arm rejected at "+y);
                check(h,CutHistory.count(z,Limb.LEFT_ARM)==3,"Wrong per-region count");
                check(h,!SeverEvents.sever(z,Limb.LEFT_ARM,null,cut(z,Limb.LEFT_ARM,new Vec3(-.375,1.43,0),new Vec3(0,-1,0))),"Exceeded configured maximum");
                var drops=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(5),d->z.getUUID().equals(d.sourceUuid));check(h,!drops.isEmpty(),"Cutting produced no physical pieces");
                check(h,drops.stream().filter(d->d.fragmentPositive).mapToInt(d->CutHistory.read(d.priorSlices).size()).distinct().sorted().boxed().toList().equals(List.of(0,1,2)),"Fragments lost the earlier clipping history");
                for(var d:drops){var tag=new CompoundTag();d.saveWithoutId(tag);var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(tag);check(h,restored.fragment.save().equals(d.fragment.save()) && restored.priorSlices.equals(d.priorSlices),"Composite fragment changed after save/load");}
                Wounds.clear(z);check(h,CutHistory.get(z).isEmpty() && CutHistory.count(z,Limb.LEFT_ARM)==0,"Heal retained cut counts");h.succeed();
            }finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.MAX_CUTS.set(limit);SeverConfig.MULTI_CUTS.set(multi);}
        });
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=30)
    public static void recuttingEmptySpaceDoesNotConsumeLimitOrSpawnMaterial(GameTestHelper h){
        var z=zombie(h);h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);
            var plane=cut(z,Limb.LEFT_ARM,new Vec3(-.375,1.0,0),new Vec3(0,-1,0));check(h,SeverEvents.sever(z,Limb.LEFT_ARM,null,plane),"First cut rejected");
            check(h,!SeverEvents.sever(z,Limb.LEFT_ARM,null,plane),"Empty half-space regenerated old material");check(h,CutHistory.count(z,Limb.LEFT_ARM)==1,"Miss consumed cut count");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(mode);}});
    }
    @GameTest(template="empty",batch="multi_cut",timeoutTicks=20)
    public static void repeatedPlanesClipOldCapsAsWellAsSkin(GameTestHelper h){
        var a=new PlanarCut.Vertex(new Vec3(-1,-1,0),new Vec3(0,0,1),0,0);var b=new PlanarCut.Vertex(new Vec3(1,-1,0),new Vec3(0,0,1),1,0);var c=new PlanarCut.Vertex(new Vec3(0,1,0),new Vec3(0,0,1),.5,1);
        var faces=List.of(new CutMesh.Face(new PlanarCut.Triangle(a,b,c),Limb.LEFT_ARM,true));
        var first=new PlanarCut.Plane(Vec3.ZERO,new Vec3(1,0,0));var second=new PlanarCut.Plane(new Vec3(0,-.25,0),new Vec3(0,1,0));
        var kept=CutMesh.clip(CutMesh.clip(faces,Map.of(Limb.LEFT_ARM,first),false,true),Map.of(Limb.LEFT_ARM,second),false,true);
        check(h,!kept.isEmpty(),"Repeat clipping erased retained material");for(var f:kept)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c()))check(h,first.distance(v.point())<.002 && second.distance(v.point())<.002,"Earlier cap protrudes through later cut");h.succeed();
    }
}

