package dev.bloodysever;

import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.arguments.StringArgumentType;

public final class SeverEvents {
    private static final ThreadLocal<Boolean> BLEEDING=ThreadLocal.withInitial(()->false);
    @SubscribeEvent public static void unload(net.minecraftforge.event.level.LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel level)Blood.unload(level);}
    @SubscribeEvent public static void size(net.minecraftforge.event.entity.EntityEvent.Size e){BodySupport.resize(e);}
    @SubscribeEvent public static void joined(net.minecraftforge.event.entity.EntityJoinLevelEvent e){if(e.getEntity() instanceof LivingEntity v && Wounds.mask(v)!=0)v.refreshDimensions();}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damage(LivingDamageEvent e) {
        if(e.isCanceled() || e.getAmount()<=0 || e.getEntity().level().isClientSide || BLEEDING.get()) return;
        LivingEntity victim=e.getEntity();
        if(victim.isAlive() && !BulletImpacts.isBullet(e.getSource().getDirectEntity()))Blood.impact((ServerLevel)victim.level(),victim,e.getSource(),e.getAmount());
        Player attacker=AttackContact.owner(e.getSource());if(attacker==null)return;
        if(!victim.isAlive() || victim==attacker || victim instanceof Player && !SeverConfig.PLAYERS.get()) return;
        if (BulletImpacts.isGunDamage(e.getSource())) return;
        var attackerPatch=Bones.patch(attacker);var active=attackerPatch==null?null:attackerPatch.getEpicFightDamageSource();
        var epic=e.getSource() instanceof yesman.epicfight.world.damagesource.EpicFightDamageSource source?source:active;
        boolean projectile = AttackContact.direct(e.getSource()) instanceof net.minecraft.world.entity.projectile.Projectile;
        if (!projectile && !AttackContact.remote(e.getSource(),attacker)) {
            var hit = Bones.selectHit(attacker,victim,CutHistory.selectionMask(victim));
            if (hit != null) CutFeedback.melee((ServerLevel)victim.level(),hit.point(),attacker,victim,e.getAmount());
        }
        if(!Bones.supported(victim) || SeverConfig.CHANCE.get()<=0 || !SeverConfig.PROGRESSIVE_CUTS.get() && victim.getRandom().nextDouble()>=SeverConfig.CHANCE.get()) return;
        var projectileHit = projectile ? AttackContact.projectileHit(victim,e.getSource()) : null;
        var selected = projectile ? projectileHit == null ? null : projectileHit.region()
                                  : AttackContact.nearest(victim,e.getSource(),attacker);
        if (projectile && (selected == null || !CutHistory.available(victim,selected))) return;
        var animation=epic!=null && epic.getAnimation()!=null && epic.getAnimation().get() instanceof yesman.epicfight.api.animation.types.AttackAnimation a?a:null;
        WeaponTrajectory.damageAnimation(animation);
        try(var progress=ProgressiveCuts.hit(attacker,e.getAmount(),animation!=null)){
            if (projectile) {
                if (SeverConfig.WEAPON_CUTS.get()) AttackContact.cut(victim,selected,attacker,e.getSource());
                else if (selected != Limb.TORSO) sever(victim,selected,attacker);
                return;
            }
            if(!SeverConfig.WEAPON_CUTS.get()){if(selected!=null && selected!=Limb.TORSO)sever(victim,selected,attacker);else for(var l:Limb.values())if(l!=Limb.TORSO && sever(victim,l,attacker))break;return;}
            boolean remote=AttackContact.remote(e.getSource(),attacker);if(selected!=null && ((!remote && sever(victim,selected,attacker)) || AttackContact.cut(victim,selected,attacker,e.getSource())))return;
            // A selected axis can miss while the same blade actually intersects an adjacent region.
            for(var region:Limb.values())if(region!=selected && CutHistory.available(victim,region) && ((!remote && sever(victim,region,attacker)) || AttackContact.cut(victim,region,attacker,e.getSource())))return;
        }finally{WeaponTrajectory.damageAnimation(null);}
    }
    public static boolean sever(LivingEntity victim,Limb limb,LivingEntity attacker) {
        if(ModelAnatomy.supports(victim))return ModelCuts.sever(victim,limb,attacker);
        var slice=SeverConfig.WEAPON_CUTS.get()?WeaponTrajectory.capture(attacker,victim,limb):null;
        return sever(victim,limb,attacker,slice);
    }
    public static boolean sever(LivingEntity victim,Limb limb,LivingEntity attacker,WeaponSlice slice) {
        if(ModelAnatomy.supports(victim))return ModelCuts.sever(victim,limb,attacker);
        if(slice!=null && Bones.nativeSkeleton(victim))return slice(victim,limb,attacker,slice);
        if(SeverConfig.WEAPON_CUTS.get())return false;
        if(limb==Limb.TORSO)return false;
        if(victim.level().isClientSide || !Bones.supported(victim) || (Wounds.mask(victim)&limb.bit())!=0) return false;
        if(!ProgressiveCuts.allow(victim,limb,slice,attacker))return true;
        if(slice!=null)WeaponSlice.put(victim,limb,slice);
        var bodyCut=BodySupport.cut(victim,limb,1,false);
        var limbCut=BodySupport.cut(victim,limb,1,true);
        Vec3 pos=bodyCut.center(), out=bodyCut.normal();
        SeveredLimb drop=new SeveredLimb(BloodySever.LIMB.get(),victim.level());
        drop.initialize(victim,limb,limbCut.center(),limbCut.normal().scale(-1));
        if(Bones.nativeSkeleton(victim))RigidBody.configure(drop,Bones.patch(victim).getArmature());
        Wounds.add(victim,limb);
        victim.refreshDimensions();
        CorpseCuts.livingCut(attacker,victim);
        bodyCut=BodySupport.cut(victim,limb,1,false);pos=bodyCut.center();out=bodyCut.normal();
        Vec3 force=attacker==null?out:pos.subtract(attacker.position()).normalize();
        drop.setDeltaMovement(force.scale(.22).add(0,.25,0));
        victim.level().addFreshEntity(drop);
        if(limb==Limb.RIGHT_ARM || limb==Limb.LEFT_ARM) {
            var slot=limb==Limb.RIGHT_ARM?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND;
            var held=victim.getItemBySlot(slot);
            if(!held.isEmpty()){victim.spawnAtLocation(held.copy());victim.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);}
        }
        Blood.burst((ServerLevel)victim.level(),victim,pos,out);
        Blood.burst((ServerLevel)victim.level(),victim,limbCut.center(),limbCut.normal());
        CutFeedback.success((ServerLevel)victim.level(),pos,attacker,victim);
        Network.sync(victim);
        return true;
    }
    private static boolean slice(LivingEntity victim,Limb limb,LivingEntity attacker,WeaponSlice slice){
        if(victim.level().isClientSide)return false;
        var result=CutVolumes.prepare(victim,limb,slice);if(result==null)return false;
        if(!ProgressiveCuts.allow(victim,limb,slice,attacker))return true;
        slice=result.operation().planes().get(limb);
        var previous=Wounds.data(victim).getCompound("Slices").copy();int previousMissing=Wounds.mask(victim);
        // Initialize before changing body support; every fragment keeps the exact previous material.
        var drop=new SeveredLimb(BloodySever.LIMB.get(),victim.level());
        drop.initializeFragment(victim,limb,slice,result.operation(),previous,previousMissing,result.center());
        drop.fragmentSize(result.size());
        RigidBody.configure(drop,Bones.patch(victim).getArmature());
        var remainders=new java.util.ArrayList<SeveredLimb>();
        for(var region:Limb.values())if((result.operation().detachedRemainders()&region.bit())!=0 || (BodySegments.regionMask(result.operation().detachedSegments())&region.bit())!=0){
            var plane=result.operation().planes().get(region);var detached=new SeveredLimb(BloodySever.LIMB.get(),victim.level());
            if(plane!=null)detached.initializeFragment(victim,region,plane,new CutHistory.Operation(java.util.Map.of(region,plane)),previous,previousMissing,CutVolumes.remainderCenter(victim,region,plane));
            else{
                var attachment=BodySupport.cut(victim,region,1,true);detached.initialize(victim,region,attachment.center(),attachment.normal().scale(-1));
                detached.corpse=true;detached.slice=null;detached.fragment=null;detached.materialMask=region.bit();detached.priorSlices=previous.copy();detached.sourceMissing=previousMissing;
                if(WeaponSlice.get(victim,region)==null)detached.corpseCaps.add(new CutGeometry.Frame(detached.cutOffset,detached.cutU,detached.cutV,detached.normal));
            }
            detached.segmentMask=result.operation().detachedSegments()==0?BodySegments.ALL:result.operation().detachedSegments();detached.fragmentPositive=false;detached.normal=detached.normal.scale(-1);remainders.add(detached);
            detached.fragmentSize((region==Limb.HEAD?.5:.75)*(victim.isBaby()?.5:1));
            RigidBody.configure(detached,Bones.patch(victim).getArmature());
        }
        CutHistory.append(victim,result.operation());
        CorpseCuts.livingCut(attacker,victim);
        var data=Wounds.data(victim);data.getCompound("Slices").putDouble("BodyDrop",result.bodyDrop());
        data.putInt("Missing",Wounds.mask(victim)|result.operation().detachedRemainders());
        for(var region:Limb.values())if((result.operation().detachedRemainders()&region.bit())!=0)data.putLong(region.name(),victim.level().getGameTime()+SeverConfig.BLEED_TICKS.get());
        for(var entry:result.operation().planes().entrySet()){
            var region=entry.getKey();data.putInt("Missing",Wounds.mask(victim)|region.bit());data.putLong(region.name(),victim.level().getGameTime()+SeverConfig.BLEED_TICKS.get());
            if(region==Limb.LEFT_ARM || region==Limb.RIGHT_ARM){
                Vec3 hand=Bones.world(Bones.patch(victim),region==Limb.LEFT_ARM?"Tool_L":"Tool_R",1);var frame=entry.getValue().worldFrame(victim,region,1,false);
                if(hand.subtract(frame.center()).dot(frame.normal())>0 || (result.operation().detachedRemainders()&region.bit())!=0){var slot=region==Limb.LEFT_ARM?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND;var held=victim.getItemBySlot(slot);if(!held.isEmpty()){victim.spawnAtLocation(held.copy());victim.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);}}
            }
        }
        for(var opening:CutVolumes.openings(victim)){
            var plane=result.operation().planes().get(opening.region());if(plane==null)continue;
            var frame=plane.worldFrame(victim,opening.region(),1,false);
            if(Math.abs(opening.normal().dot(frame.normal()))>.98 && Math.abs(opening.center().subtract(frame.center()).dot(frame.normal()))<.035)
                Blood.burst((ServerLevel)victim.level(),victim,opening.center(),opening.normal());
        }
        victim.refreshDimensions();
        Vec3 force=attacker==null?drop.normal.scale(-1):result.center().subtract(attacker.position()).normalize();
        drop.setDeltaMovement(force.scale(.22).add(0,.25,0));drop=FragmentPieces.spawn((ServerLevel)victim.level(),drop,Bones.patch(victim).getArmature()).get(0);
        Blood.burst((ServerLevel)victim.level(),victim,drop.position().add(0,drop.pivotHeight,0).add(drop.cutOffset),drop.normal);
        for(var detached:remainders){detached.setDeltaMovement(force.scale(.15).add(0,.12,0));FragmentPieces.spawn((ServerLevel)victim.level(),detached,Bones.patch(victim).getArmature());}
        CutFeedback.success((ServerLevel)victim.level(),result.center(),attacker,victim);
        Network.sync(victim);return true;
    }
    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent e) {
        LivingEntity v=e.getEntity();
        BloodStains.tick(v);
        BloodTrails.tick(v);
        if(v.level().isClientSide || !v.isAlive() || Wounds.mask(v)==0 || !Bones.supported(v)) return;
        long now=v.level().getGameTime(); int active=0;
        int missing=Wounds.mask(v);boolean bloodTick=v.tickCount%4==0;
        var history=bloodTick?CutHistory.get(v):java.util.List.<CutHistory.Operation>of();int partial=0;for(var op:history)partial|=op.mask();
        for(Limb l:Limb.values()) if((missing&l.bit())!=0 && Wounds.until(v,l)>now) {
            active++;
            if(bloodTick && (partial&l.bit())==0) {
                var frame=BodySupport.cut(v,l,1,false);
                Blood.wound((ServerLevel)v.level(),v,l,frame.center(),frame.normal());
            }
        }
        if(bloodTick && (Bones.nativeSkeleton(v) || ModelAnatomy.supports(v)) && !history.isEmpty())for(var opening:CutVolumes.openings(v))if(Wounds.until(v,opening.region())>now)Blood.wound((ServerLevel)v.level(),v,opening.region(),opening.center(),opening.normal());
        if((missing&(Limb.LEFT_LEG.bit()|Limb.RIGHT_LEG.bit()))!=0)
            v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,30,2,false,false));
        if(active>0 && v.tickCount%SeverConfig.INTERVAL.get()==0 && SeverConfig.DAMAGE.get()>0) {
            BLEEDING.set(true);
            try {
                var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,new net.minecraft.resources.ResourceLocation(BloodySever.ID,"bleeding"));
                v.hurt(new net.minecraft.world.damagesource.DamageSource(v.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(key)),(float)(active*SeverConfig.DAMAGE.get()));
            }
            finally { BLEEDING.set(false); }
        }
    }
    @SubscribeEvent public static void track(PlayerEvent.StartTracking e) {
        if(e.getTarget() instanceof LivingEntity v && e.getEntity() instanceof ServerPlayer p){Network.syncTo(v,p);Network.effect(p,new EffectPackets.Stains(v.getId(),v.getUUID(),BloodStains.data(v).copy()));}
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) { if(e.getEntity() instanceof ServerPlayer p){Network.syncTo(p,p);BloodEffects.sync(p);BloodStains.sync(p);} }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { Wounds.clear(e.getEntity()); Network.sync(e.getEntity()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { Network.sync(e.getEntity());if(e.getEntity() instanceof ServerPlayer p)BloodEffects.sync(p); }
    @SubscribeEvent public static void playerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event){if(event.phase==net.minecraftforge.event.TickEvent.Phase.END && event.player instanceof ServerPlayer p && p.tickCount%100==0)BloodEffects.sync(p);}
    @SubscribeEvent public static void levelTick(net.minecraftforge.event.TickEvent.LevelTickEvent event){if(event.phase==net.minecraftforge.event.TickEvent.Phase.END && event.level instanceof ServerLevel level)BloodEffects.tick(level);}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("bloodysever").requires(s->s.hasPermission(2))
            .then(Commands.literal("players").executes(c->{
                c.getSource().sendSuccess(()->Component.literal("Player dismemberment: "+SeverConfig.PLAYERS.get()),false);return SeverConfig.PLAYERS.get()?1:0;
            }).then(Commands.argument("enabled",com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c->{
                boolean enabled=com.mojang.brigadier.arguments.BoolArgumentType.getBool(c,"enabled");
                SeverConfig.PLAYERS.set(enabled);SeverConfig.SPEC.save();
                c.getSource().sendSuccess(()->Component.literal("Player dismemberment: "+enabled),true);return 1;
            })))
            .then(Commands.literal("status").then(Commands.argument("target",EntityArgument.entity()).executes(c->{
                Entity ent=EntityArgument.getEntity(c,"target");
                if(ent instanceof LivingEntity v){
                    c.getSource().sendSuccess(()->Component.literal("players="+SeverConfig.PLAYERS.get()+", chance="+SeverConfig.CHANCE.get()+", skeleton="+Bones.supported(v)+", missing="+Wounds.mask(v)),false);
                    return Wounds.mask(v);
                }return 0;
            })))
            .then(Commands.literal("heal").then(Commands.argument("targets",EntityArgument.entities()).executes(c->{int n=0;for(Entity ent:EntityArgument.getEntities(c,"targets"))if(ent instanceof LivingEntity v){Wounds.clear(v);Network.sync(v);n++;}return n;})))
            .then(Commands.literal("cut").then(Commands.argument("target",EntityArgument.entity()).then(Commands.argument("limb",StringArgumentType.word()).suggests((c,b)->{for(Limb l:Limb.values())b.suggest(l.name().toLowerCase(java.util.Locale.ROOT));return b.buildFuture();}).executes(c->{
                Entity ent=EntityArgument.getEntity(c,"target");
                Limb l;try{l=Limb.valueOf(StringArgumentType.getString(c,"limb").toUpperCase(java.util.Locale.ROOT));}catch(IllegalArgumentException ex){c.getSource().sendFailure(Component.literal("Unknown limb"));return 0;}
                boolean ok=ent instanceof LivingEntity v && sever(v,l,null);
                if(!ok)c.getSource().sendFailure(Component.literal("Unsupported skeleton or limb already missing"));return ok?1:0;
            })))));
    }
}
