package dev.bloodysever;
import java.util.*;
import net.minecraft.world.entity.LivingEntity;
import yesman.epicfight.api.animation.types.DynamicAnimation;
/** Tick based expiry: querying play speed from rendering cannot consume or extend the stop. */
public final class HitStop {
    private record Stop(long until,DynamicAnimation animation){}
    private static final Map<LivingEntity,Stop> STOPS=Collections.synchronizedMap(new WeakHashMap<>());
    public static void apply(LivingEntity entity,int ticks){
        if(entity==null)return;var patch=Bones.patch(entity);if(patch==null)return;var player=patch.getAnimator().getPlayerFor(null);if(player==null)return;
        var now=entity.level().getGameTime();var old=STOPS.get(entity);if(old!=null && old.until>now)return;
        STOPS.put(entity,new Stop(now+Math.max(1,Math.min(4,ticks)),player.getAnimation().get().getRealAnimation().get()));
    }
    public static float factor(LivingEntity entity,yesman.epicfight.api.asset.AssetAccessor<? extends DynamicAnimation> animation){var s=STOPS.get(entity);if(s==null)return 1;
        if(entity.level().getGameTime()>=s.until || s.animation!=animation.get().getRealAnimation().get()){STOPS.remove(entity);return 1;}return .08F;
    }
}
