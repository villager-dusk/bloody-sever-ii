package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class ClientState {
    private static final Map<UUID,Network.State> PENDING=new LinkedHashMap<>();
    private static void apply(LivingEntity v,Network.State s){Wounds.data(v).putInt("Missing",s.mask());Wounds.data(v).put("Slices",s.slices().copy());Wounds.data(v).remove("VisualDrop");v.refreshDimensions();}
    public static void receive(Network.State s){
        var level=Minecraft.getInstance().level;if(level==null)return;
        var e=level.getEntity(s.id());
        if(e instanceof LivingEntity v && v.getUUID().equals(s.uuid()))apply(v,s);
        else {if(PENDING.size()>2048)PENDING.clear();PENDING.put(s.uuid(),s);}
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent e){if(e.getLevel().isClientSide && e.getEntity() instanceof LivingEntity v){var state=PENDING.remove(v.getUUID());if(state!=null)apply(v,state);}}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){PENDING.clear();}
}
