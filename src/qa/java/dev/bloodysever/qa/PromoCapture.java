package dev.bloodysever.qa;

import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.skill.SkillSlots;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Isolated, scripted in-engine footage. Never included in release jars. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PromoCapture {
    static final int[] SCENES=Arrays.stream(System.getProperty("bloodysever.promoScenes","0,1,2,3,4,5,6,7").split(",")).mapToInt(Integer::parseInt).toArray();
    static int stage,age,scene=SCENES[0],sequence; static long started; static boolean recording;
    static ArmorStand camera; static volatile net.minecraft.world.entity.monster.Zombie target;
    static volatile SeveredLimb corpse; static Recorder recorder;
    static final Path OUT=Path.of("E:/workspace/outputs/bloody-sever2-youtube/raw");
    static final String FFMPEG="C:/Users/64656/AppData/Roaming/Python/Python314/site-packages/imageio_ffmpeg/binaries/ffmpeg-win-x86_64-v7.1.exe";

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent ev){
        if(ev.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.promoQA"))return;
        var mc=Minecraft.getInstance(); mc.options.pauseOnLostFocus=false; age++;
        try {
            if(stage==0 && mc.screen!=null && mc.getOverlay()==null){
                Files.createDirectories(OUT);mc.options.renderDistance().set(6);mc.options.simulationDistance().set(5);
                mc.options.framerateLimit().set(90);mc.options.enableVsync().set(false);mc.options.fov().set(60);mc.options.guiScale().set(3);
                var settings=new LevelSettings("Bloody Sever II Showcase",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("Promo-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
            }else if(stage==1 && mc.player!=null && age>70){
                mc.options.hideGui=true;mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                camera=new ArmorStand(mc.level,0,0,0);mc.setCameraEntity(camera);
                mc.getSingleplayerServer().execute(()->build(mc));stage=2;age=0;
            }else if(stage==2 && age>50){
                mc.getSingleplayerServer().execute(()->prepare(mc));stage=3;age=0;
            }else if(stage==3){
                view(mc,0);
                if(age>=40){started=System.nanoTime();recording=true;recorder=null;stage=4;age=0;System.out.println("PROMO_START scene="+scene);}
            }else if(stage==4){
                double t=(System.nanoTime()-started)/1e9;view(mc,t);
                if(scene==9 && age==20)capAudit(mc);
                if(scene==9 && (age==75 || age==180))net.minecraft.client.Screenshot.grab(mc.gameDirectory,age==75?"caps216-overview.png":"caps216-closeup.png",mc.getMainRenderTarget(),m->{});
                if(scene==9 && age==220){if(dev.bloodysever.client.SliceRenderer.frozenCacheHits<1)throw new AssertionError("Frozen cut faces were rebuilt every frame");System.out.println("CUT_CAP_FROZEN_CACHE_PASS hits="+dev.bloodysever.client.SliceRenderer.frozenCacheHits);}
                if((scene<=1 || scene==7) && target!=null && mc.level.getEntity(target.getId()) instanceof net.minecraft.world.entity.LivingEntity enemy){
                    var look=enemy.getEyePosition().subtract(mc.player.getEyePosition());float yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));float pitch=(float)-Math.toDegrees(Math.atan2(look.y,Math.sqrt(look.x*look.x+look.z*look.z)));mc.player.setYRot(yaw);mc.player.setYHeadRot(yaw);mc.player.setXRot(pitch);
                    if(age%2==0)mc.getSingleplayerServer().execute(()->faceEnemy(mc.getSingleplayerServer().overworld().players().get(0),target));
                }
                if(scene==6 && age==2){mc.options.hideGui=false;mc.setScreen(new dev.bloodysever.client.SeverConfigScreen(null));}
                if(scene==6 && (age==25 || age==95 || age==165)){
                    int presses=age==25?5:1;
                    for(int i=0;i<presses;i++)mc.screen.children().stream().filter(c->c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tr && tr.getKey().equals("config.bloodysever.next")).map(c->(net.minecraft.client.gui.components.Button)c).findFirst().ifPresent(b->b.onPress());
                }
                if(scene<=1 || scene==7){if(age==25 || age==90 || age==155 || age==220)mc.getSingleplayerServer().execute(()->attack(mc));}
                if((scene<=1 || scene==7) && (age==65 || age==130 || age==195 || age==255))mc.getSingleplayerServer().execute(()->report(mc));
                if(scene==4 && age%20==0)mc.getSingleplayerServer().execute(()->{for(int x=5;x<=8;x++)for(int z=3;z<=7;z++)BloodEffects.touch(mc.getSingleplayerServer().overworld(),new BlockPos(x,-61,z),0xA50916,2);});
                if(scene==2 && age==30)mc.getSingleplayerServer().execute(()->split(mc));
                if(scene==5 && (age==45 || age==125))mc.getSingleplayerServer().execute(()->recut(mc,age>100));
                if(scene==8 && age==45)mc.getSingleplayerServer().execute(()->foldedCut(mc));
                if(t>=13){recording=false;if(recorder!=null)recorder.finish();recorder=null;
                    mc.setScreen(null);mc.options.hideGui=true;System.out.println("PROMO_END scene="+scene);
                    if(++sequence>=SCENES.length){stage=5;age=0;}else{scene=SCENES[sequence];stage=2;age=0;}
                }
            }else if(stage==5 && age>40){mc.stop();}
        }catch(Exception ex){ex.printStackTrace();recording=false;mc.stop();}
    }
    static void build(Minecraft mc){
        var config=com.electronwill.nightconfig.core.CommentedConfig.inMemory();SeverConfig.SPEC.correct(config);SeverConfig.SPEC.setConfig(config);
        var s=mc.getSingleplayerServer();var l=s.overworld();l.setDayTime(4000);l.setWeatherParameters(100000,0,false,false);
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,s);l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,s);
        var rnd=new Random(12);
        for(int x=-22;x<=22;x++)for(int z=-18;z<=22;z++)l.setBlockAndUpdate(new BlockPos(x,-61,z),(rnd.nextInt(7)==0?Blocks.MOSSY_STONE_BRICKS:rnd.nextInt(4)==0?Blocks.CRACKED_STONE_BRICKS:Blocks.STONE_BRICKS).defaultBlockState());
        for(int x=-12;x<=12;x++)for(int y=-60;y<=-55;y++)if(y<-57 || Math.abs(x)>8 || Math.abs(x)%5<2)l.setBlockAndUpdate(new BlockPos(x,y,10),(y%3==0?Blocks.MOSSY_STONE_BRICKS:Blocks.STONE_BRICKS).defaultBlockState());
        for(int x:new int[]{-10,10})for(int z:new int[]{-8,0,8}){
            for(int y=-60;y<-53;y++)l.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.POLISHED_ANDESITE.defaultBlockState());
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)l.setBlockAndUpdate(new BlockPos(x+dx,-54,z+dz),Blocks.STONE_BRICK_SLAB.defaultBlockState());
        }
        for(int x:new int[]{-15,15})for(int z:new int[]{-12,4,17}){
            for(int y=-60;y<-53;y++)l.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.OAK_LOG.defaultBlockState());
            for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++)for(int dy=0;dy<3;dy++)if(dx*dx+dz*dz<11)l.setBlockAndUpdate(new BlockPos(x+dx,-54+dy,z+dz),Blocks.OAK_LEAVES.defaultBlockState());
        }
        for(int x=5;x<=8;x++)for(int z=3;z<=7;z++){l.setBlockAndUpdate(new BlockPos(x,-63,z),Blocks.STONE_BRICKS.defaultBlockState());for(int y=-62;y<=-61;y++)l.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());}
    }
    static void prepare(Minecraft mc){
        var l=mc.getSingleplayerServer().overworld();var all=new ArrayList<Entity>();l.getAllEntities().forEach(all::add);for(var e:all)if(!(e instanceof net.minecraft.world.entity.player.Player))e.discard();
        SeverConfig.detailOptions().forEach(v->v.set(scene==4));SeverConfig.CHANCE.set(1.0);SeverConfig.DAMAGE.set(0.0);SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(true);SeverConfig.SCREEN_BLOOD.set(false);SeverConfig.MAX_BLOOD.set(240);SeverConfig.MAX_DECALS.set(300);SeverConfig.LIMB_LIFETIME.set(2400);SeverConfig.BLEED_TICKS.set(1200);
        SeverConfig.ENTITY_BLOOD.set(true);
        var p=l.players().get(0);p.teleportTo(l,0,-60,0,0,25);p.setDeltaMovement(Vec3.ZERO);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
        var pp=(yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(p);pp.toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,true);yesman.epicfight.world.capabilities.EpicFightCapabilities.getItemStackCapability(p.getMainHandItem()).changeWeaponInnateSkill(pp,p.getMainHandItem());
        target=mob(l,0,1.5);
        if(scene<=1 || scene==7){faceEnemy(p,target);p.teleportTo(l,p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot());}
        if(scene==1 || scene==2)target.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
        if(scene==2 || scene==3 || scene==4){p.teleportTo(l,-5,-60,-4,0,0);}
        if(scene==3 || scene==4){SeverEvents.sever(target,Limb.LEFT_ARM,null);decorate(l);}
        if(scene==5){p.teleportTo(l,-5,-60,-4,0,0);corpse=Corpses.create(target,Bones.patch(target),Map.of(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET)),0);l.addFreshEntity(corpse);target.discard();}
        if(scene==8){
            p.teleportTo(l,-5,-60,-4,0,0);corpse=Corpses.create(target,Bones.patch(target),Map.of(),0);var arm=Bones.patch(target).getArmature();
            for(int i=0;i<corpse.frozen.length;i++)corpse.frozen[i]=yesman.epicfight.api.utils.math.OpenMatrix4f.invert(arm.searchJointById(i).getToOrigin(),null);
            int lower=arm.searchJointByName(Limb.LEFT_LEG.end).getId();
            corpse.frozen[lower]=yesman.epicfight.api.utils.math.OpenMatrix4f.mulMatrices(yesman.epicfight.api.utils.math.OpenMatrix4f.createTranslation(0,.375F,0),yesman.epicfight.api.utils.math.OpenMatrix4f.createRotatorDeg(130,new yesman.epicfight.api.utils.math.Vec3f(1,0,0)),yesman.epicfight.api.utils.math.OpenMatrix4f.createTranslation(0,-.375F,0),corpse.frozen[lower]);
            RigidBody.configure(corpse,arm);l.addFreshEntity(corpse);target.discard();SeverConfig.MULTI_CUTS.set(false);
        }
        if(scene==9){
            p.teleportTo(l,-8,-60,-4,0,0);target.setPos(-12,-60,-2);SeverConfig.MAX_BLOOD.set(0);SeverConfig.MAX_DECALS.set(0);SeverConfig.ENTITY_BLOOD.set(false);
            for(int i=0;i<6;i++){
                double x=(i%3-1)*3,z=3+(i/3)*3;var owner=mob(l,x,z);Limb region=i==2?Limb.LEFT_LEG:i==3?Limb.LEFT_ARM:i==4?Limb.HEAD:Limb.TORSO;
                double height=i==0?1.125:i==1?1.25:i==2?.375:i==3?1.125:i==4?1.75:1.125;
                if(i==5 || i==3)owner.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
                Vec3 normal=i==1?new Vec3(.65,1,.3).normalize():new Vec3(0,1,0);SeverConfig.MULTI_CUTS.set(i<2 || i==5);
                if(!SeverEvents.sever(owner,region,null,WeaponTrajectory.at(owner,region,owner.position().add(0,height,0),normal,.5)))throw new AssertionError("Cap fixture cut failed "+i);
                for(var part:l.getEntitiesOfClass(SeveredLimb.class,owner.getBoundingBox().inflate(5),e->owner.getUUID().equals(e.sourceUuid))){part.setNoGravity(true);part.setDeltaMovement(Vec3.ZERO);part.angularVelocity=Vec3.ZERO;part.restTicks=100;part.setPos(part.position().add(.85,0,.25));}
            }
        }
        System.out.println("PROMO_PREPARED scene="+scene);
    }
    static net.minecraft.world.entity.monster.Zombie mob(net.minecraft.server.level.ServerLevel l,double x,double z){var zmb=EntityType.HUSK.create(l);zmb.setPos(x,-60,z);zmb.setNoAi(true);zmb.setSilent(true);zmb.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);zmb.setHealth(1000);l.addFreshEntity(zmb);return zmb;}
    static void faceEnemy(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.entity.LivingEntity enemy){if(enemy==null)return;var d=enemy.getEyePosition().subtract(p.getEyePosition());float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z)),pitch=(float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z)));p.setYRot(yaw);p.setYHeadRot(yaw);p.setXRot(pitch);}
    static void attack(Minecraft mc){
        var l=mc.getSingleplayerServer().overworld();if(target!=null)target.discard();target=mob(l,0,1.6);
        int k=Math.max(0,(age-25)/65)+(scene==1?4:scene==7?8:0);
        if(k%3==0)target.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
        if(k%3==1)target.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
        String[] weapons={"minecraft:diamond_sword","minecraft:diamond_axe","epicfight:iron_greatsword","epicfight:iron_longsword","epicfight:iron_tachi","minecraft:iron_sword","minecraft:iron_axe","epicfight:iron_greatsword","epicfight:iron_longsword","epicfight:iron_tachi","minecraft:diamond_sword","epicfight:uchigatana"};
        var a=yesman.epicfight.gameasset.Animations.class;
        String[] moves={"SWORD_AUTO1","AXE_AUTO1","GREATSWORD_AUTO2","LONGSWORD_AUTO2","TACHI_AUTO2","SWORD_AUTO2","AXE_AUTO2","GREATSWORD_AUTO1","LONGSWORD_AUTO3","TACHI_AUTO3","SWORD_DASH","SWORD_AUTO3"};
        var p=l.players().get(0);p.setDeltaMovement(Vec3.ZERO);p.setSprinting(false);
        float[] pitch={23,40,22,20,38,25,30,42,25,38,28,0};float[] yaw={-14,0,12,0,0,14,-14,0,12,0,-12,0};
        var look=target.getEyePosition().subtract(new Vec3(0,-60+p.getEyeHeight(),0));yaw[k]=(float)Math.toDegrees(Math.atan2(-look.x,look.z));pitch[k]=(float)-Math.toDegrees(Math.atan2(look.y,Math.sqrt(look.x*look.x+look.z*look.z)));
        p.teleportTo(l,0,-60,0,yaw[k],pitch[k]);p.setYHeadRot(yaw[k]);
        var item=net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(weapons[k]));if(item==null || item==Items.AIR)throw new IllegalStateException("Missing showcase weapon "+weapons[k]);
        p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));var pp=(yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(p);
        var cap=yesman.epicfight.world.capabilities.EpicFightCapabilities.getItemStackCapability(p.getMainHandItem());cap.changeWeaponInnateSkill(pp,p.getMainHandItem());pp.setAttackTarget(target);
        SeverConfig.MULTI_CUTS.set(true);SeverConfig.AIM_ASSIST.set(false);
        try{if(k==11){pp.getSkill(SkillSlots.WEAPON_PASSIVE).getDataManager().setData(yesman.epicfight.skill.SkillDataKeys.SHEATH.get(),false);((yesman.epicfight.skill.weaponinnate.BattojutsuSkill)pp.getSkill(SkillSlots.WEAPON_INNATE).getSkill()).playSkillAnimation(pp);}else pp.playAnimationSynchronized((yesman.epicfight.api.animation.AnimationManager.AnimationAccessor<? extends yesman.epicfight.api.animation.types.StaticAnimation>)a.getField(moves[k]).get(null),0);}catch(ReflectiveOperationException ex){throw new RuntimeException(ex);}
        System.out.println("PROMO_REAL_SKILL scene="+scene+" tick="+age+" weapon="+weapons[k]+" move="+moves[k]+" pitch="+pitch[k]);
    }
    static void report(Minecraft mc){
        var l=mc.getSingleplayerServer().overworld();var parts=l.getEntitiesOfClass(SeveredLimb.class,target.getBoundingBox().inflate(10),e->target.getUUID().equals(e.sourceUuid));
        var patch=Bones.patch(target);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);var blocked=new MaterialConnections.Blocks(0,0);
        for(var op:CutHistory.get(target))blocked=blocked.plus(MaterialConnections.blocked(CutMesh.planes(op,arm,poses),arm,poses,false));
        var groups=MaterialConnections.segmentGroups(CutVolumes.remaining(target),blocked.attachments(),blocked.bends());
        if(groups.size()!=1 || parts.stream().anyMatch(p->p.corpseCuts!=0))throw new AssertionError("Actual attack left disconnected living material or recut its own fragments: "+groups);
        var recordingPlayer=l.players().get(0);double headAim=recordingPlayer.getLookAngle().dot(target.getEyePosition().subtract(recordingPlayer.getEyePosition()).normalize());if(headAim<.97)throw new AssertionError("Recording player is not looking toward enemy head: "+headAim);
        System.out.println("PROMO_PHYSICAL_VALIDATION_PASS scene="+scene+" head_aim="+headAim+" no_floating_segments no_same_swing_recuts");
        System.out.println("PROMO_VARIETY_RESULT scene="+scene+" tick="+age+" health="+target.getHealth()+" regions="+CutHistory.get(target).stream().map(o->o.planes().keySet()+" orphanSegments="+o.detachedSegments()).toList()+" pieces="+parts.stream().map(p->"mask="+p.segmentMask+",volume="+CutBalance.volume(CorpseCuts.faces(p,CorpseCuts.armature(p)))).toList());
    }
    static void foldedCut(Minecraft mc){
        var arm=CorpseCuts.armature(corpse);var skin=yesman.epicfight.api.utils.math.OpenMatrix4f.mul(corpse.frozen[arm.searchJointByName(Limb.LEFT_LEG.root).getId()],arm.searchJointByName(Limb.LEFT_LEG.root).getToOrigin(),null);
        var plane=new PlanarCut.Plane(yesman.epicfight.api.utils.math.OpenMatrix4f.transform(skin,new Vec3(0,.68,0)),WeaponSlice.direction(skin,new Vec3(0,-1,0)));
        var next=CorpseCuts.dissect(corpse,Limb.LEFT_LEG,plane,true);if(next==null || CorpseCuts.faces(next,arm).stream().anyMatch(f->f.segment()==BodySegments.bit(Limb.LEFT_LEG,1)))throw new AssertionError("Floating retained shin in actual client scene");
        System.out.println("SEGMENT_CLIENT_FOLDED_PASS lower_shin_removed_from_retained_body");corpse=next;
    }
    @SuppressWarnings({"rawtypes","unchecked"}) static void capAudit(Minecraft mc){
        var owner=(net.minecraft.world.entity.LivingEntity)mc.level.getEntity(target.getId());var patch=Bones.patch(owner);var arm=patch.getArmature();
        yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer renderer=yesman.epicfight.client.ClientEngine.getInstance().renderEngine.getEntityRenderer(owner);
        var mesh=(yesman.epicfight.api.client.model.SkinnedMesh)renderer.getMeshProvider(patch).get();var poses=new yesman.epicfight.api.utils.math.OpenMatrix4f[arm.getJointNumber()];
        for(int i=0;i<poses.length;i++)poses[i]=yesman.epicfight.api.utils.math.OpenMatrix4f.invert(arm.searchJointById(i).getToOrigin(),null);
        var hidden=new IdentityHashMap<yesman.epicfight.api.client.model.MeshPart,Boolean>();for(var part:mesh.getAllParts()){hidden.put(part,part.isHidden());part.setHidden(false);}
        var skin=dev.bloodysever.client.SliceRenderer.geometry(mesh,arm,poses);hidden.forEach(yesman.epicfight.api.client.model.MeshPart::setHidden);
        for(int i=0;i<6;i++){
            double y=i==0?.375:i==1?1.125:i==2?1.5:i==3?1.75:i==4?1.1:.5;Vec3 n=i<4?new Vec3(0,1,0):new Vec3(.7,1,.3).normalize();var plane=new PlanarCut.Plane(new Vec3(0,y,0),n);var planes=new EnumMap<Limb,PlanarCut.Plane>(Limb.class);for(var l:Limb.values())planes.put(l,plane);
            for(boolean positive:new boolean[]{false,true}){var out=CutMesh.clipForRender(skin,planes,positive,true);var capFaces=out.stream().filter(CutMesh.Face::cap).toList();double area=capFaces.stream().mapToDouble(f->{var t=f.triangle();return t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2;}).sum();if(area<1E-5)throw new AssertionError("Actual Husk skin has no blood seal case="+i+" positive="+positive);
                int coveredEdges=0;for(var face:skin){var t=face.triangle();var distances=List.of(plane.distance(t.a().point()),plane.distance(t.b().point()),plane.distance(t.c().point()));if(distances.stream().noneMatch(d->d>1E-6) || distances.stream().noneMatch(d->d<-1E-6))continue;var edge=PlanarCut.intersection(t.a(),t.b(),t.c(),plane);if(edge==null)continue;var center=edge.a().lerp(edge.b(),.5);if(capFaces.stream().noneMatch(f->MaterialConnections.distance(center,f.triangle())<1E-8))throw new AssertionError("Unsealed actual skin contour case="+i+" positive="+positive);coveredEdges++;}
                System.out.println("CUT_CAP_ACTUAL_MESH_PASS case="+i+" positive="+positive+" area="+area+" coveredEdges="+coveredEdges);}
        }
        if(mc.getResourceManager().getResource(new net.minecraft.resources.ResourceLocation(BloodySever.ID,"textures/entity/cut.png")).isEmpty())throw new AssertionError("Blood cap texture missing");
    }
    static void split(Minecraft mc){
        var l=mc.getSingleplayerServer().overworld();var slice=WeaponTrajectory.at(target,Limb.LEFT_LEG,target.position().add(0,.42,0),new Vec3(0,-1,0),.5);SeverEvents.sever(target,Limb.LEFT_LEG,null,slice);
        var parts=l.getEntitiesOfClass(SeveredLimb.class,target.getBoundingBox().inflate(5),e->e.sourceUuid.equals(target.getUUID()));for(int i=0;i<parts.size();i++)parts.get(i).setDeltaMovement(i%2==0?-.16:.16,.18,-.04);
        System.out.println("PROMO_PHYSICS pieces="+parts.size());
    }
    static void decorate(net.minecraft.server.level.ServerLevel l){
        for(int i=0;i<24;i++){double x=-3.3+(i%8)*.92,y=-56.4-(i/8)*.9;var d=new BloodDecal(BloodySever.DECAL.get(),l);d.support=BlockPos.containing(x,y,10);d.surface=new AABB(d.support);d.face=Direction.NORTH;d.seed=i;d.setPos(x,y,9.998);l.addFreshEntity(d);}
        for(int i=0;i<10;i++){Vec3 pt=new Vec3(-1+i*.3,-60,3+(i%2)*.22);BloodDecal.impact(l,new BlockHitResult(pt,Direction.UP,BlockPos.containing(pt.add(0,-.1,0)),false),.18F,new Vec3(.2,-.3,0),target);}
        for(int i=0;i<5;i++){Vec3 pt=new Vec3(-1+i*.5,-58.5,10);BloodDecal.impact(l,new BlockHitResult(pt,Direction.NORTH,BlockPos.containing(pt),false),.23F,new Vec3(.1,-.1,.5),target);}
        if(scene==4){for(int i=0;i<15;i++)BloodEffects.touch(l,new BlockPos(6,-61,5),0xA50916,1);BloodStains.add(target,target.position().add(0,1.25,-.22),new Vec3(0,0,-1),new Vec3(.6,-.1,.1));}
    }
    static void recut(Minecraft mc,boolean second){
        if(corpse==null)return;var arm=CorpseCuts.armature(corpse);var region=second?Limb.TORSO:Limb.HEAD;var joint=arm.searchJointByName(region.root);var point=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(joint.getToOrigin(),new Vec3(0,second?1.1:1.8,0));
        var plane=CutHistory.plane(new WeaponSlice(region.root,point,WeaponSlice.direction(joint.getToOrigin(),new Vec3(0,1,0)),0),arm,corpse.frozen);var result=CorpseCuts.dissect(corpse,region,plane,true);if(result!=null)corpse=result;System.out.println("PROMO_CORPSE_CUT success="+(result!=null));
    }
    static void view(Minecraft mc,double t){
        if(camera==null)return;double x,y,z,tx=0,ty=-59.2,tz=1.5;
        if(scene==0 || scene==1 || scene==7){double a=.65+t*.035;x=5.0*Math.cos(a);z=1.4-5.0*Math.sin(a);y=-57.6;ty=-58.3;}
        else if(scene==2){x=2.1-t*.035;z=-.5;y=-58.5;ty=-59.7;tz=1.5;}
        else if(scene==3){x=-1.5+t*.16;z=5.7;y=-56.8;tx=0;ty=-57.4;tz=10;}
        else if(scene==4){if(t<6){x=2-t*.12;z=5.7;y=-57;tx=0;ty=-58.4;tz=10;}else{x=5;z=.5;y=-56.6;tx=6.4;ty=-61;tz=5;}}
        else if(scene==5){x=2.4;z=-.5+t*.035;y=-58.0;ty=-59.6;}
        else if(scene==8){x=2.7;z=-.4;y=-58.1;ty=-59.1;}
        else if(scene==9){if(t<6){x=7;z=-2;y=-53.8;tx=0;ty=-59;tz=4.3;}else{x=-.5;z=.3;y=-57.1;tx=0;ty=-59;tz=3;}}
        else{x=4;z=-4;y=-56.5;}
        double dx=tx-x,dy=ty-y,dz=tz-z;float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz)),pitch=(float)-Math.toDegrees(Math.atan2(dy,Math.sqrt(dx*dx+dz*dz)));
        camera.setPos(x,y-camera.getEyeHeight(),z);camera.xo=x;camera.yo=camera.getY();camera.zo=z;camera.setYRot(yaw);camera.yRotO=yaw;camera.yHeadRot=yaw;camera.yHeadRotO=yaw;camera.yBodyRot=yaw;camera.yBodyRotO=yaw;camera.setXRot(pitch);camera.xRotO=pitch;
    }
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent ev){
        if(!Boolean.getBoolean("bloodysever.promoQA") || ev.phase!=TickEvent.Phase.END || !recording)return;
        try{var mc=Minecraft.getInstance();int n=(int)((System.nanoTime()-started)*30/1_000_000_000L);if(recorder!=null && n<=recorder.lastSample)return;
            if(recorder==null)recorder=new Recorder(mc.getMainRenderTarget().width,mc.getMainRenderTarget().height,scene);
            if(recorder.queue.remainingCapacity()==0)return;
            var img=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget());recorder.lastSample=n;recorder.queue.add(new Frame(n,img));
        }catch(Exception ex){throw new RuntimeException(ex);}
    }
    record Frame(int index,com.mojang.blaze3d.platform.NativeImage image){}
    static final class Recorder {
        final ArrayBlockingQueue<Frame> queue=new ArrayBlockingQueue<>(4);final Thread worker;final Process process;volatile boolean done;int lastSample=-1;
        Recorder(int w,int h,int scene)throws Exception{
            this(w,h,scene,OUT);
        }
        Recorder(int w,int h,int scene,Path folder)throws Exception{
            Files.createDirectories(folder);
            process=new ProcessBuilder(FFMPEG,"-y","-hide_banner","-loglevel","warning","-f","rawvideo","-pixel_format","rgba","-video_size",w+"x"+h,"-framerate","30","-i","pipe:0","-an","-vf","scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080","-c:v","libx264","-preset","ultrafast","-crf","18","-pix_fmt","yuv420p",folder.resolve("scene-"+scene+".mp4").toString()).redirectError(folder.resolve("encode-"+scene+".log").toFile()).start();
            worker=new Thread(()->{try(var out=process.getOutputStream()){int written=0;byte[] previous=null;while(!done || !queue.isEmpty()){var f=queue.poll(100,TimeUnit.MILLISECONDS);if(f==null)continue;int[] pixels=f.image.getPixelsRGBA();f.image.close();byte[] bytes=new byte[pixels.length*4];ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(pixels);while(written<f.index){out.write(previous==null?bytes:previous);written++;}out.write(bytes);written++;previous=bytes;}System.out.println("PROMO_FRAMES scene="+scene+" frames="+written);}catch(Exception e){e.printStackTrace();}},"Promo encoder");worker.start();
        }
        void finish()throws Exception{done=true;worker.join(15000);if(worker.isAlive())throw new IllegalStateException("Encoder stalled");if(!process.waitFor(20,TimeUnit.SECONDS) || process.exitValue()!=0)throw new IllegalStateException("Encoder failed");}
    }
}
