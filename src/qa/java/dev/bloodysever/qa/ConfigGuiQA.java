package dev.bloodysever.qa;

import dev.bloodysever.*;
import dev.bloodysever.client.SeverConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Development-only integration checks. Uses isolated test worlds and config files. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class ConfigGuiQA {
    private static int stage,age;private static volatile boolean verified;
    private static ConfigValues original;
    private static Button button(Screen screen,String name){return screen.children().stream().filter(child->child instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever."+name)).map(child->(Button)child).findFirst().orElseThrow();}
    private static EditBox firstField(Screen screen){return screen.children().stream().filter(child->child instanceof EditBox).map(child->(EditBox)child).findFirst().orElseThrow();}
    private static Screen open(Minecraft mc){
        var info=net.minecraftforge.fml.ModList.get().getModContainerById(BloodySever.ID).orElseThrow().getModInfo();
        var screen=net.minecraftforge.client.ConfigScreenHandler.getScreenFactoryFor(info).orElseThrow().apply(mc,new TitleScreen());
        if(!(screen instanceof SeverConfigScreen))throw new AssertionError("Forge Config button has no Bloody Sever screen");mc.setScreen(screen);return screen;
    }
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_CONFIG_SCREENSHOT "+message.getString()));}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.configQA"))return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;age++;
        if(stage==0 && mc.screen instanceof TitleScreen){open(mc);stage=1;age=0;}
        else if(stage==1 && age==20){
            var screen=mc.screen;var baseline=ConfigValues.readDefaults().tag();
            firstField(screen).setValue("137");button(screen,"save").onPress();
            if(!ConfigValues.readDefaults().tag().equals(baseline))throw new AssertionError("Invalid GUI value was saved");
            firstField(screen).setValue("63");button(screen,"off").onPress();button(screen,"save").onPress();
            var saved=ConfigValues.readDefaults().tag();if(saved.getDouble("severChance")!=.63 || !saved.getBoolean("weaponTrajectoryCuts"))throw new AssertionError("Main-menu GUI did not save defaults");
            System.out.println("BLOODYSEVER_CONFIG_DEFAULTS_TEST_PASS: Forge factory, invalid range rejected, chance and trajectory toggle saved");
        }else if(stage==1 && age==25){shot(mc,"settings-main.png");button(mc.screen,"next").onPress();}
        else if(stage==1 && age==30){shot(mc,"settings-limbs.png");button(mc.screen,"next").onPress();}
        else if(stage==1 && age==35){shot(mc,"settings-bleeding.png");button(mc.screen,"reset").onPress();button(mc.screen,"save").onPress();button(mc.screen,"cancel").onPress();stage=2;age=0;}
        else if(stage==2){
            var settings=new net.minecraft.world.level.LevelSettings("Configuration QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("ConfigQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=3;age=0;
        }else if(stage==3 && mc.level!=null && mc.player!=null && age>30){original=ConfigValues.current();open(mc);stage=4;age=0;}
        else if(stage==4 && mc.screen instanceof SeverConfigScreen && button(mc.screen,"save").active){
            firstField(mc.screen).setValue("77");button(mc.screen,"off").onPress();button(mc.screen,"save").onPress();stage=5;age=0;
        }else if(stage==5){
            if(age%5==0)mc.getSingleplayerServer().execute(()->verified=SeverConfig.CHANCE.get()==.77 && SeverConfig.WEAPON_CUTS.get());
            if(verified && button(mc.screen,"save").active){shot(mc,"settings-world.png");SeverConfigScreen.receive(new ConfigPackets.Snapshot(ConfigValues.current().tag(),false,"readonly"));stage=6;age=0;}
            else if(age>120)throw new AssertionError("GUI world update did not reach server and acknowledge");
        }else if(stage==6 && age==10){
            if(button(mc.screen,"save").active)throw new AssertionError("Read-only GUI has an enabled save button");shot(mc,"settings-readonly.png");mc.setScreen(null);VisualQA.armorScene(mc);stage=7;age=0;
            System.out.println("BLOODYSEVER_CONFIG_WORLD_TEST_PASS: actual request/update/ack, server values changed, readonly controls disabled");
        }else if(stage==7 && age==100){SliceRenderChecks.run(mc);shot(mc,"slice-with-gui.png");mc.getSingleplayerServer().execute(()->original.apply());stage=8;age=0;}
        else if(stage==8 && age==10){mc.getSingleplayerServer().execute(()->{var list=new java.util.ArrayList<net.minecraft.world.entity.Entity>();mc.getSingleplayerServer().overworld().getAllEntities().forEach(e->{if(e instanceof SeveredLimb)list.add(e);});list.forEach(net.minecraft.world.entity.Entity::discard);});}
        else if(stage==8 && age==40){shot(mc,"slice-body-only.png");open(mc);stage=9;System.out.println("BLOODYSEVER_CONFIG_GUI_ALL_TESTS_PASS");}
    }
}

