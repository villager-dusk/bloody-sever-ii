package dev.bloodysever;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.*;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Replace the naturally removed dead body with a frozen visual; loot and XP remain vanilla-owned. */
public final class Corpses {
    private record Death(LivingEntityPatch<?> patch,Map<EquipmentSlot,ItemStack> armor,long died){}
    private static final Map<LivingEntity,Death> PENDING=new WeakHashMap<>();
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent event){
        var e=event.getEntity();if(e.level().isClientSide || event.isCanceled() || !SeverConfig.PATCH_CORPSES.get())return;var patch=Bones.patch(e);if(patch==null || patch.getArmature()==null)return;
        Map<EquipmentSlot,ItemStack> armor=new EnumMap<>(EquipmentSlot.class);for(var slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR)armor.put(slot,e.getItemBySlot(slot).copy());
        e.getPersistentData().remove("BloodySeverCorpseCreated");e.getPersistentData().putLong("BloodySeverDeathAt",e.level().getGameTime());PENDING.put(e,new Death(patch,armor,e.level().getGameTime()));
    }
    @SubscribeEvent public static void removed(EntityLeaveLevelEvent event){
        // isAlive() is already false after discard(), even for a healthy despawning mob.
        if(!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof LivingEntity e) || e.getHealth()>0 || !SeverConfig.PATCH_CORPSES.get())return;
        var reason=e.getRemovalReason();if(reason!=Entity.RemovalReason.KILLED && reason!=Entity.RemovalReason.DISCARDED){PENDING.remove(e);return;}
        if(e.getPersistentData().getBoolean("BloodySeverCorpseCreated"))return;
        var death=PENDING.remove(e);if(death==null){var patch=Bones.patch(e);if(patch==null)return;Map<EquipmentSlot,ItemStack> armor=new EnumMap<>(EquipmentSlot.class);for(var slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR)armor.put(slot,e.getItemBySlot(slot).copy());death=new Death(patch,armor,e.getPersistentData().contains("BloodySeverDeathAt")?e.getPersistentData().getLong("BloodySeverDeathAt"):level.getGameTime());}
        var corpse=create(e,death.patch,death.armor,(int)Math.max(0,level.getGameTime()-death.died));
        if(corpse==null)return;e.getPersistentData().putBoolean("BloodySeverCorpseCreated",true);
        level.getServer().execute(()->{if(!level.getServer().isStopped() && corpse.age<SeverConfig.LIMB_LIFETIME.get())level.addFreshEntity(corpse);});
    }
    public static SeveredLimb create(LivingEntity source,LivingEntityPatch<?> patch,Map<EquipmentSlot,ItemStack> armor,int elapsed){
        if(patch==null || patch.getArmature()==null)return null;
        var corpse=new SeveredLimb(BloodySever.LIMB.get(),source.level());corpse.initializeCorpse(source,patch);RigidBody.configure(corpse,patch.getArmature());corpse.age=elapsed;corpse.armor.clear();armor.forEach((slot,item)->corpse.armor.put(slot,item.copy()));return corpse;
    }
    public static void unload(ServerLevel level){PENDING.keySet().removeIf(e->e.level()==level);}
}
