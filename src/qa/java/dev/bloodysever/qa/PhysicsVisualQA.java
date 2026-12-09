package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PhysicsVisualQA {
    private static int stage,age;private static volatile SeveredLimb corpse;private static Vec3 before;
    private static WeaponSlice cut(LivingEntity e,double y,Vec3 normal){var j=Bones.patch(e).getArmature().searchJointByName("Torso");return new WeaponSlice("Torso",OpenMatrix4f.transform(j.getToOrigin(),new Vec3(0,y,0)),WeaponSlice.direction(j.getToOrigin(),normal),0);}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_RIGID_SCREENSHOT "+message.getString()));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.physicsQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            var settings=new net.minecraft.world.level.LevelSettings("Rigid Physics QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("RigidQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && mc.level!=null && age>30){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());SeverConfig.DAMAGE.set(0.0);SeverConfig.MAX_BLOOD.set(0);SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(true);SeverConfig.MAX_CUTS.set(16);
                for(int x=1;x<=4;x++)level.setBlockAndUpdate(new BlockPos(x,-60,-2),Blocks.OAK_FENCE.defaultBlockState());
                for(var p:level.players())p.teleportTo(level,0,-60,5,180,20);
                for(int i=0;i<3;i++){var z=EntityType.HUSK.create(level);z.setPos((i-1)*2.5,-60,0);z.setNoAi(true);z.setSilent(true);z.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));z.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.LEATHER_CHESTPLATE));level.addFreshEntity(z);z.getPersistentData().putInt("RigidFixture",i+1);}
            });stage=2;age=0;
        }else if(stage==2 && age==25){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();var actors=level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,new net.minecraft.world.phys.AABB(-6,-61,-3,6,-56,3));
                for(var z:actors){int i=z.getPersistentData().getInt("RigidFixture");if(i==1){corpse=Corpses.create(z,Bones.patch(z),Map.of(EquipmentSlot.HEAD,z.getItemBySlot(EquipmentSlot.HEAD),EquipmentSlot.CHEST,z.getItemBySlot(EquipmentSlot.CHEST)),0);corpse.setPos(-2.5,-58,0);corpse.roll(25);level.addFreshEntity(corpse);}
                    else{if(i==3){SeverEvents.sever(z,Limb.TORSO,null,cut(z,1.05,new Vec3(0,-1,0)));SeverEvents.sever(z,Limb.TORSO,null,cut(z,1.25,new Vec3(0,1,0)));}
                        Set<UUID> old=new HashSet<>();for(var d:level.getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(8),d->z.getUUID().equals(d.sourceUuid)))old.add(d.getUUID());
                        if(!SeverEvents.sever(z,Limb.TORSO,null,cut(z,i==3?1.08:1.1,i==3?new Vec3(0,1,0):new Vec3(.7,1,.1))))throw new AssertionError("Rigid cut fixture rejected");
                        for(var d:level.getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(8),d->z.getUUID().equals(d.sourceUuid))){if(old.contains(d.getUUID()) || !d.fragmentPositive)d.discard();else{d.setPos(z.getX(),-58,-.5);d.roll(55);d.setDeltaMovement(0,0,-.07);}}
                    }z.discard();
                }System.out.println("BLOODYSEVER_RIGID_SCENE_READY");
            });stage=3;age=0;
        }else if(stage==3 && age==200){shot(mc,"rigid-settled.png");
            mc.getSingleplayerServer().execute(()->{before=corpse.position();var p=mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);p.teleportTo(p.serverLevel(),corpse.getBoundingBox().minX-.22,-60,corpse.getZ(),-90,35);});stage=4;age=0;
        }else if(stage==4 && age>=10 && age<=30){mc.getSingleplayerServer().execute(()->{var p=mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);p.teleportTo(p.serverLevel(),p.getX()+.045,p.getY(),p.getZ(),-90,35);});}
        else if(stage==4 && age==70){
            mc.getSingleplayerServer().execute(()->{if(corpse.position().distanceToSqr(before)<.005)throw new AssertionError("Walking player did not move corpse in actual client world");System.out.println("BLOODYSEVER_CORPSE_PUSH_CLIENT_PASS moved="+corpse.position().distanceTo(before));for(var p:mc.getSingleplayerServer().getPlayerList().getPlayers())p.teleportTo(p.serverLevel(),0,-60,5,180,20);});stage=5;age=0;
        }else if(stage==5 && age==20){shot(mc,"rigid-after-push.png");mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));System.out.println("BLOODYSEVER_RIGID_CLIENT_DONE");stage=6;}
    }
}
