package dev.bloodysever.qa;

import java.util.concurrent.CompletableFuture;
import dev.bloodysever.*;
import dev.bloodysever.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class CutPreviewClientQA {
    private static int stage,age;
    private static CompletableFuture<Void> reload;
    private static java.util.UUID victimId;
    private static long offBuilds;
    private static final java.util.Set<String> rendered=new java.util.HashSet<>();
    @SubscribeEvent public static void rendered(net.minecraftforge.client.event.RenderLevelStageEvent e){
        if(!Boolean.getBoolean("bloodysever.cutPreviewQA") || stage!=5 || e.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES || CutPreviewRenderer.segmentCount()==0)return;
        var mc=Minecraft.getInstance();rendered.add(!SeverConfig.WEAPON_CUTS.get()?"whole":mc.player.getMainHandItem().is(Items.IRON_AXE)?"axe":"sword");
        var target=CutPreviewRenderer.currentTarget();if(target!=null && !target.getItemBySlot(EquipmentSlot.CHEST).isEmpty())rendered.add("armor");
    }
    private static void require(boolean value,String why){if(!value)throw new AssertionError(why);}
    private static Button button(Minecraft mc,String key){return mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever."+key)).map(c->(Button)c).findFirst().orElseThrow();}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->System.out.println("CUT219_SCREENSHOT "+m.getString()));}
    private static void localPage(Minecraft mc){mc.setScreen(new SeverConfigScreen(new TitleScreen()));for(int i=0;i<9;i++)button(mc,"next").onPress();}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.cutPreviewQA"))return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;age++;
        if(stage==0 && mc.screen!=null && mc.screen.getClass().getSimpleName().contains("Accessibility"))mc.setScreen(new TitleScreen());
        if(stage==0 && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            require(!PreviewConfig.CUT_TRAJECTORY.getDefault(),"Preview is not default off");PreviewConfig.CUT_TRAJECTORY.set(false);localPage(mc);stage=1;age=0;
        }else if(stage==1){
            if(age==6){button(mc,"off").onPress();button(mc,"save").onPress();require(PreviewConfig.CUT_TRAJECTORY.get(),"Client GUI did not save preview");
                SeverConfigScreen.receive(new ConfigPackets.Snapshot(ConfigValues.defaults().tag(),false,"readonly"));require(button(mc,"save").active,"Local save requires server permissions");
                System.out.println("CUT219_GUI_PASS local=true editable_without_server_permission=true");}
            if(age==10)shot(mc,"cut219-settings-en.png");
            if(age==14){mc.options.languageCode="zh_cn";mc.getLanguageManager().setSelected("zh_cn");reload=mc.reloadResourcePacks();stage=2;age=0;}
        }else if(stage==2 && reload.isDone() && mc.getOverlay()==null){localPage(mc);stage=3;age=0;}
        else if(stage==3){
            if(age==8)shot(mc,"cut219-settings-zh.png");
            if(age==13){mc.options.renderDistance().set(3);mc.options.framerateLimit().set(60);var settings=new LevelSettings("Cut preview QA",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("CutPreview219-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(219,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=4;age=0;}
        }else if(stage==4 && mc.player!=null && age>60){
            mc.getSingleplayerServer().execute(()->{
                var l=mc.getSingleplayerServer().overworld();l.setDayTime(6000);l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());
                SeverConfig.WEAPON_CUTS.set(false);SeverConfig.CHANCE.set(1.0);SeverConfig.MULTI_CUTS.set(true);
                var player=l.players().get(0);player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));player.teleportTo(l,.5,-60,-1.1,0,0);
                var z=EntityType.HUSK.create(l);z.setPos(.5,-60,.5);z.setNoAi(true);z.setNoGravity(true);l.addFreshEntity(z);victimId=z.getUUID();
                for(int x=-2;x<=2;x++)for(int z0=-3;z0<=3;z0++)l.setBlockAndUpdate(new BlockPos(x,-61,z0),Blocks.STONE_BRICKS.defaultBlockState());
            });PreviewConfig.CUT_TRAJECTORY.set(false);mc.options.hideGui=true;stage=5;age=0;
        }else if(stage==5){
            if(age==20){offBuilds=CutPreviewRenderer.geometryBuilds;shot(mc,"cut219-off.png");}
            if(age==40){require(CutPreviewRenderer.segmentCount()==0 && CutPreviewRenderer.geometryBuilds==offBuilds,"Disabled preview built geometry");System.out.println("CUT219_DISABLED_PASS geometry_builds_while_off=0");PreviewConfig.CUT_TRAJECTORY.set(true);}
            if(age==70){require(rendered.contains("whole"),"Whole-limb contour did not render");System.out.println("CUT219_WHOLE_PASS rendered=true");shot(mc,"cut219-whole.png");}
            if(age==90){mc.getSingleplayerServer().execute(()->SeverConfig.WEAPON_CUTS.set(true));if(Bones.patch(mc.player) instanceof yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?> patch)patch.toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,false);}
            if(age==120){require(rendered.contains("sword"),"Precision sword contour did not render");System.out.println("CUT219_SWORD_PASS rendered=true");shot(mc,"cut219-sword.png");}
            if(age==140)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_AXE)));
            if(age==170){require(rendered.contains("axe"),"Precision axe contour did not render");System.out.println("CUT219_AXE_PASS rendered=true");shot(mc,"cut219-axe.png");}
            if(age==175)mc.getSingleplayerServer().execute(()->{var l=mc.getSingleplayerServer().overworld();var v=(LivingEntity)l.getEntity(victimId);v.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));BloodStains.add(v,v.position().add(0,1.1,-.15),new net.minecraft.world.phys.Vec3(0,0,-1),new net.minecraft.world.phys.Vec3(0,0,.3));});
            if(age==205){require(rendered.contains("armor"),"Armored target contour did not render");System.out.println("CUT219_ARMOR_PASS rendered=true");shot(mc,"cut219-armor.png");}
            if(age==210)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().setBlockAndUpdate(new BlockPos(0,-59,-1),Blocks.STONE.defaultBlockState()));
            if(age==235){require(CutPreviewRenderer.currentTarget()==null && CutPreviewRenderer.segmentCount()==0,"Preview sees through blocking stone");System.out.println("CUT219_WALL_PASS target_hidden=true");}
            if(age==250)mc.getSingleplayerServer().execute(()->{var l=mc.getSingleplayerServer().overworld();l.setBlockAndUpdate(new BlockPos(0,-59,-1),Blocks.AIR.defaultBlockState());l.players().get(0).setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);});
            if(age==275){require(CutPreviewRenderer.currentTarget()==null && CutPreviewRenderer.segmentCount()==0,"Empty hand retained preview");mc.getSingleplayerServer().execute(()->{var v=(LivingEntity)mc.getSingleplayerServer().overworld().getEntity(victimId);require(v!=null && v.getHealth()==v.getMaxHealth() && Wounds.mask(v)==0,"Preview damaged or dismembered the target");System.out.println("CUT219_READ_ONLY_PASS target_health_unchanged=true wounds=0");});}
            if(age==295){PreviewConfig.CUT_TRAJECTORY.set(false);PreviewConfig.SPEC.save();System.out.println("CUT219_CLIENT_PASS full_visual_flow=true");mc.stop();stage=6;}
        }
        if(age>2400)throw new AssertionError("Cut preview QA timeout, stage="+stage);
    }
}
