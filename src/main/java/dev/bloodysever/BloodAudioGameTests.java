package dev.bloodysever;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class BloodAudioGameTests {
    public static final class Capture implements AutoCloseable {
        final List<String> sounds = new ArrayList<>();
        Capture() { MinecraftForge.EVENT_BUS.register(this); }
        @SubscribeEvent public void sound(PlayLevelSoundEvent.AtPosition event) {
            var id = event.getSound().value().getLocation();
            if (id.getNamespace().equals(BloodySever.ID)) sounds.add(id.getPath());
        }
        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    @GameTest(template="empty",batch="blood_audio",timeoutTicks=20)
    public static void spatialBudgetBoundsDenseAndDistantBlood(GameTestHelper h) {
        var budget = new BloodAudio.Budget();
        var point = new Vec3(-.1, 1, -.1);
        h.assertTrue(budget.acquire(100, point, false), "First impact rejected");
        for (int i=0;i<1000;i++) h.assertTrue(!budget.acquire(100, point, false), "Dense drops bypassed cell cooldown");
        h.assertTrue(!budget.acquire(105,point,false) && budget.acquire(106,point,false), "Impact cooldown boundary wrong");
        h.assertTrue(budget.acquire(106,point,true), "Spray incorrectly shares the impact channel");
        h.assertTrue(!budget.acquire(119,point,true) && budget.acquire(120,point,true), "Spray cooldown boundary wrong");
        int admitted=0;
        for(int i=0;i<1000;i++) if(budget.acquire(200,new Vec3(i*8,4,4),false))admitted++;
        h.assertTrue(admitted==12,"World voice cap did not bound a dense tick");
        for(int i=0;i<4000;i++) budget.acquire(300+i,new Vec3(i*8,8,8),false);
        h.assertTrue(budget.size()<=2048,"Spatial cooldown map grows without bound");
        h.succeed();
    }

    @GameTest(template="empty",batch="blood_audio",timeoutTicks=20)
    public static void disabledAndMutedBloodEmitNoSoundAndValidateSettings(GameTestHelper h) {
        var previous=ConfigValues.current();
        try(var capture=new Capture()) {
            h.assertTrue(!SeverConfig.BLOOD_SOUNDS.getDefault(),"Blood audio should default off");
            SeverConfig.BLOOD_SOUNDS.set(false);
            BloodAudio.spray(h.getLevel(),Vec3.ZERO,8,.4);
            BloodAudio.impact(h.getLevel(),Vec3.ZERO,.03F,.3,false);
            SeverConfig.BLOOD_SOUNDS.set(true);SeverConfig.BLOOD_SOUND_VOLUME.set(0.0);
            BloodAudio.spray(h.getLevel(),Vec3.ZERO,8,.4);
            h.assertTrue(capture.sounds.isEmpty(),"Disabled or muted sounds were emitted");
            var tag=previous.tag();tag.putDouble("bloodSoundVolume",1.1);
            h.assertTrue(ConfigValues.parse(tag)==null,"Out-of-range blood volume accepted");
            tag.putDouble("bloodSoundVolume",Double.NaN);
            h.assertTrue(ConfigValues.parse(tag)==null,"NaN blood volume accepted");
            tag.putDouble("bloodSoundVolume",.37);tag.putBoolean("bloodSounds",true);
            var parsed=ConfigValues.parse(tag);h.assertTrue(parsed!=null,"Valid audio settings rejected");
            parsed.applyRuntime();h.assertTrue(SeverConfig.BLOOD_SOUNDS.get() && SeverConfig.BLOOD_SOUND_VOLUME.get()==.37,"Settings not applied");
            h.succeed();
        } finally { previous.applyRuntime();BloodAudio.unload(h.getLevel()); }
    }

    @GameTest(template="empty",batch="blood_audio",timeoutTicks=20)
    public static void realSprayAndSurfaceImpactsSelectAllFourSounds(GameTestHelper h) {
        var previous=ConfigValues.current();var level=h.getLevel();
        try(var capture=new Capture()) {
            SeverConfig.BLOOD_SOUNDS.set(true);SeverConfig.BLOOD_SOUND_VOLUME.set(.65);
            SeverConfig.MAX_BLOOD.set(480);SeverConfig.MAX_DECALS.set(600);
            var block=h.absolutePos(new BlockPos(3,2,3));level.setBlockAndUpdate(block,Blocks.STONE.defaultBlockState());
            var point=Vec3.atLowerCornerOf(block).add(.5,1,.5);
            var hit=new BlockHitResult(point,Direction.UP,block,false);
            var owner=h.spawn(EntityType.ZOMBIE,1,2,1);owner.setNoAi(true);
            BloodAudio.unload(level);Blood.spray(level,owner,point.add(0,2,0),new Vec3(0,1,0),2,.3);
            BloodAudio.unload(level);var dry=BloodDecal.impact(level,hit,.03F,new Vec3(0,-.3,0),owner);dry.discard();
            BloodAudio.unload(level);var drip=BloodDecal.impact(level,hit,.006F,new Vec3(0,-.3,0),owner);drip.discard();
            SeverConfig.BLOOD_SOUNDS.set(false);var pool=BloodDecal.impact(level,hit,.12F,new Vec3(0,-.3,0),owner);
            SeverConfig.BLOOD_SOUNDS.set(true);BloodAudio.unload(level);
            var merged=BloodDecal.impact(level,hit,.02F,new Vec3(0,-.3,0),owner);
            h.assertTrue(merged==pool,"Pool test failed to use a real merged decal");
            h.assertTrue(capture.sounds.equals(List.of("blood_spray","blood_splatter","blood_drip","blood_pool")),"Missing or duplicate blood sounds: "+capture.sounds);
            // A thousand droplets at one location cannot create a thousand voices.
            for(int i=0;i<1000;i++)BloodAudio.impact(level,point,.02F,.3,true);
            h.assertTrue(capture.sounds.size()==4,"Repeated pool impacts were not coalesced");
            h.succeed();
        } finally { previous.applyRuntime();BloodAudio.unload(level); }
    }

    @GameTest(template="empty",batch="blood_audio",timeoutTicks=20)
    public static void actualDropletCollisionPlaysOnceButFootprintMarksAreSilent(GameTestHelper h) {
        var previous=ConfigValues.current();var level=h.getLevel();
        try(var capture=new Capture()) {
            SeverConfig.BLOOD_SOUNDS.set(true);SeverConfig.BLOOD_SOUND_VOLUME.set(.65);
            SeverConfig.ENTITY_BLOOD.set(false);SeverConfig.MAX_DECALS.set(600);
            var block=h.absolutePos(new BlockPos(3,2,3));level.setBlockAndUpdate(block,Blocks.STONE.defaultBlockState());
            var point=Vec3.atLowerCornerOf(block).add(.5,1,.5);
            var hit=new BlockHitResult(point,Direction.UP,block,false);
            BloodAudio.unload(level);
            BloodDecal.mark(level,hit,.006F,new Vec3(1,0,0),1);
            h.assertTrue(capture.sounds.isEmpty(),"Drawing a footprint incorrectly played a blood impact");
            var drop=new BloodDrop(BloodySever.DROP.get(),level);drop.volume=.03F;
            drop.setPos(point.add(0,.2,0));drop.setDeltaMovement(0,-.4,0);drop.tick();
            h.assertTrue(drop.isRemoved(),"Droplet did not hit the stone");
            h.assertTrue(capture.sounds.equals(List.of("blood_splatter")),"Collision sound missing or repeated: "+capture.sounds);
            h.succeed();
        } finally {previous.applyRuntime();BloodAudio.unload(level);}
    }
}
