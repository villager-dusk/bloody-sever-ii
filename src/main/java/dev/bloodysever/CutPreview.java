package dev.bloodysever;

import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.skill.SkillDataKeys;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem.WeaponCategories;

/** Read-only melee estimate. Actual damage, hit testing and cut chance remain authoritative. */
public final class CutPreview {
    private CutPreview() {}
    public record Plan(Limb primary,Map<Limb,WeaponSlice> planes,CutGeometry.Frame fallback,boolean precise) {
        public Plan { planes=Map.copyOf(planes); }
    }
    public static boolean weapon(Player player) {
        if(player.getMainHandItem().isEmpty() || !(Bones.patch(player) instanceof PlayerPatch<?> patch))return false;
        var item=patch.getHoldingItemCapability(InteractionHand.MAIN_HAND);
        if(item==null || item.isEmpty())return false;
        var kind=item.getWeaponCategory();
        return kind!=WeaponCategories.NOT_WEAPON && kind!=WeaponCategories.FIST && kind!=WeaponCategories.SHIELD && kind!=WeaponCategories.BOW && kind!=WeaponCategories.CROSSBOW;
    }
    public static boolean target(Player player,LivingEntity victim) {
        return victim!=player && victim.isAlive() && victim.isPickable() && !victim.isInvulnerable()
            && !victim.isInvisibleTo(player) && player.canAttack(victim) && !player.isAlliedTo(victim)
            && (!(victim instanceof Player) || SeverConfig.PLAYERS.get()) && Bones.supported(victim);
    }
    public static AttackAnimation nextAttack(Player player) {
        if(!(Bones.patch(player) instanceof PlayerPatch<?> patch) || patch.getPlayerMode()!=PlayerPatch.PlayerMode.EPICFIGHT)return null;
        var animationPlayer=patch.getAnimator().getPlayerFor(null);
        if(animationPlayer!=null && animationPlayer.getAnimation().get().getRealAnimation().get() instanceof AttackAnimation attack){
            var phase=attack.getPhaseByTime(animationPlayer.getElapsedTime());
            if(phase!=null && animationPlayer.getElapsedTime()<=phase.contact+.001F)return attack;
        }
        if(player.isPassenger())return null;
        var motions=patch.getHoldingItemCapability(InteractionHand.MAIN_HAND).getAutoAttackMotion(patch);
        if(motions==null || motions.size()<3)return null;
        int combo=0;var basic=patch.getSkill(SkillSlots.BASIC_ATTACK);
        if(basic!=null && basic.getDataManager().hasData(SkillDataKeys.COMBO_COUNTER.get()))combo=basic.getDataManager().getDataValue(SkillDataKeys.COMBO_COUNTER.get());
        int index=!player.onGround()?motions.size()-1:player.isSprinting()?motions.size()-2:Math.floorMod(combo,motions.size()-2);
        return motions.get(index).get();
    }
    public static Plan plan(Player player,LivingEntity victim) {
        if(!weapon(player) || !target(player,victim) || SeverConfig.CHANCE.get()<=0)return null;
        var hit=Bones.selectHit(player,victim,CutHistory.selectionMask(victim));
        Limb primary=hit==null?null:hit.limb();
        if(!SeverConfig.WEAPON_CUTS.get()) {
            if(primary==null || primary==Limb.TORSO || !CutHistory.available(victim,primary)){
                primary=null;for(var limb:Limb.values())if(limb!=Limb.TORSO && CutHistory.available(victim,limb)){primary=limb;break;}
            }
            if(primary==null)return null;
            var frame=BodySupport.cut(victim,primary,1,false);
            if(!Bones.nativeSkeleton(victim))return new Plan(primary,Map.of(),frame,false);
            var slice=WeaponTrajectory.at(victim,primary,frame.center(),frame.normal(),0);
            return slice==null?null:new Plan(primary,Map.of(primary,slice),null,false);
        }
        if(!Bones.nativeSkeleton(victim))return null;
        var attack=nextAttack(player);if(attack==null || attack.phases.length==0)return null;
        var actor=Bones.patch(player).getAnimator().getPlayerFor(null);
        boolean active=actor!=null && actor.getAnimation().get().getRealAnimation().get()==attack;
        var phase=active?attack.getPhaseByTime(actor.getElapsedTime()):attack.phases[0];
        // Unsupported root/projectile-driven special effects are intentionally not guessed.
        if(phase==null)return null;
        boolean bladeDriven=false;for(var collider:phase.getColliders())if(!collider.getFirst().getName().equals("Root")){bladeDriven=true;break;}
        if(!bladeDriven)return null;
        if(primary!=null){var result=precision(player,victim,primary,attack,phase);if(result!=null)return result;}
        for(var limb:Limb.values())if(limb!=primary){var result=precision(player,victim,limb,attack,phase);if(result!=null)return result;}
        return null;
    }
    private static Plan precision(Player player,LivingEntity victim,Limb region,AttackAnimation attack,AttackAnimation.Phase phase) {
        if(!CutHistory.available(victim,region))return null;
        var slice=WeaponTrajectory.preview(player,victim,region,attack,phase);if(slice==null)return null;
        var result=CutVolumes.prepare(victim,region,slice);
        return result==null?null:new Plan(region,result.operation().planes(),null,true);
    }
}
