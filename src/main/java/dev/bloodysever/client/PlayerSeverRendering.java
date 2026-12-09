package dev.bloodysever.client;

import dev.bloodysever.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.client.forgeevent.RenderEpicFightPlayerEvent;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PlayerSeverRendering {
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void renderMissingParts(RenderEpicFightPlayerEvent event){
        // Mining/non-battle mode can otherwise bypass SkinnedMesh entirely.
        // Keep the player's existing mode, but render missing anatomy through
        // the same skinned mesh path as wounded mobs.
        if(Wounds.mask(event.getPlayerPatch().getOriginal())!=0)event.setShouldRender(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void vanillaHand(net.minecraftforge.client.event.RenderHandEvent event){
        var player=net.minecraft.client.Minecraft.getInstance().player;if(player==null)return;
        boolean right=player.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
        if(event.getHand()==net.minecraft.world.InteractionHand.OFF_HAND)right=!right;
        if((Wounds.mask(player)&(right?Limb.RIGHT_ARM.bit():Limb.LEFT_ARM.bit()))!=0)event.setCanceled(true);
    }
}
