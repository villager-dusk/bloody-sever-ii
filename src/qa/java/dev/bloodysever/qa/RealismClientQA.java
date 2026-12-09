package dev.bloodysever.qa;

import dev.bloodysever.*;
import dev.bloodysever.client.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class RealismClientQA {
    private static int stage,age,strikes,nextAttackAge,weakHits,mediumHits,strongHits;
    private static boolean burstCaptured;
    private static int burstDelay;
    private static volatile Husk target;
    private static volatile int damageEvents;
    private static volatile float lastDamage;
    private static CompletableFuture<Void> reload;
    private static SeveredLimb displayed;
    private static Vec3 displayPosition;
    private static void require(boolean v,String reason){if(!v)throw new AssertionError(reason);}
    private static Button button(Minecraft mc,String key){return mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever."+key)).map(c->(Button)c).findFirst().orElseThrow();}
    private static void settings(Minecraft mc){mc.setScreen(new SeverConfigScreen(null));for(int i=0;i<8;i++)button(mc,"next").onPress();}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->System.out.println("REALISM220_SCREENSHOT "+m.getString()));}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void damage(LivingDamageEvent e){
        if(Boolean.getBoolean("bloodysever.realismQA") && e.getEntity()==target && !e.getEntity().level().isClientSide && e.getAmount()>0 && AttackContact.owner(e.getSource())!=null){damageEvents++;lastDamage=e.getAmount();System.out.println("REALISM220_REAL_HIT event="+damageEvents+" damage="+lastDamage);}
    }
    private static void clear(ServerLevel level){var all=new ArrayList<Entity>();level.getAllEntities().forEach(all::add);for(var e:all)if(!(e instanceof net.minecraft.world.entity.player.Player))e.discard();}
    private static Husk mob(ServerLevel level,double x){var e=EntityType.HUSK.create(level);e.setPos(x,-60,1.6);e.setNoAi(true);e.setNoGravity(true);e.setSilent(true);e.setYRot(180);e.yBodyRot=180;e.setYHeadRot(180);e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);e.setHealth(1000);level.addFreshEntity(e);return e;}
    private static void group(Minecraft mc,int tier){
        mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();clear(level);target=mob(level,0);damageEvents=0;lastDamage=0;
            var p=level.players().get(0);p.getAbilities().flying=false;p.setNoGravity(false);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(tier==2?Items.IRON_AXE:tier==1?Items.IRON_SWORD:Items.WOODEN_SWORD));p.teleportTo(level,0,-60,0,0,0);
            ((ServerPlayerPatch)Bones.patch(p)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,true);
        });strikes=0;nextAttackAge=20;burstCaptured=false;burstDelay=0;
    }
    private static void strike(Minecraft mc,int tier){
        mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();var p=level.players().get(0);target.setPos(0,-60,1.6);target.setDeltaMovement(Vec3.ZERO);target.setYRot(180);target.yBodyRot=180;target.setYHeadRot(180);
            var delta=target.getEyePosition().subtract(new Vec3(0,-60+p.getEyeHeight(),0));float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z)));
            p.teleportTo(level,0,-60,0,yaw,pitch);p.setYHeadRot(yaw);p.setSprinting(false);p.setDeltaMovement(Vec3.ZERO);p.setOnGround(true);
            var patch=(ServerPlayerPatch)Bones.patch(p);patch.setAttackTarget(target);
            yesman.epicfight.world.capabilities.EpicFightCapabilities.getItemStackCapability(p.getMainHandItem()).changeWeaponInnateSkill(patch,p.getMainHandItem());
            patch.playAnimationSynchronized(tier==2?Animations.AXE_AUTO1:Animations.SWORD_AUTO1,0);
            System.out.println("REALISM220_REAL_SWING weapon="+p.getMainHandItem()+" damage_attribute="+p.getAttributeValue(Attributes.ATTACK_DAMAGE));
        });
    }
    private static void display(Minecraft mc){
        mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();clear(level);target=null;
            var source=mob(level,-.55);var slice=WeaponTrajectory.at(source,Limb.TORSO,source.position().add(0,1.2,0),new Vec3(.12,1,.05),.5);
            require(SeverEvents.sever(source,Limb.TORSO,null,slice),"Cannot create cut-surface inspection fixture");
            displayed=level.getEntitiesOfClass(SeveredLimb.class,source.getBoundingBox().inflate(5),e->source.getUUID().equals(e.sourceUuid) && e.fragment!=null).stream().max(Comparator.comparingDouble(e->e.bodyMass)).orElseThrow();
            displayed.setXRot(180);displayed.setYRot(0);displayed.roll(0);
            Vec3 offset=RigidBody.rotate(displayed.cutOffset,0,180,0);displayPosition=new Vec3(.65,-58.8,1.6).subtract(offset).add(0,-displayed.pivotHeight,0);displayed.setPos(displayPosition);displayed.setNoGravity(true);
            var whole=mob(level,2);boolean mode=SeverConfig.WEAPON_CUTS.get();SeverConfig.WEAPON_CUTS.set(false);require(SeverEvents.sever(whole,Limb.HEAD,null),"Cannot create whole-limb cap fixture");SeverConfig.WEAPON_CUTS.set(mode);
            var p=level.players().get(0);p.getAbilities().flying=true;p.onUpdateAbilities();p.setNoGravity(true);p.teleportTo(level,0,-59.7,-.6,0,20);p.setDeltaMovement(Vec3.ZERO);
        });
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.realismQA"))return;
        var mc=Minecraft.getInstance();mc.options.pauseOnLostFocus=false;age++;
        if(stage==0 && mc.screen!=null && mc.screen.getClass().getSimpleName().contains("Accessibility"))mc.setScreen(new TitleScreen());
        if(stage==0 && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            mc.options.renderDistance().set(3);mc.options.framerateLimit().set(60);
            var settings=new LevelSettings("Cut realism QA",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Realism220-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(220,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>60){
            require(!SeverConfig.PROGRESSIVE_CUTS.getDefault() && !SeverConfig.ROUGH_CUTS.getDefault(),"Realism options not default off");
            mc.getSingleplayerServer().execute(()->{var l=mc.getSingleplayerServer().overworld();clear(l);l.setDayTime(6000);l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());for(int x=-3;x<=4;x++)for(int z=-3;z<=5;z++)l.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.STONE_BRICKS.defaultBlockState());});
            var tag=ConfigValues.current().tag();tag.putDouble("severChance",1);tag.putDouble("bleedDamage",0);tag.putBoolean("weaponTrajectoryCuts",true);tag.putBoolean("simultaneousLimbCuts",true);tag.putBoolean("crosshairLimbPriority",false);tag.putBoolean("cuttingHitStop",false);tag.putInt("maxExtraBloodEntities",96);tag.putInt("maxBloodDecals",128);tag.putBoolean("progressiveDismemberment",false);tag.putBoolean("roughCutSurfaces",false);ConfigPackets.update(ConfigValues.parse(tag));stage=2;age=0;
        }else if(stage==2){
            if(age==10)settings(mc);
            if(age==20){var off=mc.screen.children().stream().filter(c->c instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("config.bloodysever.off")).map(c->(Button)c).toList();require(off.size()==2,"Realism toggles not visible on page 9");off.forEach(Button::onPress);button(mc,"save").onPress();}
            if(age==32){require(SeverConfig.PROGRESSIVE_CUTS.get() && SeverConfig.ROUGH_CUTS.get(),"GUI update did not reach the server");System.out.println("REALISM220_GUI_PASS enabled_both=true server_snapshot=true");shot(mc,"realism220-settings-en.png");}
            if(age==38){mc.options.languageCode="zh_cn";mc.getLanguageManager().setSelected("zh_cn");reload=mc.reloadResourcePacks();stage=3;age=0;}
        }else if(stage==3 && reload.isDone() && mc.getOverlay()==null){settings(mc);stage=4;age=0;}
        else if(stage==4){
            if(age==12)shot(mc,"realism220-settings-zh.png");
            if(age==18){mc.setScreen(null);mc.options.hideGui=true;group(mc,0);stage=5;age=0;}
        }else if(stage>=5 && stage<=7){
            int tier=stage-5;
            if(target!=null && Wounds.mask(target)!=0 && !burstCaptured){
                if(++burstDelay==4){shot(mc,"wounds221-burst-tier"+tier+".png");burstCaptured=true;System.out.println("WOUNDS221_BURST_SCREEN tier="+tier);}
            }
            if(age==nextAttackAge){strikes++;strike(mc,tier);}
            if(age==nextAttackAge+35){
                require(damageEvents==strikes,"Native attack missed or duplicated damage: swings="+strikes+" damage_events="+damageEvents);
                boolean severed=Wounds.mask(target)!=0;
                require(!severed || strikes>=2,"A first hit detached a limb with progressive mode on");
                if(strikes==1){
                    var clientTarget=mc.level.getEntity(target.getId());require(clientTarget instanceof net.minecraft.world.entity.LivingEntity,"No client target");
                    require(BloodStains.read(BloodStains.data((net.minecraft.world.entity.LivingEntity)clientTarget)).stream().anyMatch(BloodStains.Stain::wound),"Incomplete wound did not reach client");
                    require(StainRenderer.woundTriangles>0,"Wound stored but no surface triangles rendered");
                    shot(mc,"wounds221-first-hit-tier"+tier+".png");System.out.println("WOUNDS221_WOUND_PASS tier="+tier+" rendered_triangles="+StainRenderer.woundTriangles);
                }
                if(severed){
                    require(strikes<=4,"Native attack took more than four matching hits");
                    System.out.println("REALISM220_PROGRESS_PASS tier="+tier+" strikes="+strikes+" damage="+lastDamage);
                    if(tier==2){strongHits=strikes;require(strongHits<=mediumHits && mediumHits<=weakHits,"Stronger weapon took more hits");display(mc);stage=8;age=0;}
                    else{if(tier==0)weakHits=strikes;else mediumHits=strikes;group(mc,tier+1);stage++;age=0;}
                }else{require(strikes<4,"Four matching native attacks did not detach; state="+target.getPersistentData().getCompound(Wounds.KEY));nextAttackAge+=55;}
            }
        }else if(stage==8){
            if(displayed!=null)mc.getSingleplayerServer().execute(()->{if(!displayed.isRemoved()){displayed.setPos(displayPosition);displayed.setDeltaMovement(Vec3.ZERO);displayed.angularVelocity=Vec3.ZERO;displayed.setXRot(180);displayed.xRotO=180;displayed.setYRot(0);displayed.yRotO=0;displayed.roll(0);displayed.restTicks=100;}});
            if(age==25)mc.getSingleplayerServer().execute(()->SeverConfig.ROUGH_CUTS.set(false));
            if(age==45)shot(mc,"realism220-flat.png");
            if(age==60)mc.getSingleplayerServer().execute(()->SeverConfig.ROUGH_CUTS.set(true));
            if(age==90)shot(mc,"realism220-rough.png");
            if(age==110)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),2,-59.7,-.4,0,20));
            if(age==130)shot(mc,"realism220-whole-rough.png");
            if(age==150){RenderParityChecks.run(mc);require(StainRenderer.projectionCacheHits>0,"Frozen stain geometry never reused");System.out.println("PERF230_STAIN_PROJECTION_CACHE_PASS hits="+StainRenderer.projectionCacheHits);require(SliceRenderer.roughCacheHits>0,"Frozen rough geometry was rebuilt instead of reused");System.out.println("REALISM220_ROUGH_PASS frozen_cache_hits="+SliceRenderer.roughCacheHits);var tag=ConfigValues.current().tag();tag.putBoolean("progressiveDismemberment",false);tag.putBoolean("roughCutSurfaces",false);ConfigPackets.update(ConfigValues.parse(tag));}
            if(age==165){require(!SeverConfig.PROGRESSIVE_CUTS.get() && !SeverConfig.ROUGH_CUTS.get(),"Realism flags did not disable again");System.out.println("REALISM220_CLIENT_PASS weak_hits="+weakHits+" medium_hits="+mediumHits+" strong_hits="+strongHits);mc.stop();stage=9;}
        }
        if(age>2400)throw new AssertionError("Realism QA timeout stage="+stage);
    }
}
