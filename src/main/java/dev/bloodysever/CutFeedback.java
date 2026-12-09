package dev.bloodysever;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
/** Called once only after a real material split, for both live bodies and corpses. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=BloodySever.ID)
public final class CutFeedback {
    public static void melee(ServerLevel level, Vec3 point, net.minecraft.world.entity.player.Player attacker,
                             LivingEntity victim, float damage) {
        var item = attacker.getMainHandItem().getItem();
        boolean heavy = item instanceof net.minecraft.world.item.AxeItem || damage >= 9;
        if (SeverConfig.CUT_SOUND.get()) {
            var sound = heavy ? net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG
                    : yesman.epicfight.gameasset.EpicFightSounds.BLADE_HIT.get();
            level.playSound(null,point.x,point.y,point.z,sound,SoundSource.PLAYERS,.55F,heavy?.72F:1.25F);
        }
        Vec3 sweep = attacker.getLookAngle().cross(new Vec3(0,1,0)).normalize();
        if (sweep.lengthSqr() > .5) Blood.spray(level,victim,point,sweep,heavy?3:2,heavy?.31:.19);
        if (heavy && attacker instanceof net.minecraft.server.level.ServerPlayer player) {
            Network.effect(player,new EffectPackets.Impact(point,attacker.getId(),SeverConfig.CUT_SHAKE.get(),
                    SeverConfig.CUT_HITSTOP.get(),level.random.nextLong()));
        }
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void shield(net.minecraftforge.event.entity.living.ShieldBlockEvent event) {
        var victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || event.getBlockedDamage() <= 0) return;
        Vec3 p = victim.getEyePosition().add(victim.getLookAngle().scale(.5)).add(0,-.35,0);
        if (SeverConfig.CUT_SOUND.get()) level.playSound(null,p.x,p.y,p.z,
                net.minecraft.sounds.SoundEvents.ANVIL_LAND,SoundSource.PLAYERS,.22F,1.55F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,p.x,p.y,p.z,5,.09,.09,.09,.12);
    }

    static void gunHit(ServerLevel level, Vec3 point, LivingEntity victim) {
        if (!SeverConfig.CUT_SOUND.get()) return;
        level.playSound(null,point.x,point.y,point.z,net.minecraft.sounds.SoundEvents.ARROW_HIT,
                SoundSource.PLAYERS,.35F,1.32F);
        var data = Wounds.data(victim);
        long now = level.getGameTime();
        if (data.contains("GunFeedback") && now - data.getLong("GunFeedback") < 5) return;
        data.putLong("GunFeedback",now);
        level.playSound(null,point.x,point.y,point.z,net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS,.45F,.63F);
    }

    public static void success(ServerLevel level,Vec3 point,LivingEntity attacker,LivingEntity victim){
        if(victim!=null)BloodStains.add(victim,point,attacker==null?new Vec3(0,0,1):attacker.getEyePosition().subtract(point).normalize());
        if(SeverConfig.CUT_SOUND.get()){
            level.playSound(null,point.x,point.y,point.z,yesman.epicfight.gameasset.EpicFightSounds.BLADE_HIT.get(),SoundSource.PLAYERS,.95F,.72F+level.random.nextFloat()*.16F);
            level.playSound(null,point.x,point.y,point.z,net.minecraft.sounds.SoundEvents.SLIME_BLOCK_BREAK,SoundSource.PLAYERS,.65F,.65F+level.random.nextFloat()*.2F);
        }
        if(attacker!=null){
            if(SeverConfig.CUT_HITSTOP.get())HitStop.apply(attacker,2);
            var packet=new EffectPackets.Impact(point,attacker.getId(),SeverConfig.CUT_SHAKE.get(),SeverConfig.CUT_HITSTOP.get(),level.random.nextLong());
            for(var player:level.players())if(player==attacker || player.distanceToSqr(point)<36)Network.effect(player,packet);
        }
    }
}
