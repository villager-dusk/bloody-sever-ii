package dev.bloodysever.client;

import java.lang.reflect.Field;
import java.util.*;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import yesman.epicfight.client.mesh.HumanoidMesh;
import yesman.epicfight.client.renderer.patched.layer.WearableItemLayer;

/** Reuse Epic Fight's armor models, textures, dye, trim and glint passes. */
public final class LimbArmorRenderer {
    private static final Field LAYERS=ObfuscationReflectionHelper.findField(LivingEntityRenderer.class,"f_115291_");
    @SuppressWarnings("unchecked")
    public static void withEquipment(SeveredLimb drop,LivingEntity wearer,Runnable render){
        Map<EquipmentSlot,ItemStack> original=new EnumMap<>(EquipmentSlot.class);
        var slots=wearer.getArmorSlots();
        List<ItemStack> list=slots instanceof List<?>?(List<ItemStack>)slots:null;
        try{
            for(EquipmentSlot slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR){
                original.put(slot,wearer.getItemBySlot(slot));
                boolean covered=drop.corpse || (drop.fragment==null?covers(drop.limb,slot):drop.fragment.planes().keySet().stream().anyMatch(l->covers(l,slot)));
                var item=covered?drop.armor.getOrDefault(slot,ItemStack.EMPTY).copy():ItemStack.EMPTY;
                if(list!=null)list.set(slot.getIndex(),item);else wearer.setItemSlot(slot,item);
            }
            render.run();
        }finally{original.forEach((slot,item)->{if(list!=null)list.set(slot.getIndex(),item);else wearer.setItemSlot(slot,item);});}
    }
    public static boolean covers(Limb limb,EquipmentSlot slot){
        return switch(limb){
            case HEAD -> slot==EquipmentSlot.HEAD;
            case LEFT_ARM,RIGHT_ARM -> slot==EquipmentSlot.CHEST;
            case LEFT_LEG,RIGHT_LEG -> slot==EquipmentSlot.LEGS || slot==EquipmentSlot.FEET;
            case TORSO -> true;
        };
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void render(SeveredLimb drop,LivingEntity wearer,HumanoidMesh mesh,PoseStack stack,MultiBufferSource buffers,int light,float partial){
        var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(wearer);
        if(!(renderer instanceof LivingEntityRenderer living))return;
        HumanoidArmorLayer vanilla=null;
        try{for(Object layer:(List<?>)LAYERS.get(living))if(layer instanceof HumanoidArmorLayer armor){vanilla=armor;break;}}
        catch(IllegalAccessException ex){throw new IllegalStateException("Cannot read armor layers",ex);}
        if(vanilla==null)return;
        final var armor=vanilla;
        withEquipment(drop,wearer,()->{
            var layer=new WearableItemLayer(yesman.epicfight.api.asset.SelfAccessor.create(new net.minecraft.resources.ResourceLocation(BloodySever.ID,"corpse_armor"),mesh),false,Minecraft.getInstance().getModelManager());
            layer.renderLayer(Bones.patch(wearer),wearer,armor,stack,buffers,light,drop.frozen,wearer.tickCount+partial,0,0,partial);
        });
    }
}
