package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.api.animation.types.AttackAnimation;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class CorpseCutGameTests {
    private static void check(GameTestHelper h,boolean v,String text){if(!v)h.fail(text);}
    private static SeveredLimb body(GameTestHelper h){var z=EntityType.ZOMBIE.create(h.getLevel());z.setPos(h.absoluteVec(new Vec3(3,2,3)));z.setNoAi(true);h.getLevel().addFreshEntity(z);var corpse=Corpses.create(z,Bones.patch(z),Map.of(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET)),0);corpse.setNoGravity(true);h.getLevel().addFreshEntity(corpse);z.discard();return corpse;}
    private static PlanarCut.Plane headPlane(SeveredLimb body,double height){var arm=CorpseCuts.armature(body);var joint=arm.searchJointByName("Head");var cut=new WeaponSlice("Head",OpenMatrix4f.transform(joint.getToOrigin(),new Vec3(0,height,0)),WeaponSlice.direction(joint.getToOrigin(),new Vec3(0,1,0)),0);return CutHistory.plane(cut,arm,body.frozen);}
    private static Vec3 head(SeveredLimb body){var arm=CorpseCuts.armature(body);return CorpseCuts.world(body,OpenMatrix4f.transform(body.frozen[arm.searchJointByName("Head").getId()],Vec3.ZERO));}
    @GameTest(template="empty",batch="corpse_cut",timeoutTicks=20)
    public static void discardingAHealthyMobDoesNotCreateAnUncutDuplicateCorpse(GameTestHelper h){var z=EntityType.ZOMBIE.create(h.getLevel());z.setPos(h.absoluteVec(new Vec3(3,2,3)));h.getLevel().addFreshEntity(z);var id=z.getUUID();z.discard();h.runAtTickTime(5,()->{check(h,h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(8),e->e.corpse && id.equals(e.sourceUuid)).isEmpty(),"Healthy discarded mob generated a phantom corpse");h.succeed();});}
    @GameTest(template="empty",batch="corpse_cut",timeoutTicks=30)
    public static void corpseCutsHaveIndependentLimitsAndPreserveFrozenMaterialAndAge(GameTestHelper h){
        var initial=body(h);h.runAtTickTime(5,()->{int limit=SeverConfig.MAX_CORPSE_CUTS.get(),live=SeverConfig.MAX_CUTS.get();boolean multi=SeverConfig.MULTI_CUTS.get();try{SeverConfig.MAX_CORPSE_CUTS.set(2);SeverConfig.MAX_CUTS.set(1);SeverConfig.MULTI_CUTS.set(false);
            initial.age=1300;initial.setYRot(33);initial.setXRot(-12);initial.roll(21);Vec3 torsoBefore=CorpseCuts.world(initial,OpenMatrix4f.transform(initial.frozen[CorpseCuts.armature(initial).searchJointByName("Torso").getId()],Vec3.ZERO));
            var next=CorpseCuts.dissect(initial,Limb.HEAD,headPlane(initial,1.85),true);check(h,next!=null && initial.isRemoved() && next.corpseCuts==1,"Corpse was not cut and counted");
            Vec3 torsoAfter=CorpseCuts.world(next,OpenMatrix4f.transform(next.frozen[CorpseCuts.armature(next).searchJointByName("Torso").getId()],Vec3.ZERO));check(h,torsoBefore.distanceToSqr(torsoAfter)<1E-8,"Cut reset corpse pose or moved retained geometry");
            next=CorpseCuts.dissect(next,Limb.HEAD,headPlane(next,1.72),true);check(h,next!=null && next.corpseCuts==2,"Living per-limb limit incorrectly blocked corpse cut");check(h,next.age==1300 && next.isBleeding(),"Corpse cut reset lifetime or failed to restart wound bleeding");
            check(h,CorpseCuts.dissect(next,Limb.HEAD,headPlane(next,1.6),true)==null,"Exceeded corpse cut limit");
            var saved=new CompoundTag();next.saveWithoutId(saved);var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(saved);check(h,restored.corpseCuts==2 && restored.priorSlices.equals(next.priorSlices) && restored.armor.get(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET),"Corpse lost cut state or visual armor in save");
            var buffer=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{next.writeSpawnData(buffer);restored.readSpawnData(buffer);check(h,restored.corpseCuts==2 && restored.bodyPoints.equals(next.bodyPoints),"Corpse lost count or collision shape in spawn");}finally{buffer.release();}h.succeed();
        }finally{SeverConfig.MAX_CORPSE_CUTS.set(limit);SeverConfig.MAX_CUTS.set(live);SeverConfig.MULTI_CUTS.set(multi);}});
    }
    @GameTest(template="empty",batch="corpse_cut",timeoutTicks=30)
    public static void zeroAndMissesDoNotConsumeCorpseCuts(GameTestHelper h){var corpse=body(h);h.runAtTickTime(5,()->{int limit=SeverConfig.MAX_CORPSE_CUTS.get();try{SeverConfig.MAX_CORPSE_CUTS.set(0);check(h,CorpseCuts.dissect(corpse,Limb.HEAD,headPlane(corpse,1.8),true)==null,"Zero did not disable corpse cuts");SeverConfig.MAX_CORPSE_CUTS.set(8);check(h,CorpseCuts.dissect(corpse,Limb.HEAD,new PlanarCut.Plane(new Vec3(0,100,0),new Vec3(0,1,0)),true)==null && corpse.corpseCuts==0 && !corpse.isRemoved(),"Miss consumed count or removed corpse");h.succeed();}finally{SeverConfig.MAX_CORPSE_CUTS.set(limit);}});}
    @GameTest(template="empty",batch="corpse_cut",timeoutTicks=30)
    public static void vanillaPlayerAttackCanDismemberAPickableCorpse(GameTestHelper h){var corpse=body(h);var attacker=h.makeMockSurvivalPlayer();h.runAtTickTime(5,()->{boolean precise=SeverConfig.WEAPON_CUTS.get();double chance=SeverConfig.CHANCE.get();try{SeverConfig.WEAPON_CUTS.set(false);SeverConfig.CHANCE.set(1.0);Vec3 point=head(corpse).add(0,.1,0);attacker.setPos(point.add(0,-attacker.getEyeHeight(),2));attacker.setYRot(180);attacker.setXRot(0);attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));check(h,corpse.isPickable() && corpse.isAttackable(),"Corpse cannot be targeted");attacker.attack(corpse);check(h,corpse.isRemoved(),"Actual vanilla attack did not dismember corpse");
            var pieces=h.getLevel().getEntitiesOfClass(SeveredLimb.class,corpse.getBoundingBox().inflate(5),e->Objects.equals(e.corpseKey,corpse.corpseKey));check(h,pieces.stream().anyMatch(e->e.corpse && !e.corpseCaps.isEmpty()) && pieces.stream().anyMatch(e->!e.corpse && e.manualCutCap),"Whole-region corpse cut lost a body or fragment wound cap");h.succeed();}finally{SeverConfig.WEAPON_CUTS.set(precise);SeverConfig.CHANCE.set(chance);}});}
    @GameTest(template="empty",batch="corpse_cut",timeoutTicks=30)
    public static void epicFightAnimationSweepReachesCorpseAndOnlyCutsOncePerSwing(GameTestHelper h){var corpse=body(h);var attacker=h.makeMockSurvivalPlayer();attacker.setPos(h.absoluteVec(new Vec3(3,2,7)));attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));h.runAtTickTime(5,()->{boolean precise=SeverConfig.WEAPON_CUTS.get();double chance=SeverConfig.CHANCE.get();try{SeverConfig.WEAPON_CUTS.set(true);SeverConfig.CHANCE.set(1.0);
            attacker.xOld=attacker.getX();attacker.yOld=attacker.getY();attacker.zOld=attacker.getZ();
            var animation=yesman.epicfight.gameasset.Animations.SWORD_AUTO1.get();var phase=animation.phases[0];var patch=Bones.patch(attacker);var player=patch.getAnimator().getPlayerFor(null);player.setPlayAnimation(animation.getAccessor());player.setElapsedTime(phase.preDelay,phase.contact-.001F);CorpseCuts.begin(attacker);
            var pose=animation.getPoseByTime(patch,phase.preDelay,1);var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),patch.getArmature().getBindedTransformFor(pose,patch.getArmature().searchJointByName("Tool_R")),null);Vec3 blade=attacker.position().add(OpenMatrix4f.transform(matrix,new Vec3(0,0,-.4)));corpse.setPos(corpse.position().add(blade.subtract(head(corpse))));
            animation.tick(patch);check(h,corpse.lastCorpseHit==h.getLevel().getGameTime(),"Epic Fight collision did not reach corpse damage hook");
            check(h,corpse.isRemoved(),"Epic Fight corpse hit did not produce an actual precise cut");
            var next=h.getLevel().getEntitiesOfClass(SeveredLimb.class,corpse.getBoundingBox().inflate(6),e->e.corpse && Objects.equals(e.corpseKey,corpse.corpseKey)).get(0);next.lastCorpseHit=-100;check(h,!CorpseCuts.attack(next,attacker,true) && next.corpseCuts==1,"Same swing cut replacement corpse again");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(precise);SeverConfig.CHANCE.set(chance);}});}
}

