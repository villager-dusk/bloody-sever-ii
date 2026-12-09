package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Repeatable mixed render workload. No production budgets or options are reduced. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class AllPerformanceQA {
    static boolean parity;static int stage,age;static volatile boolean ready;static boolean finished;
    static long start,last;static final List<Double> frames=new ArrayList<>();
    @SubscribeEvent public static void stabilize(TickEvent.LevelTickEvent e){
        if(!Boolean.getBoolean("bloodysever.allPerfQA") || !ready || e.phase!=TickEvent.Phase.END || !(e.level instanceof net.minecraft.server.level.ServerLevel l))return;
        for(var entity:l.getAllEntities()){
            if(entity instanceof BloodDrop drop)drop.discard();
            else if(entity instanceof BloodDecal decal)decal.age=121;
            else if(entity instanceof SeveredLimb body){body.age=1401;body.restTicks=100;body.setDeltaMovement(Vec3.ZERO);body.angularVelocity=Vec3.ZERO;body.setNoGravity(true);}
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.allPerfQA"))return;
        var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen!=null && mc.getOverlay()==null){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(260);mc.options.enableVsync().set(false);
            var settings=new LevelSettings("Mixed performance",GameType.CREATIVE,false,net.minecraft.world.Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("MixedPerf-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>50){
            mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->{
                var server=mc.getSingleplayerServer();var l=server.overworld();l.setDayTime(6000);l.random.setSeed(230);l.players().get(0).teleportTo(l,1,-56.5,-5,0,28);l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
                var all=new ArrayList<Entity>();l.getAllEntities().forEach(all::add);for(var entity:all)if(!(entity instanceof net.minecraft.world.entity.player.Player))entity.discard();
                // Creative peaceful avoids the fixture mobs moving or attacking; husks get persistence/NoAI.
                server.setDifficulty(net.minecraft.world.Difficulty.NORMAL,true);
                SeverConfig.detailOptions().forEach(v->v.set(true));SeverConfig.ROUGH_CUTS.set(true);SeverConfig.PROGRESSIVE_CUTS.set(true);SeverConfig.WEAPON_CUTS.set(true);SeverConfig.ENTITY_BLOOD.set(true);SeverConfig.MAX_DECALS.set(600);SeverConfig.MAX_BLOOD.set(480);SeverConfig.BLOOD_SOUNDS.set(true);SeverConfig.DAMAGE.set(0.0);
                for(int x=-8;x<=12;x++)for(int z=-3;z<=14;z++)l.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
                for(int x=-6;x<=9;x++)for(int y=-60;y<=-57;y++)l.setBlockAndUpdate(new BlockPos(x,y,9),Blocks.STONE_BRICKS.defaultBlockState());
                for(int i=0;i<240;i++){double x=-4+(i%20)*.42,z=.2+(i/20)*.5;var point=new Vec3(x,-60,z);BloodDecal.impact(l,new BlockHitResult(point,Direction.UP,BlockPos.containing(point.add(0,-.1,0)),false),.22F,.2,null);}
                for(int i=0;i<96;i++){var point=new Vec3(-5+(i%24)*.5,-59.8+(i/24)*.65,9);BloodDecal.impact(l,new BlockHitResult(point,Direction.NORTH,BlockPos.containing(point.add(0,0,.1)),false),.13F,.2,null);}
                for(int i=0;i<12;i++){
                    var mob=EntityType.HUSK.create(l);mob.setPos(-4+(i%6)*1.4,-60,2+(i/6)*3);mob.setNoAi(true);mob.setNoGravity(true);mob.setSilent(true);mob.setPersistenceRequired();l.addFreshEntity(mob);
                    for(int j=0;j<4;j++)BloodStains.add(mob,mob.position().add(0,1.2+j*.1,-.13),new Vec3(0,0,-1));
                    BloodStains.wound(mob,l.players().get(0),Limb.TORSO,mob.position().add(0,1.25,0),new Vec3(.2,1,0));
                    var cut=WeaponTrajectory.at(mob,Limb.HEAD,mob.position().add(0,1.7,0),new Vec3(.1,1,.15),.5);SeverEvents.sever(mob,Limb.HEAD,null,cut);
                }
                for(int x=5;x<=10;x++)for(int z=1;z<=6;z++)for(int y=-60;y<=-58;y++)l.setBlockAndUpdate(new BlockPos(x,y,z),x==5 || x==10 || z==1 || z==6?Blocks.GLASS.defaultBlockState():Blocks.WATER.defaultBlockState());
                for(int x=6;x<=8;x+=2)for(int z=2;z<=4;z+=2)BloodEffects.touch(l,new BlockPos(x,-59,z),0xA50916,2);
                var player=l.players().get(0);player.getAbilities().flying=true;player.onUpdateAbilities();player.setNoGravity(true);player.teleportTo(l,1,-56.5,-5,0,28);ready=true;
            });stage=2;age=0;
        }else if(stage==2 && mc.player!=null){
            for(var entity:mc.level.entitiesForRendering())if(entity instanceof BloodDecal decal)decal.age=121;
            mc.player.setPos(1,-56.5,-5);mc.player.xo=1;mc.player.yo=-56.5;mc.player.zo=-5;mc.player.setYRot(0);mc.player.yRotO=0;mc.player.setXRot(28);mc.player.xRotO=28;mc.player.setDeltaMovement(Vec3.ZERO);
            if(finished)mc.stop();
        }
    }
    @SubscribeEvent public static void frame(RenderLevelStageEvent e){
        if(!Boolean.getBoolean("bloodysever.allPerfQA") || !ready || finished || stage!=2 || age<80 || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        long now=System.nanoTime();if(start==0){
            var counts=new java.util.TreeMap<String,Integer>();for(var entity:Minecraft.getInstance().level.entitiesForRendering())counts.merge(entity.getType().toString(),1,Integer::sum);System.out.println("MIXED_PERF_COUNTS "+counts);
            start=last=now;return;}frames.add((now-last)/1E6);last=now;
        if(now-start<20_000_000_000L)return;
        var sorted=new ArrayList<>(frames);Collections.sort(sorted);double seconds=(now-start)/1E9;
        System.out.printf(Locale.ROOT,"MIXED_PERF_RESULT label=%s frames=%d seconds=%.3f fps=%.2f p50_ms=%.3f p95_ms=%.3f p99_ms=%.3f max_ms=%.3f%n",System.getProperty("bloodysever.perfLabel"),frames.size(),seconds,frames.size()/seconds,PoolPerformanceQA.percentile(sorted,.5),PoolPerformanceQA.percentile(sorted,.95),PoolPerformanceQA.percentile(sorted,.99),sorted.get(sorted.size()-1));
        var mc=Minecraft.getInstance();net.minecraft.client.Screenshot.grab(mc.gameDirectory,"mixed-"+System.getProperty("bloodysever.perfLabel")+".png",mc.getMainRenderTarget(),m->{});if(System.getProperty("bloodysever.perfLabel","").startsWith("optimized"))RenderParityChecks.run(mc);finished=true;
    }
}
