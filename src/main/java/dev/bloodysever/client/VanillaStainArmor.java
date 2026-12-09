package dev.bloodysever.client;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ArmorItem;
/** Capture the worn armor surface too, so a chestplate cannot cover the player's decal. */
final class VanillaStainArmor extends HumanoidArmorLayer<LivingEntity,HumanoidModel<LivingEntity>,HumanoidModel<LivingEntity>> {
    private final HumanoidModel<LivingEntity> inner,outer;
    @SuppressWarnings({"rawtypes","unchecked"}) VanillaStainArmor(RenderLayerParent parent){this(parent,new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)));}
    private VanillaStainArmor(RenderLayerParent<LivingEntity,HumanoidModel<LivingEntity>> parent,HumanoidModel<LivingEntity> inner,HumanoidModel<LivingEntity> outer){super(parent,inner,outer,Minecraft.getInstance().getModelManager());this.inner=inner;this.outer=outer;}
    void capture(LivingEntity entity,PoseStack stack,VertexConsumer consumer,int light){
        for(var slot:new EquipmentSlot[]{EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.HEAD}){var item=entity.getItemBySlot(slot);if(!(item.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot()!=slot)continue;
            var model=slot==EquipmentSlot.LEGS?inner:outer;getParentModel().copyPropertiesTo(model);setPartVisibility(model,slot);var actual=getArmorModelHook(entity,item,slot,model);actual.renderToBuffer(stack,consumer,light,OverlayTexture.NO_OVERLAY,1,1,1,1);
        }
    }
}
