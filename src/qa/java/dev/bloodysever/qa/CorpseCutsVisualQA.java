package dev.bloodysever.qa;

import java.util.*;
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
public final class CorpseCutsVisualQA {
    private static int stage,age;private static volatile SeveredLimb left,right;
    private static PlanarCut.Plane plane(SeveredLimb body,Limb region,double height){var arm=CorpseCuts.armature(body);var j=arm.searchJointByName(region.root);return CutHistory.plane(new WeaponSlice(region.root,OpenMatrix4f.transform(j.getToOrigin(),new Vec3(0,height,0)),WeaponSlice.direction(j.getToOrigin(),new Vec3(0,1,0)),0),arm,body.frozen);}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_CORPSECUT_SCREENSHOT "+message.getString()));}
    private static net.minecraft.client.gui.components.Button button(Minecraft mc,String key){return mc.screen.children().stream().filter(x->x instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("config.bloodysever."+key)).map(x->(net.minecraft.client.gui.components.Button)x).findFirst().orElseThrow();}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.corpseQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){var settings=new net.minecraft.world.level.LevelSettings("Corpse Cuts QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("CorpseCutsQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;}
        else if(stage==1 && mc.level!=null && mc.player!=null && age>30){mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(true);SeverConfig.MAX_CORPSE_CUTS.set(2);SeverConfig.CHANCE.set(1.0);SeverConfig.MAX_BLOOD.set(120);
            for(var p:level.players())p.teleportTo(level,0,-60,4,180,27);
            for(int i=0;i<2;i++){var z=EntityType.HUSK.create(level);z.setPos(i==0?-1.3:1.3,-60,0);z.setNoAi(true);level.addFreshEntity(z);var body=Corpses.create(z,Bones.patch(z),Map.of(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET),EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE)),0);body.age=1300;level.addFreshEntity(body);if(i==0)left=body;else right=body;z.discard();}
        });stage=2;age=0;}
        else if(stage==2 && age==40){mc.getSingleplayerServer().execute(()->{left=CorpseCuts.dissect(left,Limb.HEAD,plane(left,Limb.HEAD,1.85),true);right=CorpseCuts.dissect(right,Limb.TORSO,plane(right,Limb.TORSO,1.12),true);if(left==null || right==null)throw new AssertionError("First corpse cuts failed");});}
        else if(stage==2 && age==90){mc.getSingleplayerServer().execute(()->{left=CorpseCuts.dissect(left,Limb.HEAD,plane(left,Limb.HEAD,1.72),true);if(left==null || left.corpseCuts!=2 || CorpseCuts.dissect(left,Limb.HEAD,plane(left,Limb.HEAD,1.6),true)!=null)throw new AssertionError("Corpse count limit failed");System.out.println("BLOODYSEVER_CORPSECUT_SERVER_PASS headCuts=2 linkedCuts="+right.corpseCuts);});}
        else if(stage==2 && age==160){
            int roots=0,parts=0;for(var e:mc.level.entitiesForRendering())if(e instanceof SeveredLimb body){if(body.corpse){roots++;if(body.corpseCuts<1 || body.bodyPoints.isEmpty())throw new AssertionError("Client corpse snapshot did not update");}else parts++;}
            if(roots!=2 || parts<3)throw new AssertionError("Missing corpse or fragment snapshots: "+roots+"/"+parts);shot(mc,"corpse-cut-scene.png");System.out.println("BLOODYSEVER_CORPSECUT_CLIENT_PASS roots="+roots+" fragments="+parts);mc.setScreen(new SeverConfigScreen(new net.minecraft.client.gui.screens.TitleScreen()));stage=3;age=0;
        }else if(stage==3 && age==30){for(int i=0;i<4;i++)button(mc,"next").onPress();var field=mc.screen.children().stream().filter(x->x instanceof net.minecraft.client.gui.components.EditBox).map(x->(net.minecraft.client.gui.components.EditBox)x).findFirst().orElseThrow();field.setValue("3");button(mc,"save").onPress();stage=4;age=0;}
        else if(stage==4 && age==25){if(SeverConfig.MAX_CORPSE_CUTS.get()!=3)throw new AssertionError("Corpse limit GUI did not save to server");shot(mc,"corpse-cut-settings.png");System.out.println("BLOODYSEVER_CORPSECUT_GUI_PASS maxCorpseCuts=3");stage=5;}
    }
}
