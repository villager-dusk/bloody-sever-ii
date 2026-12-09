package dev.bloodysever.qa;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class WomVisualQA {
    public static boolean done;
    private static final String[] ITEMS={"agony","antitheus","diamond_greataxe","diamond_staff","ender_blaster","gesetz","golden_greataxe","golden_staff","herrscher","iron_greataxe","iron_staff","moonless","netherite_greataxe","netherite_staff","ruine","satsujin","solar","stone_staff","tormented_mind","wooden_staff"};
    private static int stage,age,index;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.womVisualQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            mc.options.renderDistance().set(4);mc.options.simulationDistance().set(5);mc.options.framerateLimit().set(60);
            var settings=new net.minecraft.world.level.LevelSettings("WOM isolated QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("WomQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.level!=null && mc.player!=null && age>40){mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            mc.getSingleplayerServer().execute(()->{var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());for(var p:level.players())p.teleportTo(level,0,-60,0,0,10);});stage=2;age=0;
        }else if(stage==2 && age==1){String name=ITEMS[index];mc.getSingleplayerServer().execute(()->{for(var p:mc.getSingleplayerServer().overworld().players())p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("wom",name))));});
        }else if(stage==2 && age>35){String name=ITEMS[index];if(!ForgeRegistries.ITEMS.getKey(mc.player.getMainHandItem().getItem()).equals(new ResourceLocation("wom",name)))throw new AssertionError("Held item sync failed "+name);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"wom-"+name+".png",mc.getMainRenderTarget(),m->{});System.out.println("WOM_VISUAL_ITEM "+name);age=0;if(++index==ITEMS.length){stage=3;done=true;System.out.println("WOM_VISUAL_DONE items="+index);}
        }
    }
}
