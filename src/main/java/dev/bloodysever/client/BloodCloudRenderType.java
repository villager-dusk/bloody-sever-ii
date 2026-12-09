package dev.bloodysever.client;

import com.mojang.blaze3d.vertex.*;
import dev.bloodysever.BloodySever;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;

/** Transparent cloud layers must not hide subsequent layers with their depth writes. */
final class BloodCloudRenderType extends RenderType {
    private BloodCloudRenderType(){super("blood_cloud",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,true,()->{},()->{});}
    static final RenderType TYPE=create("blood_cloud",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,16384,false,true,
        CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
        .setTextureState(new TextureStateShard(new ResourceLocation(BloodySever.ID,"textures/blood/pool.png"),false,false))
        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
        .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE)
        .setOutputState(PARTICLES_TARGET).createCompositeState(false));
}
