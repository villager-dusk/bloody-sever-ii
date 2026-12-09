package dev.bloodysever.client;

import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;

/** Vanilla humanoids without an Epic Fight patch use their frozen ModelPart pose. */
public final class VanillaLimbArmor extends HumanoidArmorLayer<LivingEntity,HumanoidModel<LivingEntity>,HumanoidModel<LivingEntity>> {
    private final Limb limb;
    @SuppressWarnings({"rawtypes","unchecked"})
    public static VanillaLimbArmor freeze(EntityModel<?> model,Limb limb){
        if(!(model instanceof HumanoidModel<?> humanoid))return null;
        var mc=Minecraft.getInstance();
        var frozen=new HumanoidModel<LivingEntity>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER));
        ((HumanoidModel)humanoid).copyPropertiesTo(frozen);frozen.young=false;
        return new VanillaLimbArmor(new RenderLayerParent<>(){
            public HumanoidModel<LivingEntity> getModel(){return frozen;}
            public ResourceLocation getTextureLocation(LivingEntity e){return new ResourceLocation("minecraft","textures/entity/steve.png");}
        },limb);
    }
    private VanillaLimbArmor(RenderLayerParent<LivingEntity,HumanoidModel<LivingEntity>> parent,Limb limb){
        super(parent,new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),Minecraft.getInstance().getModelManager());
        this.limb=limb;
    }
    private void select(HumanoidModel<?> model){
        model.setAllVisible(false);
        switch(limb){
            case HEAD -> {model.head.visible=true;model.hat.visible=true;}
            case LEFT_ARM -> model.leftArm.visible=true;
            case RIGHT_ARM -> model.rightArm.visible=true;
            case LEFT_LEG -> model.leftLeg.visible=true;
            case RIGHT_LEG -> model.rightLeg.visible=true;
        }
    }
    @Override protected void setPartVisibility(HumanoidModel<LivingEntity> model,EquipmentSlot slot){super.setPartVisibility(model,slot);select(model);}
    @Override protected Model getArmorModelHook(LivingEntity wearer,ItemStack item,EquipmentSlot slot,HumanoidModel<LivingEntity> model){
        var result=super.getArmorModelHook(wearer,item,slot,model);
        if(result instanceof HumanoidModel<?> humanoid)select(humanoid);
        return result;
    }
    public void renderDrop(SeveredLimb drop,LivingEntity wearer,PoseStack stack,MultiBufferSource buffers,int light){
        LimbArmorRenderer.withEquipment(drop,wearer,()->render(stack,buffers,light,wearer,0,0,0,0,0,0));
    }
}
