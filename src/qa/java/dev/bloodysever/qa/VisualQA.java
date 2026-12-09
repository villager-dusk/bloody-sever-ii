package dev.bloodysever.qa;

import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Development-only fixture; this source folder is excluded from release jars. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class VisualQA {
    private static int ticks;
    private static boolean opened;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(Boolean.getBoolean("bloodysever.taczScreenshot"))return;
        if(Boolean.getBoolean("bloodysever.modelMobQA") || Boolean.getBoolean("bloodysever.galleryQA"))return;
        if(Boolean.getBoolean("bloodysever.allPerfQA"))return;
        if(Boolean.getBoolean("bloodysever.realismQA") || Boolean.getBoolean("bloodysever.cutPreviewQA") || Boolean.getBoolean("bloodysever.audioQA"))return;
        if(Boolean.getBoolean("bloodysever.promoQA"))return;
        if(Boolean.getBoolean("bloodysever.langQA"))return;
        if(Boolean.getBoolean("bloodysever.poolPerfQA"))return;
        if(Boolean.getBoolean("bloodysever.fragmentQA"))return;
        if(Boolean.getBoolean("bloodysever.v2QA"))return;
        if(Boolean.getBoolean("bloodysever.playerStainQA"))return;
        if(Boolean.getBoolean("bloodysever.katanaQA"))return;
        if(Boolean.getBoolean("bloodysever.womVisualQA"))return;
        if(Boolean.getBoolean("bloodysever.corpseQA"))return;
        if(Boolean.getBoolean("bloodysever.physicsQA"))return;
        if(Boolean.getBoolean("bloodysever.effectsQA"))return;
        if(Boolean.getBoolean("bloodysever.multiCutQA"))return;
        if(Boolean.getBoolean("bloodysever.configQA"))return;
        var mc=Minecraft.getInstance();
        if(event.phase==TickEvent.Phase.END && Boolean.getBoolean("bloodysever.armorQA") && mc.screen!=null
            && mc.screen.getClass().getSimpleName().contains("Accessibility"))
            mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        if(event.phase==TickEvent.Phase.END && Boolean.getBoolean("bloodysever.armorQA") && !opened && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            opened=true;
            var settings=new net.minecraft.world.level.LevelSettings("Armor QA",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("ArmorQA-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());
        }
        if(event.phase!=TickEvent.Phase.END || mc.level==null || mc.player==null || mc.getSingleplayerServer()==null)return;
        ticks++;
        if(Boolean.getBoolean("bloodysever.armorQA")){
            mc.options.pauseOnLostFocus=false;
            if(ticks==60)armorScene(mc);
            if(ticks==160)armorMaskRegression(mc);
            if(ticks==200)net.minecraft.client.Screenshot.grab(mc.gameDirectory,Boolean.getBoolean("bloodysever.sliceQA")?"slice-on.png":"armor-qa.png",mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_ARMOR_SCREENSHOT "+message.getString()));
            if(ticks==240)mc.getSingleplayerServer().execute(()->{for(var p:mc.getSingleplayerServer().getPlayerList().getPlayers())p.teleportTo(mc.getSingleplayerServer().overworld(),10,-60,4,180,10);});
            if(ticks==280)net.minecraft.client.Screenshot.grab(mc.gameDirectory,Boolean.getBoolean("bloodysever.sliceQA")?"slice-off.png":"armor-fallback-qa.png",mc.getMainRenderTarget(),message->System.out.println("BLOODYSEVER_ARMOR_FALLBACK_SCREENSHOT "+message.getString()));
            if(ticks==300)mc.stop();
            return;
        }
        if(Boolean.getBoolean("bloodysever.fallbackQA") && ticks==160)fallbackModelRegression(mc);
        if(ticks!=60)return;
        if(Boolean.getBoolean("bloodysever.fallbackQA"))mc.getWindow().setTitle("Bloody Sever 1.0.6 Fallback QA");
        if(Boolean.getBoolean("bloodysever.playerQA"))playerRenderingRegression(mc);
        mc.options.hideGui=true;
        mc.getSingleplayerServer().execute(()->{
            var server=mc.getSingleplayerServer();var level=server.overworld();
            level.setDayTime(6000);
            SeverConfig.DAMAGE.set(0.0);
            SeverConfig.BLEED_TICKS.set(1200);
            SeverConfig.LIMB_LIFETIME.set(1200);
            for(var player:server.getPlayerList().getPlayers()){
                player.setGameMode(GameType.CREATIVE);
                player.teleportTo(level,1.8,-60,2,138,8);
                player.setDeltaMovement(0,0,0);
            }
            if(Boolean.getBoolean("bloodysever.fallbackQA")){
                var torso=EntityType.HUSK.create(level);torso.setPos(0,-60,0);torso.setNoAi(true);torso.setSilent(true);level.addFreshEntity(torso);
                for(Limb l:Limb.values())SeverEvents.sever(torso,l,null);
                var cow=EntityType.COW.create(level);cow.setPos(-2,-60,0);cow.setNoAi(true);cow.setSilent(true);level.addFreshEntity(cow);
                for(Limb l:new Limb[]{Limb.LEFT_ARM,Limb.RIGHT_ARM,Limb.LEFT_LEG,Limb.RIGHT_LEG})SeverEvents.sever(cow,l,null);
                var pig=EntityType.PIG.create(level);pig.setPos(-3.5,-60,0);pig.setNoAi(true);pig.setSilent(true);level.addFreshEntity(pig);
                SeverEvents.sever(pig,Limb.LEFT_ARM,null);
                System.out.println("BLOODYSEVER_FALLBACK_SCENE_READY: grounded native torso, patchless cow+pig");
                return;
            }
            var one=EntityType.HUSK.create(level);
            one.setPos(0,-60,0);one.setYRot(0);one.yBodyRot=0;one.yHeadRot=0;
            one.setNoAi(true);one.setSilent(true);one.setPersistenceRequired();
            one.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);one.setHealth(200);
            level.addFreshEntity(one);
            SeverEvents.sever(one,Limb.LEFT_ARM,null);
            var two=EntityType.HUSK.create(level);
            two.setPos(-1.6,-60,-.7);two.setYRot(0);two.yBodyRot=0;two.yHeadRot=0;
            two.setNoAi(true);two.setSilent(true);two.setPersistenceRequired();
            two.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);two.setHealth(200);
            level.addFreshEntity(two);
            SeverEvents.sever(two,Limb.LEFT_ARM,null);
            SeverEvents.sever(two,Limb.RIGHT_ARM,null);
            SeverEvents.sever(two,Limb.RIGHT_LEG,null);
            System.out.println("BLOODYSEVER_VISUAL_QA_READY masks="+Wounds.mask(one)+","+Wounds.mask(two));
        });
    }
    static void armorScene(Minecraft mc){
        mc.options.hideGui=true;
        mc.getWindow().setTitle("Bloody Sever Armor QA");
        mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());
            var previous=new java.util.ArrayList<Entity>();level.getAllEntities().forEach(entity->{if(entity!=null)previous.add(entity);});
            for(var entity:previous)if(!(entity instanceof net.minecraft.server.level.ServerPlayer))entity.discard();
            SeverConfig.DAMAGE.set(0.0);SeverConfig.MAX_BLOOD.set(0);
            for(var player:mc.getSingleplayerServer().getPlayerList().getPlayers()){
                player.setGameMode(GameType.CREATIVE);player.teleportTo(level,0,-60,4,180,10);
            }
            for(boolean fallback:new boolean[]{false,true}){
            int index=0;
            for(Limb limb:Limb.values()){
                double x=(index++-2)*1.3+(fallback?10:0);
                boolean slices=Boolean.getBoolean("bloodysever.sliceQA");
                LivingEntity wearer=fallback && !slices?EntityType.ARMOR_STAND.create(level):EntityType.HUSK.create(level);
                wearer.setPos(x,-60,-2);wearer.setSilent(true);
                if(wearer instanceof net.minecraft.world.entity.Mob mob){mob.setNoAi(true);mob.setPersistenceRequired();}
                if(wearer instanceof net.minecraft.world.entity.decoration.ArmorStand stand)stand.setShowArms(true);
                wearer.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);wearer.setHealth(200);
                var helmet=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET);
                helmet.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION,1);
                var trim=new net.minecraft.nbt.CompoundTag();trim.putString("material","minecraft:redstone");trim.putString("pattern","minecraft:sentry");helmet.getOrCreateTag().put("Trim",trim);
                wearer.setItemSlot(EquipmentSlot.HEAD,helmet);
                var chest=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_CHESTPLATE);
                ((net.minecraft.world.item.DyeableLeatherItem)chest.getItem()).setColor(chest,0x2468E0);
                wearer.setItemSlot(EquipmentSlot.CHEST,chest);
                wearer.setItemSlot(EquipmentSlot.LEGS,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
                wearer.setItemSlot(EquipmentSlot.FEET,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_BOOTS));
                level.addFreshEntity(wearer);
                if(slices && !fallback){
                    var patch=Bones.patch(wearer);Vec3 point;
                    if(limb==Limb.HEAD)point=Bones.world(patch,"Head",1).add(0,.22,0);
                    else if(limb==Limb.LEFT_ARM || limb==Limb.RIGHT_ARM)point=Bones.world(patch,limb.end,1).lerp(Bones.world(patch,limb==Limb.LEFT_ARM?"Tool_L":"Tool_R",1),.4);
                    else{Vec3 root=Bones.world(patch,limb.root,1),knee=Bones.world(patch,limb.end,1);point=knee.add(knee.subtract(root).scale(.4));}
                    Vec3 normal=limb==Limb.HEAD?new Vec3(.45,1,.2):new Vec3(limb==Limb.LEFT_ARM || limb==Limb.LEFT_LEG?.55:-.55,-1,.3);
                    if(!SeverEvents.sever(wearer,limb,null,WeaponTrajectory.at(wearer,limb,point,normal,.75)))throw new AssertionError("Partial slice fixture failed");
                }else SeverEvents.sever(wearer,limb,null);
                for(var drop:level.getEntitiesOfClass(SeveredLimb.class,wearer.getBoundingBox().inflate(5),d->wearer.getUUID().equals(d.sourceUuid))){
                    drop.setPos(x,-59.2,0);drop.setDeltaMovement(0,0,0);drop.setNoGravity(true);
                    var saved=new net.minecraft.nbt.CompoundTag();drop.saveWithoutId(saved);saved.putFloat("SpinYaw",0);saved.putFloat("SpinPitch",0);drop.load(saved);
                    for(var viewer:mc.getSingleplayerServer().getPlayerList().getPlayers())viewer.connection.send(new net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket(drop));
                }
            }
            }
            System.out.println("BLOODYSEVER_ARMOR_SCENE_READY: head, both arms, both legs; enchanted trimmed helmet, dyed chest, leggings+boots");
        });
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    static void armorMaskRegression(Minecraft mc){
        var source=EntityType.HUSK.create(mc.level);
        yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer renderer=yesman.epicfight.client.ClientEngine.getInstance().renderEngine.getEntityRenderer(source);
        var mesh=(yesman.epicfight.client.mesh.HumanoidMesh)renderer.getMeshProvider(Bones.patch(source)).get();
        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){
            var original=mesh.getHumanoidArmorModel(slot).get();
            var armor=dev.bloodysever.client.ArmorMeshParts.get(original,Bones.patch(source).getArmature());armor.initialize();
            int before=original.getAllParts().stream().mapToInt(p->p.getVertices().size()).sum();
            int after=armor.getAllParts().stream().mapToInt(p->p.getVertices().size()).sum();
            if(before!=after || armor.getAllParts().stream().anyMatch(p->original.getAllParts().contains(p)))throw new AssertionError("Armor partition lost triangles or shares mutable model parts");
            for(Limb limb:Limb.values())if(limb!=Limb.TORSO && dev.bloodysever.client.LimbArmorRenderer.covers(limb,slot)){
                dev.bloodysever.client.RenderContext.only(limb);dev.bloodysever.client.RenderContext.before(armor);
                try{
                    var allowed=dev.bloodysever.client.ArmorMeshParts.parts(armor,limb);
                    if(allowed.stream().noneMatch(part->!part.isHidden()))throw new AssertionError("Armor mesh has no visible part for "+slot+" / "+limb);
                    if(armor.getAllParts().stream().anyMatch(part->!part.isHidden() && !allowed.contains(part)))
                        throw new AssertionError("Armor rendered geometry outside "+limb);
                }finally{dev.bloodysever.client.RenderContext.after();dev.bloodysever.client.RenderContext.end();}
                if(armor.getAllParts().stream().anyMatch(p->p.isHidden()))throw new AssertionError("Armor visibility leaked into shared model");
            }
        }
        System.out.println("BLOODYSEVER_ARMOR_MASK_TEST_PASS: helmet, left+right sleeves, leggings, boots; no torso or opposite-limb leak");
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void fallbackModelRegression(Minecraft mc){
        for(var type:new EntityType[]{EntityType.COW,EntityType.PIG,EntityType.SHEEP,EntityType.CHICKEN}){
            var entity=(net.minecraft.world.entity.LivingEntity)type.create(mc.level);
            var renderer=(net.minecraft.client.renderer.entity.LivingEntityRenderer)mc.getEntityRenderDispatcher().getRenderer(entity);
            var model=renderer.getModel();var groups=dev.bloodysever.client.VanillaParts.groups(model);
            if(groups.size()!=5)throw new AssertionError("Missing model groups for "+type+": "+groups.keySet());
            double bottom=dev.bloodysever.client.VanillaParts.remainingBottom(model,30);
            if(bottom<=0 || bottom>entity.getType().getDimensions().height)throw new AssertionError("Invalid remaining-body ground offset for "+type+": "+bottom);
            for(var entries:groups.values())for(var entry:entries){var copy=dev.bloodysever.client.VanillaParts.copy(entry.part());if(copy==entry.part())throw new AssertionError("Part snapshot not independent");}
        }
        System.out.println("BLOODYSEVER_FALLBACK_MODEL_TEST_PASS: cow, pig, sheep, chicken; five part groups, body support, independent snapshots");
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void playerRenderingRegression(Minecraft mc){
        var remote=new net.minecraft.client.player.RemotePlayer(mc.level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"SeverRenderQA"));
        remote.setPos(0,-60,1);mc.level.addPlayer(-91234,remote);
        var patch=(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(remote);
        var intact=new yesman.epicfight.api.client.forgeevent.RenderEpicFightPlayerEvent(patch,false);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(intact);
        if(intact.getShouldRender())throw new AssertionError("Intact mining-mode player render changed");
        dev.bloodysever.client.ClientState.receive(new Network.State(remote.getId(),remote.getUUID(),Limb.LEFT_ARM.bit()));
        if(Wounds.mask(remote)!=Limb.LEFT_ARM.bit())throw new AssertionError("Remote player wound synchronization failed");
        var wounded=new yesman.epicfight.api.client.forgeevent.RenderEpicFightPlayerEvent(patch,false);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(wounded);
        if(!wounded.getShouldRender())throw new AssertionError("Wounded mining-mode player bypassed skinned rendering");
        yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer renderer=yesman.epicfight.client.ClientEngine.getInstance().renderEngine.getEntityRenderer(remote);
        var mesh=(yesman.epicfight.api.client.model.SkinnedMesh)renderer.getMeshProvider(Bones.patch(remote)).get();
        mesh.initialize();dev.bloodysever.client.RenderContext.begin(remote);
        dev.bloodysever.client.RenderContext.before(mesh);
        try{
            if(!mesh.getPart("leftArm").isHidden() || !mesh.getPart("leftSleeve").isHidden() || mesh.getPart("rightArm").isHidden())throw new AssertionError("Player skin limb mask incorrect");
        }finally{dev.bloodysever.client.RenderContext.after();dev.bloodysever.client.RenderContext.end();}
        if(mesh.getPart("leftArm").isHidden())throw new AssertionError("Player mask leaked into shared mesh");
        System.out.println("BLOODYSEVER_PLAYER_RENDER_TEST_PASS: remote sync, mining render, arm+sleeve hide, shared mesh restore");
    }
}
