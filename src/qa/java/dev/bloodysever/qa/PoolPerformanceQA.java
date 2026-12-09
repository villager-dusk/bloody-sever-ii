package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Identical dense pool scene before/after; all other new effects are off. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PoolPerformanceQA {
    static int stage,age;static volatile boolean ready;static long start,last;static boolean finished;
    static final List<Double> frames=new ArrayList<>();
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.poolPerfQA"))return;
        var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen!=null && mc.getOverlay()==null){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(120);mc.options.enableVsync().set(false);
            var settings=new LevelSettings("Pool performance",GameType.CREATIVE,false,net.minecraft.world.Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("PoolPerf-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>50){
            mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->{
                var server=mc.getSingleplayerServer();var level=server.overworld();level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);SeverConfig.detailOptions().forEach(v->v.set(false));SeverConfig.POOL_FUSION.set(true);
                for(int x=-3;x<=9;x++)for(int z=-3;z<=10;z++)level.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
                int count=Integer.getInteger("bloodysever.poolCount",256),side=(int)Math.ceil(Math.sqrt(count));
                for(int i=0;i<count;i++){int x=i%side,z=i/side;
                    Vec3 point=new Vec3(.1+x*.28,-60,.1+z*.28);var support=BlockPos.containing(point.add(0,-.1,0));
                    BloodDecal.impact(level,new BlockHitResult(point,Direction.UP,support,false),.35F,.2,null);
                }
                level.players().get(0).teleportTo(level,2.3,-57,-3,0,38);ready=true;
            });stage=2;age=0;
        }else if(stage==2 && mc.player!=null){
            mc.player.setPos(2.3,-57,-3);mc.player.xo=2.3;mc.player.yo=-57;mc.player.zo=-3;mc.player.setYRot(0);mc.player.yRotO=0;mc.player.setXRot(38);mc.player.xRotO=38;mc.player.setDeltaMovement(Vec3.ZERO);
            if(finished && age>10)mc.stop();
        }
    }
    @SubscribeEvent public static void frame(RenderLevelStageEvent event){
        if(!Boolean.getBoolean("bloodysever.poolPerfQA") || !ready || finished || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        long now=System.nanoTime();if(start==0){start=last=now;return;}
        if(dev.bloodysever.client.BloodPoolMesh.buildsThisFrame()>2 || dev.bloodysever.client.BloodPoolMesh.cachedTiles()>512)throw new AssertionError("Pool work budget exceeded");
        double ms=(now-last)/1E6;last=now;frames.add(ms);
        if(frames.size()<=3)System.out.println("POOL_PERF_FRAME label="+System.getProperty("bloodysever.poolLabel")+" ms="+ms);
        if(now-start<20_000_000_000L)return;
        var sorted=new ArrayList<>(frames);Collections.sort(sorted);double seconds=(now-start)/1E9;
        System.out.printf(Locale.ROOT,"POOL_PERF_RESULT label=%s patches=%d frames=%d seconds=%.3f fps=%.2f p50_ms=%.3f p95_ms=%.3f p99_ms=%.3f max_ms=%.3f over50=%d%n",System.getProperty("bloodysever.poolLabel"),Integer.getInteger("bloodysever.poolCount",256),frames.size(),seconds,frames.size()/seconds,percentile(sorted,.5),percentile(sorted,.95),percentile(sorted,.99),sorted.get(sorted.size()-1),frames.stream().filter(v->v>50).count());
        var mc=Minecraft.getInstance();net.minecraft.client.Screenshot.grab(mc.gameDirectory,"pool-"+System.getProperty("bloodysever.poolLabel")+".png",mc.getMainRenderTarget(),m->{});finished=true;age=0;
        if(dev.bloodysever.client.BloodPoolMesh.verticesThisFrame()<100)throw new AssertionError("Fused pool was not rendered");
        System.out.println("POOL_CACHE_PASS tiles="+dev.bloodysever.client.BloodPoolMesh.cachedTiles()+" builds="+dev.bloodysever.client.BloodPoolMesh.totalBuilds()+" vertices="+dev.bloodysever.client.BloodPoolMesh.verticesThisFrame()+" max_job_ms="+dev.bloodysever.client.BloodPoolMesh.maxBuildNanos()/1E6);
        PoolSurfaceChecks.run(mc);
    }
    static double percentile(List<Double> sorted,double fraction){return sorted.get(Math.min(sorted.size()-1,(int)Math.ceil(fraction*sorted.size())-1));}
}
