package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import dev.bloodysever.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class ModelMobClientQA {
    static int stage,age,scene;static volatile LivingEntity target;static Vec3 anchor;static final EntityType<?>[] TYPES={EntityType.HUSK,EntityType.IRON_GOLEM,EntityType.SPIDER,EntityType.WITHER,EntityType.ENDER_DRAGON};
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    static Vec3 head(LivingEntity e){
        var p=Bones.patch(e);var arm=p.getArmature();var poses=arm.getPoseAsTransformMatrix(p.getAnimator().getPose(1),false);Vec3 sum=Vec3.ZERO;int count=0;
        for(var f:ModelAnatomy.posed(arm,poses,0,new net.minecraft.nbt.CompoundTag()))if(f.region()==Limb.HEAD)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){sum=sum.add(v.point());count++;}
        return e.position().add(OpenMatrix4f.transform(Bones.modelWorld(p,1),sum.scale(1.0/count)));
    }
    static void setup(Minecraft mc){mc.getSingleplayerServer().execute(()->{
        var l=mc.getSingleplayerServer().overworld();var entities=new ArrayList<Entity>();l.getAllEntities().forEach(entities::add);for(var e:entities)if(!(e instanceof net.minecraft.world.entity.player.Player))e.discard();
        SeverConfig.CHANCE.set(1.0);SeverConfig.PROGRESSIVE_CUTS.set(false);SeverConfig.ROUGH_CUTS.set(true);SeverConfig.WEAPON_CUTS.set(scene>=TYPES.length);SeverConfig.MAX_BLOOD.set(96);SeverConfig.DAMAGE.set(0.0);SeverConfig.CUT_HITSTOP.set(false);SeverConfig.SCREEN_BLOOD.set(false);
        target=(LivingEntity)TYPES[scene%TYPES.length].create(l);anchor=new Vec3(0,-60,3);target.setPos(anchor);target.setNoGravity(true);target.setSilent(true);if(target instanceof Mob m)m.setNoAi(true);if(target instanceof net.minecraft.world.entity.boss.wither.WitherBoss w)w.setInvulnerableTicks(0);l.addFreshEntity(target);
        if(target.getType()==EntityType.HUSK){
            var helmet=new ItemStack(Items.DIAMOND_HELMET);
            helmet.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION,1);
            target.setItemSlot(EquipmentSlot.HEAD,helmet);
            target.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.LEATHER_CHESTPLATE));
        }
        var p=l.players().get(0);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(scene%2==0?Items.IRON_SWORD:Items.IRON_AXE));p.getAbilities().flying=true;p.onUpdateAbilities();p.setNoGravity(true);
        var head=ModelAnatomy.supports(target)?head(target):BodySupport.cut(target,Limb.HEAD,1,false).center();
        p.teleportTo(l,head.x,head.y-p.getEyeHeight(),head.z-2.7,0,0);((yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(p)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,true);
    });}
    @SuppressWarnings({"rawtypes","unchecked"}) static void parity(Minecraft mc){
        var e=(LivingEntity)mc.level.getEntity(target.getId());check(e!=null,"Missing client model");var p=Bones.patch(e);var arm=p.getArmature();
        yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer renderer=yesman.epicfight.client.ClientEngine.getInstance().renderEngine.getEntityRenderer(e);var mesh=(SkinnedMesh)renderer.getMeshProvider(p).get();
        var poses=arm.getPoseAsTransformMatrix(p.getAnimator().getPose(1),false);var client=SliceRenderer.geometry(mesh,arm,poses);var server=ModelAnatomy.posed(arm,poses,0,new net.minecraft.nbt.CompoundTag());
        check(new HashSet<>(client).equals(new HashSet<>(server)),"Server/client skinned mesh differs for "+TYPES[scene%TYPES.length]+" sizes="+client.size()+"/"+server.size());System.out.println("MODEL231_MESH_PARITY_PASS scene="+scene+" triangles="+client.size());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.modelMobQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen!=null && mc.screen.getClass().getSimpleName().contains("Accessibility"))mc.setScreen(new TitleScreen());
        if(stage==0 && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(60);var settings=new LevelSettings("Special mob QA",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("ModelMob231-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(231,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>60){mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->{var l=mc.getSingleplayerServer().overworld();l.setDayTime(6000);l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());l.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false,l.getServer());for(int x=-15;x<=15;x++)for(int z=-15;z<=15;z++)l.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.STONE_BRICKS.defaultBlockState());});setup(mc);stage=2;age=0;}
        else if(stage==2){
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            if(target!=null)mc.getSingleplayerServer().execute(()->{target.setPos(anchor);target.setDeltaMovement(Vec3.ZERO);});
            if(age==25){
                if(scene==0)VisualQA.armorMaskRegression(mc);
                if(TYPES[scene%TYPES.length]!=EntityType.HUSK)parity(mc);
                shot(mc,"model231-before-"+scene+".png");
            }
            if(age==35)mc.getSingleplayerServer().execute(()->{
                var player=mc.getSingleplayerServer().overworld().players().get(0);target.invulnerableTime=0;
                ((yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(player)).playAnimationSynchronized(scene%2==0?yesman.epicfight.gameasset.Animations.SWORD_AUTO1:yesman.epicfight.gameasset.Animations.AXE_AUTO1,0);
                boolean hit=target instanceof EnderDragon dragon?dragon.hurt(dragon.head,dragon.damageSources().playerAttack(player),14):target.hurt(target.damageSources().playerAttack(player),14);
                check(hit,"Actual damage rejected for "+TYPES[scene%TYPES.length]);
            });
            if(age>=36 && age<=46 && (scene==0 || scene==TYPES.length) && !burstCaptured){
                for(var rendered:mc.level.entitiesForRendering()){
                    if(rendered instanceof BloodDrop drop && drop.burstMist && drop.age>=3 && drop.age<=6){
                        shot(mc,"burst235-"+scene+".png");
                        burstCaptured=true;
                        break;
                    }
                }
            }
            if(age==55){check(Wounds.mask(target)!=0,"Actual attack path did not cut "+TYPES[scene%TYPES.length]);if(scene==0 || scene==TYPES.length)check(burstCaptured,"No burst mist reached client scene "+scene);System.out.println("MODEL231_DAMAGE_PASS scene="+scene+" type="+TYPES[scene%TYPES.length]+" precise="+(scene>=TYPES.length)+" mask="+Wounds.mask(target));shot(mc,"model231-after-"+scene+".png");}
            if(age==75){scene++;if(scene==2*TYPES.length){System.out.println("MODEL231_CLIENT_PASS models=5 modes=2 dragon_multipart=true");mc.stop();stage=3;}else{setup(mc);age=0;burstCaptured=false;}}
        }if(age>2400)throw new AssertionError("Special mob QA timeout stage="+stage);
    }
    private static boolean burstCaptured;
}
