package dev.bloodysever;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PkmPerformanceQA {
    private static final List<Husk> targets = new ArrayList<>();
    private static final List<Double> frames = new ArrayList<>();
    private static volatile long start, finish;
    private static volatile int kills;
    private static int shots;
    private static int age, setup, attempts;
    private static Vec3 firingLine;
    private static long previous;
    private static final boolean ENABLED = Boolean.getBoolean("bloodysever.pkmPerf");

    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus=false;
        if (mc.player == null || ++age != 1) return;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
    }

    @SubscribeEvent public static void server(TickEvent.LevelTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END
                || !(event.level instanceof net.minecraft.server.level.ServerLevel level)
                || !level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
                || level.players().isEmpty() || finish != 0) return;
        var player=level.players().get(0);
        var op=IGunOperator.fromLivingEntity(player);
        if (++setup == 1) {
            for (var option : ConfigValues.Option.values()) if (option.bool) {
                @SuppressWarnings("unchecked")
                var config=(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<Boolean>)option.config;
                config.set(true);
            }
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,level.getServer());
            level.setDayTime(6000);
            for(var mob:level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,player.getBoundingBox().inflate(28))) mob.discard();
            var base=player.position();
            firingLine=base.add(0,0,3);

            for(int i=0;i<5;i++){
                var husk=EntityType.HUSK.create(level);
                husk.moveTo(base.x+(i+1)*2,base.y,base.z+4,180,0);
                husk.setNoAi(true);
                husk.setNoGravity(true);
                level.addFreshEntity(husk);
                targets.add(husk);
            }
            var gun=GunItemBuilder.create().setId(new ResourceLocation("tacz","pkm"))
                    .setAmmoCount(100).setAmmoInBarrel(true).setFireMode(FireMode.AUTO).build();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,gun);
            op.draw(player::getMainHandItem);
        }
        if(setup<100) return;
        var target=targets.stream().filter(Husk::isAlive).findFirst().orElse(null);

        if(target==null || ++attempts>400){
            finish=System.nanoTime()+3_000_000_000L;
            return;
        }
        if(target.position().distanceToSqr(firingLine)>.01) target.teleportTo(firingLine.x,firingLine.y,firingLine.z);
        Vec3 aim=target.position().add(0,1.65,0).subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z));
        float pitch=(float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance()));
        player.setYRot(yaw); player.setXRot(pitch);
        var result=op.shoot(()->pitch,()->yaw);
        if(result.name().equals("SUCCESS")){
            shots++;
            if(start==0) start=System.nanoTime();
        }
        if(attempts%40==1) System.out.println("PKM_QA shoot="+result+" kills="+kills+" targetHealth="+target.getHealth()+" eye="+player.getEyePosition()+" aim="+target.position());
    }

    @SubscribeEvent public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if(!ENABLED || event.getEntity().level().isClientSide || !targets.contains(event.getEntity())) return;
        if(BulletImpacts.isBullet(event.getSource().getDirectEntity())){
            kills++;
            if(kills==5) finish=System.nanoTime()+3_000_000_000L;
        }
        System.out.println("PKM_DEATH source="+event.getSource().getMsgId()+" kills="+kills+" shots="+shots);
    }

    @SubscribeEvent public static void frame(RenderLevelStageEvent event){
        if (!ENABLED || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        long now=System.nanoTime();
        if(start!=0 && previous!=0 && now>start && (finish==0 || previous<finish))
            frames.add((now-previous)/1E6);
        previous=now;
        if(finish==0 || now<finish) return;
        System.out.printf(Locale.ROOT,"PKM_RESULT kills=%d shots=%d frames=%d avg=%.2f min=%.2f max_ms=%.3f%n",
                kills,shots,frames.size(),1000/frames.stream().mapToDouble(x->x).average().orElse(Double.POSITIVE_INFINITY),
                1000/frames.stream().mapToDouble(x->x).max().orElse(Double.POSITIVE_INFINITY),
                frames.stream().mapToDouble(x->x).max().orElse(0));
        var mc=Minecraft.getInstance();
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,"pkm-performance.png",mc.getMainRenderTarget(),m->mc.execute(mc::stop));
        finish=Long.MAX_VALUE;
    }
}
