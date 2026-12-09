package dev.bloodysever.qa;

import dev.bloodysever.*;
import dev.bloodysever.client.*;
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

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class BloodEffectsVisualQA {
    private static int stage,age;private static volatile java.util.UUID victim;
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_EFFECT_SCREENSHOT "+message.getString()));}
    private static void pool(net.minecraft.server.level.ServerLevel level,int left,int right){
        for(int x=left-1;x<=right+1;x++)for(int z=-3;z<=2;z++)for(int y=-63;y<=-60;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),x==left-1 || x==right+1 || z==-3 || z==2 || y==-63?Blocks.STONE.defaultBlockState():Blocks.WATER.defaultBlockState());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.effectsQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen!=null && mc.screen.getClass().getSimpleName().contains("Accessibility"))mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen && mc.getOverlay()==null){
            var settings=new net.minecraft.world.level.LevelSettings("Blood Effects QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("BloodEffectsQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && mc.level!=null && age>30){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());
                SeverConfig.PATCH_CORPSES.set(true);SeverConfig.SCREEN_BLOOD.set(true);SeverConfig.WATER_BLOOD.set(true);SeverConfig.DAMAGE.set(0.0);SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MAX_BLOOD.set(480);
                pool(level,-3,0);pool(level,2,5);for(var p:level.players())p.teleportTo(level,1,-59,5,180,35);
                var z=EntityType.HUSK.create(level);z.setPos(-5,-60,0);z.setNoAi(true);z.setSilent(true);z.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));z.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));level.addFreshEntity(z);victim=z.getUUID();
            });stage=2;age=0;
        }else if(stage==2 && age==30){
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();var z=(net.minecraft.world.entity.LivingEntity)level.getEntity(victim);z.hurt(z.damageSources().generic(),1000);
                for(int i=0;i<20;i++)Blood.spray(level,z,new Vec3(-1,-60.4,0),new Vec3(0,.1,0),3,.15);
                for(var p:level.players())Blood.spray(level,z,p.getEyePosition().add(0,-.2,-.65),new Vec3(0,.1,1),12,.4);
            });stage=3;age=0;
        }else if(stage==3 && age==30){
            if(ScreenBlood.count()==0)throw new AssertionError("Actual server spray sent no screen splatter");shot(mc,"screen-blood.png");System.out.println("BLOODYSEVER_SCREEN_PACKET_PASS droplets="+ScreenBlood.count());
        }else if(stage==3 && age==160){
            BloodWater.rebuild();int near=net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(mc.level,new BlockPos(-1,-61,0)),separated=net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(mc.level,new BlockPos(3,-61,0));
            if(BloodWater.cells()==0 || ((near>>16)&255)<=((separated>>16)&255))throw new AssertionError("Water color hook not red: "+Integer.toHexString(near)+" vs "+Integer.toHexString(separated));
            System.out.println("BLOODYSEVER_WATER_TINT_PASS cells="+BloodWater.cells()+" near="+Integer.toHexString(near)+" separated="+Integer.toHexString(separated));ScreenBlood.clear();shot(mc,"water-blood.png");
            mc.getSingleplayerServer().execute(()->{for(var p:mc.getSingleplayerServer().overworld().players())p.teleportTo(mc.getSingleplayerServer().overworld(),-5,-60,3,180,40);});stage=4;age=0;
        }else if(stage==4 && age==35){
            int bodies=0;for(var e:mc.level.entitiesForRendering())if(e instanceof SeveredLimb body && body.corpse && victim.equals(body.sourceUuid)){bodies++;if(body.frozen.length==0 || body.armor.get(EquipmentSlot.HEAD).isEmpty())throw new AssertionError("Corpse render data lost");}
            if(bodies!=1)throw new AssertionError("Corpse missing or duplicated: "+bodies);shot(mc,"patched-corpse.png");System.out.println("BLOODYSEVER_CORPSE_CLIENT_PASS bodies="+bodies);
            mc.getSingleplayerServer().execute(()->{for(var p:mc.getSingleplayerServer().overworld().players())p.teleportTo(mc.getSingleplayerServer().overworld(),-1,-62,0,0,0);});stage=5;age=0;
        }else if(stage==5 && age==25){shot(mc,"underwater-blood.png");mc.setScreen(new SeverConfigScreen(new net.minecraft.client.gui.screens.TitleScreen()));stage=6;age=0;}
        else if(stage==6 && age==30){for(int i=0;i<3;i++)mc.screen.children().stream().filter(x->x instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("config.bloodysever.next")).map(x->(net.minecraft.client.gui.components.Button)x).findFirst().orElseThrow().onPress();stage=7;age=0;}
        else if(stage==7 && age==10){shot(mc,"blood-effect-settings.png");System.out.println("BLOODYSEVER_EFFECTS_CLIENT_ALL_PASS");stage=8;}
        else if(stage==8 && age==20)mc.stop();
    }
}
