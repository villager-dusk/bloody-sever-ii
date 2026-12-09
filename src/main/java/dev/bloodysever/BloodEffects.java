package dev.bloodysever;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import dev.bloodysever.BloodDrop;

/** Effects are driven by server blood, never by a client-provided hit packet. */
public final class BloodEffects {
    public static final int WATER_LIFETIME=600;
    private static final Map<ServerPlayer,Long> SCREEN_COOLDOWN=new WeakHashMap<>();
    private static final Map<ServerLevel,LinkedHashMap<BlockPos,Water>> WATER=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<BlockPos,Long>> SENT=new WeakHashMap<>();
    private static final Map<ServerLevel,Set<BlockPos>> DIRTY=new WeakHashMap<>();
    public record Water(BlockPos origin,long started,long updated,int color,float amount){}
    public static double exposure(Vec3 blood,Vec3 direction,Vec3 eye){
        Vec3 delta=eye.subtract(blood);double distance=delta.length();if(distance>4.5)return 0;
        double alignment=distance<.1?1:direction.normalize().dot(delta.scale(1/distance));
        return Math.max(0,(1-distance/4.5)*(.3+.7*Math.max(0,alignment)));
    }
    public static boolean visible(ServerLevel level,Vec3 blood,ServerPlayer player){
        return level.clip(new ClipContext(blood,player.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player)).getType()==HitResult.Type.MISS;
    }
    public static void spray(ServerLevel level,Vec3 pos,Vec3 direction,int count,double speed,int color){
        if(!SeverConfig.SCREEN_BLOOD.get())return;long now=level.getGameTime();
        for(var player:level.players()){
            if(player.isSpectator() || SCREEN_COOLDOWN.getOrDefault(player,-100L)>now-4)continue;
            double strength=exposure(pos,direction,player.getEyePosition())*Math.min(1.0,.25+count*.06+speed*.3);
            if(strength<.04 || !visible(level,pos,player))continue;
            SCREEN_COOLDOWN.put(player,now);Network.effect(player,new EffectPackets.Splatter(pos,(float)strength,color,level.random.nextLong()));
        }
    }
    public static void waterTick(BloodDrop blood){
        if(!(blood.level() instanceof ServerLevel level) || !SeverConfig.WATER_BLOOD.get() || blood.getPersistentData().getBoolean("BloodySeverWater"))return;
        BlockPos pos=blood.blockPosition();if(!level.getFluidState(pos).is(FluidTags.WATER))return;
        dissolve(blood,pos);
    }
    static void dissolve(BloodDrop blood,BlockPos pos){
        blood.getPersistentData().putBoolean("BloodySeverWater",true);
        touch((ServerLevel)blood.level(),pos,(blood.red<<16)|(blood.green<<8)|blood.blue,
                Math.min(2,blood.volume/.02F));
    }
    public static void touch(ServerLevel level,BlockPos pos,int color,float amount){
        if(!SeverConfig.WATER_BLOOD.get() || !level.getFluidState(pos).is(FluidTags.WATER))return;
        var map=WATER.computeIfAbsent(level,k->new LinkedHashMap<>());long now=level.getGameTime();map.values().removeIf(w->now-w.updated>=WATER_LIFETIME);
        BlockPos key=new BlockPos(Math.floorDiv(pos.getX(),2)*2,Math.floorDiv(pos.getY(),2)*2,Math.floorDiv(pos.getZ(),2)*2);var old=map.get(key);
        var next=new Water(old==null?pos.immutable():old.origin,old==null?now:old.started,now,color,Math.min(1,(old==null?0:old.amount)+amount*.12F));map.put(key,next);
        while(map.size()>128)map.remove(map.keySet().iterator().next());
        var sent=SENT.computeIfAbsent(level,k->new HashMap<>());sent.keySet().retainAll(map.keySet());
        var dirty=DIRTY.computeIfAbsent(level,k->new HashSet<>());dirty.retainAll(map.keySet());dirty.add(key);
        if(now-sent.getOrDefault(key,-100L)>=10){send(level,next);sent.put(key,now);dirty.remove(key);}
    }
    private static EffectPackets.WaterCloud packet(ServerLevel level,Water water){return new EffectPackets.WaterCloud(water.origin,(int)Math.max(0,level.getGameTime()-water.started),(int)Math.max(0,WATER_LIFETIME-(level.getGameTime()-water.updated)),water.color,water.amount);}
    private static void send(ServerLevel level,Water water){for(var p:level.players())if(p.distanceToSqr(Vec3.atCenterOf(water.origin))<64*64)Network.effect(p,packet(level,water));}
    public static void sync(ServerPlayer player){var map=WATER.get(player.serverLevel());if(map==null)return;for(var water:map.values())if(player.serverLevel().getGameTime()-water.updated<WATER_LIFETIME && player.distanceToSqr(Vec3.atCenterOf(water.origin))<64*64)Network.effect(player,packet(player.serverLevel(),water));}
    public static void tick(ServerLevel level){
        var map=WATER.get(level);if(map==null || level.getGameTime()%10!=0)return;long now=level.getGameTime();var sent=SENT.computeIfAbsent(level,k->new HashMap<>());
        map.values().removeIf(w->now-w.updated>=WATER_LIFETIME);sent.keySet().retainAll(map.keySet());
        var dirty=DIRTY.computeIfAbsent(level,k->new HashSet<>());dirty.retainAll(map.keySet());
        for(var entry:map.entrySet())if(dirty.contains(entry.getKey()) && now-sent.getOrDefault(entry.getKey(),-100L)>=10){send(level,entry.getValue());sent.put(entry.getKey(),now);dirty.remove(entry.getKey());}
    }
    public static void unload(ServerLevel level){WATER.remove(level);SENT.remove(level);DIRTY.remove(level);SCREEN_COOLDOWN.keySet().removeIf(p->p.level()==level);}
    public static int clouds(ServerLevel level){var map=WATER.get(level);return map==null?0:map.size();}
}
