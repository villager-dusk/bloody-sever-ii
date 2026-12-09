package dev.bloodysever.client;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class CutCamera {
    private static net.minecraft.client.multiplayer.ClientLevel world;private static double born=-100,strength,phase;
    public static void receive(EffectPackets.Impact p){var mc=Minecraft.getInstance();if(mc.level==null || mc.player==null)return;
        if(p.hitStop() && mc.level.getEntity(p.attacker()) instanceof net.minecraft.world.entity.LivingEntity e)HitStop.apply(e,2);
        if(!p.shake())return;world=mc.level;born=world.getGameTime();strength=mc.player.getId()==p.attacker()?1.35:Math.max(0,.55*(1-Math.sqrt(mc.player.distanceToSqr(p.origin()))/6));phase=(p.seed()&255)*.1;
    }
    public static double envelope(double age){return age<0 || age>=6?0:Math.pow(1-age/6,2);}
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles e){var mc=Minecraft.getInstance();if(mc.level==null || world!=mc.level || mc.isPaused())return;
        double age=world.getGameTime()+e.getPartialTick()-born,k=strength*envelope(age);if(k==0)return;
        e.setPitch(e.getPitch()+(float)(k*Math.sin(age*2.8+phase)));e.setYaw(e.getYaw()+(float)(k*.6*Math.sin(age*3.7+phase+1)));e.setRoll(e.getRoll()+(float)(k*.75*Math.sin(age*3.1+phase+2)));
    }
}
