package dev.bloodysever.qa;

import dev.bloodysever.*;
import dev.bloodysever.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class MultiCutVisualQA {
    private static int stage,age;private static volatile boolean ready;
    private static WeaponSlice cut(net.minecraft.world.entity.LivingEntity e,Limb l,Vec3 p,Vec3 n){var j=Bones.patch(e).getArmature().searchJointByName(l.root);return new WeaponSlice(l.root,OpenMatrix4f.transform(j.getToOrigin(),p),WeaponSlice.direction(j.getToOrigin(),n),0);}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_MULTI_SCREENSHOT "+message.getString()));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.multiCutQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            var settings=new net.minecraft.world.level.LevelSettings("Multi-cut QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("MultiCutQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.level!=null && mc.player!=null && age>30){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());
                SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MAX_CUTS.set(3);SeverConfig.DAMAGE.set(0.0);SeverConfig.MAX_BLOOD.set(0);
                for(var player:mc.getSingleplayerServer().getPlayerList().getPlayers())player.teleportTo(level,0,-60,5,180,8);
                for(int i=0;i<3;i++){
                    var z=EntityType.HUSK.create(level);z.setPos((i-1)*2.4,-60,-2);z.setNoAi(true);z.setSilent(true);level.addFreshEntity(z);
                    z.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));z.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));z.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.IRON_LEGGINGS));z.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.GOLDEN_BOOTS));
                }
            });stage=2;age=0;
        }else if(stage==2 && age==30){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();var list=level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,new net.minecraft.world.phys.AABB(-8,-61,-5,8,-56,2));list.sort(java.util.Comparator.comparingDouble(Entity::getX));
                for(int i=0;i<list.size();i++){
                    var z=list.get(i);if(i==0){if(!SeverEvents.sever(z,Limb.TORSO,null,cut(z,Limb.TORSO,new Vec3(0,1.08,0),new Vec3(.2,1,.1))))throw new AssertionError("Linked torso fixture failed");}
                    else if(i==1)for(double y:new double[]{1.0,1.18,1.34}){if(!SeverEvents.sever(z,Limb.LEFT_ARM,null,cut(z,Limb.LEFT_ARM,new Vec3(-.375,y,0),new Vec3(0,-1,0))))throw new AssertionError("Repeat arm fixture failed");}
                    else for(double y:new double[]{1.85,1.72,1.6}){if(!SeverEvents.sever(z,Limb.HEAD,null,cut(z,Limb.HEAD,new Vec3(0,y,0),new Vec3(.2,1,0))))throw new AssertionError("Repeat head fixture failed");}
                    int n=0;for(var drop:level.getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(5),d->z.getUUID().equals(d.sourceUuid))){drop.setPos(z.getX()+(n++-1)*.6,-59.7,.5);drop.setNoGravity(true);drop.setDeltaMovement(Vec3.ZERO);var tag=new net.minecraft.nbt.CompoundTag();drop.saveWithoutId(tag);tag.putFloat("SpinYaw",0);tag.putFloat("SpinPitch",0);drop.load(tag);for(var p:mc.getSingleplayerServer().getPlayerList().getPlayers())p.connection.send(new net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket(drop));}
                }
                ready=true;System.out.println("BLOODYSEVER_MULTI_SCENE_READY: linked torso+arms, 3 arm cuts, 3 head cuts");
            });stage=3;age=0;
        }else if(stage==3 && ready && age>80){
            MultiCutRenderChecks.run(mc);mc.options.hideGui=true;shot(mc,"multi-cut-scene.png");stage=4;age=0;
        }else if(stage==4 && age==10){
            mc.setScreen(new SeverConfigScreen(new net.minecraft.client.gui.screens.TitleScreen()));stage=5;age=0;
        }else if(stage==5 && age==30){
            var screen=mc.screen;for(int i=0;i<3;i++)screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("config.bloodysever.next")).map(child->(net.minecraft.client.gui.components.Button)child).findFirst().orElseThrow().onPress();
            var field=mc.screen.children().stream().filter(x->x instanceof net.minecraft.client.gui.components.EditBox).map(x->(net.minecraft.client.gui.components.EditBox)x).findFirst().orElseThrow();field.setValue("4");
            mc.screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("config.bloodysever.save")).map(child->(net.minecraft.client.gui.components.Button)child).findFirst().orElseThrow().onPress();stage=6;age=0;
        }else if(stage==6 && age==30){
            if(SeverConfig.MAX_CUTS.get()!=4)throw new AssertionError("New GUI field did not reach server");shot(mc,"multi-cut-settings.png");System.out.println("BLOODYSEVER_MULTI_GUI_TEST_PASS maxCutsPerLimb=4");stage=7;
        }
    }
}
