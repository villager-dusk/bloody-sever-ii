package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class ModelMobGameTests {
    private static ConfigValues original;
    private static final Set<java.util.UUID> SPAWNED=new HashSet<>();
    @BeforeBatch(batch="model_mobs") public static void before(net.minecraft.server.level.ServerLevel level){SPAWNED.clear();original=ConfigValues.current();SeverConfig.CHANCE.set(1.0);SeverConfig.PROGRESSIVE_CUTS.set(false);SeverConfig.MAX_BLOOD.set(0);SeverConfig.ENTITY_BLOOD.set(false);SeverConfig.DAMAGE.set(0.0);}
    @AfterBatch(batch="model_mobs") public static void after(net.minecraft.server.level.ServerLevel level){var remove=new ArrayList<Entity>();for(var e:level.getAllEntities())if(SPAWNED.contains(e.getUUID()) || e instanceof SeveredLimb body && SPAWNED.contains(body.sourceUuid))remove.add(e);remove.forEach(Entity::discard);SPAWNED.clear();original.applyRuntime();}
    private static void cuts(GameTestHelper h,EntityType<? extends LivingEntity> type){
        for(boolean precise:new boolean[]{false,true}){
            var mob=type.create(h.getLevel());mob.setPos(h.absoluteVec(new Vec3(4,3,4)));mob.setNoGravity(true);if(mob instanceof Mob m)m.setNoAi(true);h.getLevel().addFreshEntity(mob);SPAWNED.add(mob.getUUID());
            h.assertTrue(ModelAnatomy.supports(mob) && Bones.supported(mob),"Special model is not supported: "+type);
            var p=Bones.patch(mob);var arm=p.getArmature();var poses=arm.getPoseAsTransformMatrix(p.getAnimator().getPose(1),false);
            var input=ModelAnatomy.posed(arm,poses,0,new net.minecraft.nbt.CompoundTag());h.assertTrue(input.stream().anyMatch(f->f.region()==Limb.HEAD),"No head triangles: "+type);
            SeverConfig.WEAPON_CUTS.set(precise);h.assertTrue(SeverEvents.sever(mob,Limb.HEAD,null),"Head cut failed: "+type+" precise="+precise);
            h.assertTrue((Wounds.mask(mob)&Limb.HEAD.bit())!=0,"Wound not recorded: "+type);
            var drops=h.getLevel().getEntitiesOfClass(SeveredLimb.class,mob.getBoundingBox().inflate(32),d->mob.getUUID().equals(d.sourceUuid));h.assertTrue(!drops.isEmpty(),"No detached entity: "+type);
            for(var drop:drops){h.assertTrue(!drop.vanillaFallback && drop.frozen.length==arm.getJointNumber() && !drop.bodyPoints.isEmpty(),"Detached entity has no animated shape/physics: "+type);h.assertTrue(!CorpseCuts.faces(drop,arm).isEmpty(),"Detached shape empty: "+type);drop.discard();}
            var remaining=CutVolumes.remaining(mob);h.assertTrue(precise?remaining.stream().anyMatch(CutMesh.Face::cap):remaining.stream().noneMatch(f->f.region()==Limb.HEAD),"Cut surface/hiding missing: "+type);mob.discard();
        }System.out.println("MODEL231_CUT_PASS entity="+type+" whole=true precise=true");h.succeed();
    }
    @GameTest(template="empty",batch="model_mobs",timeoutTicks=30) public static void ironGolemWholeAndPrecision(GameTestHelper h){cuts(h,EntityType.IRON_GOLEM);}
    @GameTest(template="empty",batch="model_mobs",timeoutTicks=30) public static void spiderWholeAndPrecision(GameTestHelper h){cuts(h,EntityType.SPIDER);}
    @GameTest(template="empty",batch="model_mobs",timeoutTicks=30) public static void witherWholeAndPrecision(GameTestHelper h){cuts(h,EntityType.WITHER);}
    @GameTest(template="empty",batch="model_mobs",timeoutTicks=30) public static void dragonWholeAndPrecision(GameTestHelper h){cuts(h,EntityType.ENDER_DRAGON);}
    @GameTest(template="empty",batch="model_mobs",timeoutTicks=30) public static void specialCorpsesCanBeCutAgain(GameTestHelper h){
        for(var type:List.of(EntityType.IRON_GOLEM,EntityType.SPIDER,EntityType.WITHER,EntityType.ENDER_DRAGON)){
            var mob=(LivingEntity)type.create(h.getLevel());mob.setPos(h.absoluteVec(new Vec3(4,3,4)));if(mob instanceof Mob m)m.setNoAi(true);h.getLevel().addFreshEntity(mob);SPAWNED.add(mob.getUUID());var patch=Bones.patch(mob);
            var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.initializeCorpse(mob,patch);var arm=patch.getArmature();var faces=CorpseCuts.faces(body,arm);Vec3 center=Vec3.ZERO;int count=0;
            for(var f:faces)if(f.region()==Limb.HEAD)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){center=center.add(v.point());count++;}center=center.scale(1.0/count);
            var next=CorpseCuts.dissect(body,Limb.HEAD,new PlanarCut.Plane(center,new Vec3(0,1,0)),true);h.assertTrue(next!=null && next.corpseCuts==1,"Special corpse cannot be cut: "+type);mob.discard();
        }System.out.println("MODEL231_CORPSE_PASS models=4");h.succeed();
    }
    @BeforeBatch(batch="model_progress") public static void beforeProgress(net.minecraft.server.level.ServerLevel level){before(level);SeverConfig.PROGRESSIVE_CUTS.set(true);SeverConfig.WEAPON_CUTS.set(true);}
    @AfterBatch(batch="model_progress") public static void afterProgress(net.minecraft.server.level.ServerLevel level){after(level);}
    @GameTest(template="empty",batch="model_progress",timeoutTicks=30) public static void specialModelsNeedRepeatedHitsAndKeepFirstHitWound(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();var mobs=new ArrayList<LivingEntity>();for(var type:List.of(EntityType.IRON_GOLEM,EntityType.SPIDER,EntityType.WITHER,EntityType.ENDER_DRAGON)){
            var mob=(LivingEntity)type.create(h.getLevel());mob.setPos(h.absoluteVec(new Vec3(4,3,4)));mob.setNoGravity(true);if(mob instanceof Mob m)m.setNoAi(true);h.getLevel().addFreshEntity(mob);SPAWNED.add(mob.getUUID());mobs.add(mob);
        }
        h.runAtTickTime(3,()->{for(var mob:mobs){var p=Bones.patch(mob);var faces=CutVolumes.remaining(mob);Vec3 center=Vec3.ZERO;int count=0;for(var f:faces)if(f.region()==Limb.HEAD)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){center=center.add(v.point());count++;}center=mob.position().add(yesman.epicfight.api.utils.math.OpenMatrix4f.transform(Bones.modelWorld(p,1),center.scale(1.0/count)));player.setPos(center.add(0,-player.getEyeHeight(),-3));
            try(var scope=ProgressiveCuts.hit(player,9,false)){h.assertTrue(ModelCuts.sever(mob,Limb.HEAD,player) && Wounds.mask(mob)==0,"First special hit detached");}h.assertTrue(BloodStains.read(BloodStains.data(mob)).stream().anyMatch(BloodStains.Stain::wound),"First special hit left no wound: "+mob.getType());
        }});
        h.runAtTickTime(6,()->{for(var mob:mobs)try(var scope=ProgressiveCuts.hit(player,9,false)){h.assertTrue(ModelCuts.sever(mob,Limb.HEAD,player) && Wounds.mask(mob)!=0,"Second matching special hit did not detach: "+mob.getType());}System.out.println("MODEL231_PROGRESS_PASS models=4 first_hit_wound=true");h.succeed();});
    }
}
