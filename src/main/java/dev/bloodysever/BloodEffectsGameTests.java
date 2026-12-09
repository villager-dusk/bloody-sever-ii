package dev.bloodysever;

import java.util.*;
import com.mojang.authlib.GameProfile;
import dev.bloodysever.BloodDrop;

import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class BloodEffectsGameTests {
    private static void check(GameTestHelper h,boolean value,String message){if(!value)h.fail(message);}
    private static net.minecraft.world.entity.monster.Zombie zombie(GameTestHelper h){var z=EntityType.ZOMBIE.create(h.getLevel());z.setPos(h.absoluteVec(new Vec3(3,2,3)));z.setNoAi(true);z.setSilent(true);z.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));h.getLevel().addFreshEntity(z);return z;}
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=60)
    public static void patchedCorpseFallsToFloorInsteadOfFreezingInAir(GameTestHelper h){
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)h.setBlock(x,1,z,Blocks.STONE);var source=zombie(h);SeveredLimb[] corpse=new SeveredLimb[1];
        h.runAtTickTime(5,()->{corpse[0]=Corpses.create(source,Bones.patch(source),Map.of(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET)),0);corpse[0].setPos(h.absoluteVec(new Vec3(3.5,4,3.5)));h.getLevel().addFreshEntity(corpse[0]);});
        h.runAtTickTime(45,()->{check(h,corpse[0].onGround(),"Corpse remained suspended in the air");check(h,Math.abs(corpse[0].getBoundingBox().minY-h.absoluteVec(new Vec3(3.5,2,3.5)).y)<.08,"Corpse sank through floor or hovered");h.succeed();});
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=180)
    public static void naturalPatchedDeathCreatesOneFrozenArmoredCorpseWithLimbLifetime(GameTestHelper h){
        var z=zombie(h);h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(false);check(h,SeverEvents.sever(z,Limb.LEFT_ARM,null),"Corpse wound fixture failed");}finally{SeverConfig.WEAPON_CUTS.set(mode);}z.hurt(z.damageSources().generic(),1000);});
        h.runAtTickTime(150,()->{
            check(h,z.isRemoved(),"Original Epic Fight death did not complete");
            var bodies=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(8),e->e.corpse && z.getUUID().equals(e.sourceUuid));check(h,bodies.size()==1,"Natural death did not create exactly one corpse: "+bodies.size());
            var corpse=bodies.get(0);check(h,corpse.frozen.length>0 && corpse.armor.get(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET),"Corpse lost pose or visual helmet");
            check(h,(corpse.sourceMissing&Limb.LEFT_ARM.bit())!=0 && !corpse.corpseCaps.isEmpty(),"Corpse restored the removed arm or lost its wound cap");
            var head=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(corpse.frozen[Bones.patch(EntityType.ZOMBIE.create(h.getLevel())).getArmature().searchJointByName("Head").getId()],Vec3.ZERO);
            check(h,head.y<.9,"Corpse froze the server's standing DUMMY pose instead of the final death pose: "+head);
            var saved=new CompoundTag();corpse.saveWithoutId(saved);var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(saved);check(h,restored.corpse && restored.age==corpse.age && restored.frozen.length==corpse.frozen.length,"Corpse lost state or lifetime on save");
            var buffer=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{corpse.writeSpawnData(buffer);restored.readSpawnData(buffer);check(h,restored.corpse && restored.armor.get(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET),"Corpse lost armor over spawn packet");}finally{buffer.release();}
            restored.age=SeverConfig.LIMB_LIFETIME.get()-1;restored.tick();check(h,restored.isRemoved(),"Corpse did not expire at the configured limb lifetime");h.succeed();
        });
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=30)
    public static void preciseModeNeverFallsBackToWholeLimbDrops(GameTestHelper h){
        var z=zombie(h);var cow=EntityType.COW.create(h.getLevel());cow.setPos(h.absoluteVec(new Vec3(6,2,3)));h.getLevel().addFreshEntity(cow);
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get();try{SeverConfig.WEAPON_CUTS.set(true);
            check(h,!SeverEvents.sever(z,Limb.LEFT_ARM,null),"Precise mode fell back without an attack animation");check(h,!SeverEvents.sever(cow,Limb.LEFT_ARM,null),"Precise mode used a whole-limb patchless fallback");
            check(h,Wounds.mask(z)==0 && Wounds.mask(cow)==0,"Rejected fallback changed wounds");
            SeverConfig.WEAPON_CUTS.set(false);check(h,SeverEvents.sever(z,Limb.LEFT_ARM,null),"Legacy mode no longer detaches complete limbs");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(mode);}});
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=30)
    public static void independentBloodTickDetectsWaterWithoutReplacingFluid(GameTestHelper h){
        var z=zombie(h);h.setBlock(4,2,3,Blocks.WATER);
        h.runAtTickTime(5,()->{boolean enabled=SeverConfig.WATER_BLOOD.get();try{SeverConfig.WATER_BLOOD.set(true);
            var blood=new BloodDrop(BloodySever.DROP.get(),z,h.getLevel());blood.setPos(h.absoluteVec(new Vec3(4.5,2.3,3.5)));h.getLevel().addFreshEntity(blood);blood.tick();
            check(h,blood.getPersistentData().getBoolean("BloodySeverWater"),"Independent blood tick did not detect entry into water");check(h,BloodEffects.clouds(h.getLevel())>0,"Water entry produced no shared cloud");check(h,h.getBlockState(new net.minecraft.core.BlockPos(4,2,3)).is(Blocks.WATER),"Water tint replaced a real fluid block");h.succeed();
        }finally{SeverConfig.WATER_BLOOD.set(enabled);}});
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=30)
    public static void bloodDissolvesWhenCrossingWaterWithinOneTick(GameTestHelper h){
        h.setBlock(4,2,3,Blocks.WATER);
        h.setBlock(4,1,3,Blocks.STONE);
        h.runAtTickTime(1,()->{
            var drop=new BloodDrop(BloodySever.DROP.get(),h.getLevel());
            drop.setPos(h.absoluteVec(new Vec3(4.5,3.6,3.5)));
            drop.setDeltaMovement(0,-2,0);
            h.getLevel().addFreshEntity(drop);
            drop.tick();
            check(h,drop.isRemoved() && drop.getPersistentData().getBoolean("BloodySeverWater"),"Fast drop skipped the water surface");
            h.succeed();
        });
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=30)
    public static void ordinaryFallProducesBloodWithoutDismemberment(GameTestHelper h){
        var victim=zombie(h);
        h.runAtTickTime(1,()->{
            check(h,victim.hurt(victim.damageSources().fall(),4),"Fall fixture did not deal damage");
            var drops=h.getLevel().getEntitiesOfClass(BloodDrop.class,victim.getBoundingBox().inflate(2),d->d.getOwner()==victim);
            check(h,!drops.isEmpty() && drops.size()<=24,"Ordinary damage did not produce a bounded blood spray");
            check(h,drops.stream().allMatch(d->d.getY()-victim.getY()<.35),"Fall spray did not originate at the feet");
            check(h,Wounds.mask(victim)==0,"Fall damage severed a limb");
            h.succeed();
        });
    }
    @GameTest(template="empty",batch="blood_effects",timeoutTicks=20)
    public static void screenBloodUsesRangeDirectionAndSolidOcclusion(GameTestHelper h){
        Vec3 origin=h.absoluteVec(new Vec3(2.5,2.7,3.5));
        check(h,BloodEffects.exposure(origin,new Vec3(1,0,0),origin.add(2,0,0))>BloodEffects.exposure(origin,new Vec3(-1,0,0),origin.add(2,0,0)),"Spray direction did not affect screen exposure");check(h,BloodEffects.exposure(origin,new Vec3(1,0,0),origin.add(5,0,0))==0,"Distant players splashed");
        var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"ScreenBloodQA"));p.setPos(h.absoluteVec(new Vec3(5.5,2,3.5)));
        check(h,BloodEffects.visible(h.getLevel(),origin,p),"Unobstructed spray was blocked");for(int y=2;y<=4;y++)h.setBlock(4,y,3,Blocks.STONE);check(h,!BloodEffects.visible(h.getLevel(),origin,p),"Blood passed through solid wall");h.succeed();
    }
}
