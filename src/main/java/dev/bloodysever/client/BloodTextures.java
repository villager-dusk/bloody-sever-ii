package dev.bloodysever.client;

import dev.bloodysever.*;
import net.minecraft.resources.ResourceLocation;

/** Immutable identifiers only. Actual textures remain owned and reloaded by Minecraft. */
final class BloodTextures {
    static final ResourceLocation DROP=id("drop"),POOL=id("pool"),GLOSS=id("gloss"),BULLET=id("bullet_impact");
    private static final ResourceLocation[] SPLATTERS=new ResourceLocation[BloodLooks.SPLATTERS],POOLS=new ResourceLocation[BloodLooks.POOLS];
    static{for(int i=0;i<SPLATTERS.length;i++)SPLATTERS[i]=id("splatter_"+i);for(int i=0;i<POOLS.length;i++)POOLS[i]=id("pool_"+i);}
    private static ResourceLocation id(String name){return new ResourceLocation(BloodySever.ID,"textures/blood/"+name+".png");}
    private static final java.util.Map<ResourceLocation,ResourceLocation> PIXELS = new java.util.HashMap<>();
    static ResourceLocation style(ResourceLocation original) {
        if (!SeverConfig.PIXEL_BLOOD.get()) return original;
        return PIXELS.computeIfAbsent(original, key -> new ResourceLocation(key.getNamespace(),
                key.getPath().replace("/blood/", "/blood/pixel/")));
    }
    static ResourceLocation splatter(int seed){return style(SPLATTERS[BloodLooks.splatter(seed)]);}
    static ResourceLocation pool(int seed){return style(POOLS[BloodLooks.pool(seed)]);}
}
