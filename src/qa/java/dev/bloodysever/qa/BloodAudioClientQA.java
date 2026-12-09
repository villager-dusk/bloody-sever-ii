package dev.bloodysever.qa;

import java.util.HashSet;
import java.util.Set;
import dev.bloodysever.*;
import dev.bloodysever.client.SeverConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class BloodAudioClientQA {
    private static final Set<String> heard=new HashSet<>();
    private static ConfigValues original;
    private static int stage,age;
    private static Button button(Minecraft mc,String key){return mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever."+key)).map(c->(Button)c).findFirst().orElseThrow();}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->System.out.println("AUDIO217_SCREENSHOT "+m.getString()));}
    @SubscribeEvent public static void sound(PlaySoundEvent e){if(Boolean.getBoolean("bloodysever.audioQA") && e.getSound()!=null && e.getSound().getLocation().getNamespace().equals(BloodySever.ID)){heard.add(e.getSound().getLocation().getPath());System.out.println("AUDIO217_CLIENT_SOUND "+e.getSound().getLocation());}}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.audioQA"))return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;age++;
        if(stage==0 && mc.screen!=null && mc.screen.getClass().getSimpleName().contains("Accessibility"))mc.setScreen(new TitleScreen());
        if(stage==0 && age%120==0)System.out.println("AUDIO217_START_SCREEN "+(mc.screen==null?"none":mc.screen.getClass().getSimpleName()));
        if(stage==0 && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            original=ConfigValues.readDefaults();mc.setScreen(new SeverConfigScreen(mc.screen));stage=1;age=0;
        }else if(stage==1){
            if(age==12){for(int i=0;i<7;i++)button(mc,"next").onPress();var toggles=mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever.off")).map(c->(Button)c).toList();toggles.get(toggles.size()-1).onPress();shot(mc,"audio217-toggle.png");}
            if(age==15){button(mc,"next").onPress();var slider=(AbstractSliderButton)mc.screen.children().stream().filter(c->c instanceof AbstractSliderButton).findFirst().orElseThrow();slider.onClick(slider.getX()+4+.37*(slider.getWidth()-8),slider.getY()+10);button(mc,"save").onPress();var saved=ConfigValues.readDefaults().tag();if(!saved.getBoolean("bloodSounds") || Math.abs(saved.getDouble("bloodSoundVolume")-.37)>.001)throw new AssertionError("Audio GUI settings not saved");System.out.println("AUDIO217_GUI_PASS enabled=true volume=0.37");}
            if(age==19)shot(mc,"audio217-volume.png");
            if(age==23){try{original.writeDefaults();}catch(Exception failure){throw new RuntimeException(failure);}mc.options.renderDistance().set(3);mc.options.framerateLimit().set(60);var settings=new LevelSettings("Blood audio QA",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("Audio217-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(217,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=2;age=0;}
        }else if(stage==2 && mc.player!=null && age>60){
            mc.getSingleplayerServer().execute(()->{var l=mc.getSingleplayerServer().overworld();SeverConfig.BLOOD_SOUNDS.set(true);SeverConfig.BLOOD_SOUND_VOLUME.set(.65);SeverConfig.ENTITY_BLOOD.set(false);l.players().get(0).teleportTo(l,3,-60,3,0,20);});stage=3;age=0;
        }else if(stage==3){
            if(age==15 || age==45 || age==75 || age==105){int action=(age-15)/30;mc.getSingleplayerServer().execute(()->{
                var l=mc.getSingleplayerServer().overworld();var block=new BlockPos(3,-61,5);l.setBlockAndUpdate(block,Blocks.STONE.defaultBlockState());var p=Vec3.atLowerCornerOf(block).add(.5,1,.5);var hit=new BlockHitResult(p,Direction.UP,block,false);
                for(var d:l.getEntitiesOfClass(BloodDecal.class,new AABB(p,p).inflate(2)))d.discard();
                if(action==0){var z=EntityType.ZOMBIE.create(l);z.setPos(p.add(0,1,0));z.setNoAi(true);l.addFreshEntity(z);Blood.spray(l,z,p.add(0,1,0),new Vec3(0,1,0),3,.3);}
                else if(action==1)BloodDecal.impact(l,hit,.03F,new Vec3(0,-.3,0),null);
                else if(action==2){SeverConfig.BLOOD_SOUNDS.set(false);BloodDecal.impact(l,hit,.12F,new Vec3(0,-.3,0),null);SeverConfig.BLOOD_SOUNDS.set(true);BloodDecal.impact(l,hit,.02F,new Vec3(0,-.3,0),null);}
                else BloodDecal.impact(l,hit,.006F,new Vec3(0,-.3,0),null);
            });}
            if(age==150){if(!heard.containsAll(Set.of("blood_spray","blood_splatter","blood_pool","blood_drip")))throw new AssertionError("Client did not receive all registered sounds: "+heard);System.out.println("AUDIO217_CLIENT_PASS received="+heard);mc.stop();stage=4;}
        }
        if(age>2400)throw new AssertionError("Audio client QA timeout, stage="+stage);
    }
}
