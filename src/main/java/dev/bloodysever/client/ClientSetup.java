package dev.bloodysever.client;

import dev.bloodysever.BloodySever;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent @SuppressWarnings({"unchecked","rawtypes"}) public static void stainLayers(EntityRenderersEvent.AddLayers e){
        for(var type:net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues())try{Object renderer=e.getRenderer((net.minecraft.world.entity.EntityType)type);if(renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer r)r.addLayer(new VanillaStainLayer(r));}catch(ClassCastException ignored){}
        for(var skin:e.getSkins()){var renderer=e.getSkin(skin);if(renderer!=null)renderer.addLayer(new VanillaStainLayer(renderer));}
    }
    @SubscribeEvent public static void overlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event){event.registerAboveAll("blood_splatter",(gui,graphics,partial,width,height)->ScreenBlood.render(graphics,partial,width,height));}
    @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event){
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,()->new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory((minecraft,parent)->new SeverConfigScreen(parent)));
    }
    @SubscribeEvent public static void reload(net.minecraftforge.client.event.RegisterClientReloadListenersEvent e){e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager->{SliceRenderer.clear();StainRenderer.clearCaches();CutSurface.clearCaches();ArmorMeshParts.clear();CutPreviewRenderer.clear();});}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){e.registerEntityRenderer(BloodySever.LIMB.get(),LimbRenderer::new);e.registerEntityRenderer(BloodySever.DROP.get(),BloodRenderer.Droplet::new);e.registerEntityRenderer(BloodySever.DECAL.get(),BloodRenderer.Surface::new);}
}
