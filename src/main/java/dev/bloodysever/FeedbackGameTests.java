package dev.bloodysever;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class FeedbackGameTests {
    @GameTest(template="empty",batch="feedback",timeoutTicks=30)
    public static void playerBloodAnchorsToSkinAndRejectsEmptyCollisionBoxCorners(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();p.setPos(h.absoluteVec(new Vec3(3,2,3)));h.runAtTickTime(5,()->{
            var start=p.position().add(0,1.1,1);var end=p.position().add(0,1.1,-1);var hit=BloodStains.surface(p,start,end);h.assertTrue(hit!=null,"Player skin was not hit");
            var box=p.getBoundingBox().inflate(.03).clip(start,end).orElseThrow();h.assertTrue(box.distanceTo(hit.point())>.18,"Fixture did not reproduce the player box/skin gap");
            var patch=Bones.patch(p);var local=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(yesman.epicfight.api.utils.math.OpenMatrix4f.invert(Bones.modelWorld(patch,1),null),hit.point().subtract(p.position()));h.assertTrue(Math.abs(Math.abs(local.z)-.125)<1E-5,"Blood anchor remained outside torso surface");
            h.assertTrue(BloodStains.surface(p,p.position().add(.29,1.7,1),p.position().add(.29,1.7,-1))==null,"Empty corner of player box counted as skin");h.succeed();
        });
    }
    @GameTest(template="empty",batch="feedback",timeoutTicks=30)
    public static void slantedCutsConserveMaterialAndRetainPelvisConnection(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,3);z.setNoAi(true);h.runAtTickTime(5,()->{boolean precise=SeverConfig.WEAPON_CUTS.get(),multi=SeverConfig.MULTI_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(true);
            var patch=Bones.patch(z);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);var input=CutVolumes.remaining(z);double original=CutBalance.volume(input);h.assertTrue(original>.2,"Invalid test model volume");
            var random=new Random(3115);int count=0;for(int i=0;i<32;i++){Vec3 n=new Vec3(random.nextDouble()*2-1,random.nextDouble()*2-1,random.nextDouble()*2-1).normalize();Vec3 point=z.position().add(0,.85+random.nextDouble()*.5,0);var slice=WeaponTrajectory.at(z,Limb.TORSO,point,n,.5);var result=CutVolumes.prepare(z,Limb.TORSO,slice);if(result==null)continue;var planes=CutMesh.planes(result.operation(),arm,poses);var kept=CutMesh.clip(input,planes,false,true);var removed=CutMesh.clip(input,planes,true,true);double a=CutBalance.volume(kept),b=CutBalance.volume(removed);h.assertTrue(Math.abs(a+b-original)<1E-5,"Cut duplicated or lost material: "+a+" + "+b+" != "+original);h.assertTrue(CutMesh.retain(input,result.operation(),arm,poses,true).stream().anyMatch(f->f.segment()==BodySegments.bit(Limb.TORSO,0)),"Living pelvis was detached");count++;}h.assertTrue(count>=16,"Too few real intersections: "+count);h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(precise);SeverConfig.MULTI_CUTS.set(multi);}});
    }
    @GameTest(template="empty",batch="feedback",timeoutTicks=30)
    public static void independentBloodDropletStainsEntityAndWaterWashesIt(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,3);z.setNoAi(true);z.setNoGravity(true);h.runAtTickTime(5,()->{boolean old=SeverConfig.ENTITY_BLOOD.get();try{SeverConfig.ENTITY_BLOOD.set(true);
            for(int phase=0;phase<4;phase++){z.getPersistentData().remove(BloodStains.KEY);var blood=new dev.bloodysever.BloodDrop(dev.bloodysever.BloodySever.DROP.get(),h.getLevel());blood.setPos(z.getX(),z.getY()+1,z.getZ()-1);blood.setDeltaMovement(0,0,.4);blood.tickCount=Math.floorMod(phase-blood.getId(),4);BloodStains.droplet(blood);h.assertTrue(BloodStains.read(BloodStains.data(z)).isEmpty(),"Blood stained before reaching target");blood.setPos(z.getX(),z.getY()+1,z.getZ()-.2);BloodStains.droplet(blood);h.assertTrue(!BloodStains.read(BloodStains.data(z)).isEmpty(),"Contact sample was skipped at phase "+phase);}
            h.assertTrue(!BloodStains.read(BloodStains.data(z)).isEmpty(),"Independent blood droplet did not stain target surface");var saved=new net.minecraft.nbt.CompoundTag();z.saveWithoutId(saved);var clone=EntityType.ZOMBIE.create(h.getLevel());clone.load(saved);h.assertTrue(BloodStains.read(BloodStains.data(clone)).size()==1,"Stain was lost in entity persistence");
            clone.getPersistentData().getCompound(BloodStains.KEY).getList("Spots",10).getCompound(0).putLong("Born",h.getLevel().getGameTime()-1201);BloodStains.tick(clone);h.assertTrue(BloodStains.data(clone).isEmpty(),"Expired stain retained");h.getLevel().setBlockAndUpdate(z.blockPosition(),net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
        }finally{SeverConfig.ENTITY_BLOOD.set(old);}});h.runAtTickTime(10,()->{BloodStains.tick(z);h.assertTrue(BloodStains.data(z).isEmpty(),"Water did not wash blood stain");h.succeed();});
    }
    @GameTest(template="empty",batch="feedback",timeoutTicks=30)
    public static void hitStopExpiresByWorldTicksAndDoesNotLeakToAnotherAttack(GameTestHelper h){var player=h.makeMockSurvivalPlayer();h.runAtTickTime(5,()->{var patch=Bones.patch(player);var animation=yesman.epicfight.gameasset.Animations.BATTOJUTSU;patch.getAnimator().getPlayerFor(null).setPlayAnimation(animation);patch.getAnimator().getPlayerFor(null).setElapsedTime(.2F);HitStop.apply(player,2);patch.getAnimator().getPlayerFor(null).tick(patch);h.assertTrue(patch.getAnimator().getPlayerFor(null).getElapsedTime()==.2F,"Constant speed animation ignored hit stop");for(int i=0;i<50;i++)h.assertTrue(HitStop.factor(player,animation)<.1F,"Render queries consumed hit stop");});h.runAtTickTime(8,()->{h.assertTrue(HitStop.factor(player,yesman.epicfight.gameasset.Animations.BATTOJUTSU)==1,"Hit stop did not expire");var patch=Bones.patch(player);patch.getAnimator().getPlayerFor(null).tick(patch);h.assertTrue(patch.getAnimator().getPlayerFor(null).getElapsedTime()>.2F,"Animation did not resume");h.succeed();});}
}
