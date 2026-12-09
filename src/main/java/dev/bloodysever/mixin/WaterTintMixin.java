package dev.bloodysever.mixin;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=BiomeColors.class,remap=false)
public abstract class WaterTintMixin {
    @Inject(method={"getAverageWaterColor","m_108811_"},at=@At("RETURN"),cancellable=true)
    private static void bloodColor(BlockAndTintGetter level,BlockPos pos,CallbackInfoReturnable<Integer> result){result.setReturnValue(dev.bloodysever.client.BloodWater.tint(level,pos,result.getReturnValue()));}
}
