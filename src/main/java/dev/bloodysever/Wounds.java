package dev.bloodysever;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public final class Wounds {
    public static final String KEY="BloodySever";
    public static CompoundTag data(LivingEntity e) {
        if(!e.getPersistentData().contains(KEY)) e.getPersistentData().put(KEY,new CompoundTag());
        return e.getPersistentData().getCompound(KEY);
    }
    public static int mask(LivingEntity e) { return data(e).getInt("Missing"); }
    public static long until(LivingEntity e,Limb l) { return data(e).getLong(l.name()); }
    public static boolean add(LivingEntity e,Limb l) {
        if((mask(e)&l.bit())!=0) return false;
        var d=data(e); d.putInt("Missing",mask(e)|l.bit());
        d.putLong(l.name(),e.level().getGameTime()+SeverConfig.BLEED_TICKS.get());
        return true;
    }
    public static void clear(LivingEntity e) { e.getPersistentData().remove(KEY);e.refreshDimensions(); }
}
