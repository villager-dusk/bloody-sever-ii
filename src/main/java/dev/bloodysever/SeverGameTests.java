package dev.bloodysever;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class SeverGameTests {
    @BeforeBatch(batch="defaultBatch")
    public static void useIsolatedConfig(net.minecraft.server.level.ServerLevel level){
        // Tests mutate settings repeatedly; asynchronous file autosave can race
        // on Windows. Gameplay/persistence still use Forge's normal file config.
        var config=com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        SeverConfig.SPEC.correct(config);SeverConfig.SPEC.setConfig(config);
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void detachedArmorSnapshotsSurviveSaveAndSpawn(GameTestHelper h){
        var victim=zombie(h,2);
        var helmet=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET);
        helmet.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION,3);
        helmet.getOrCreateTag().putString("SnapshotMarker","helmet-at-cut");
        victim.setItemSlot(EquipmentSlot.HEAD,helmet);
        victim.setItemSlot(EquipmentSlot.CHEST,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_CHESTPLATE));
        victim.setItemSlot(EquipmentSlot.LEGS,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
        victim.setItemSlot(EquipmentSlot.FEET,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_BOOTS));
        h.runAtTickTime(5,()->{
            var drop=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());
            drop.initialize(victim,Limb.HEAD,Bones.world(Bones.patch(victim),"Head",1),new Vec3(0,1,0));
            h.assertTrue(drop.armor.size()==4,"Missing armor slots in snapshot");
            helmet.getOrCreateTag().putString("SnapshotMarker","changed-after-cut");
            victim.setItemSlot(EquipmentSlot.HEAD,net.minecraft.world.item.ItemStack.EMPTY);
            h.assertTrue("helmet-at-cut".equals(drop.armor.get(EquipmentSlot.HEAD).getTag().getString("SnapshotMarker")),"Limb shares mutable equipment with wearer");
            var saved=new CompoundTag();drop.saveWithoutId(saved);
            var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(saved);
            var data=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try{
                drop.writeSpawnData(data);var client=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());client.readSpawnData(data);
                for(var slot:drop.armor.keySet()){
                    h.assertTrue(net.minecraft.world.item.ItemStack.matches(drop.armor.get(slot),restored.armor.get(slot)),"Armor NBT changed in save: "+slot);
                    h.assertTrue(net.minecraft.world.item.ItemStack.matches(drop.armor.get(slot),client.armor.get(slot)),"Armor NBT changed in spawn data: "+slot);
                }
            }finally{data.release();}
            saved.remove("Armor");restored.load(saved);h.assertTrue(restored.armor.isEmpty(),"Old saves retained stale armor");
            h.assertTrue(victim.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),"Snapshot restored or duplicated equipment on wearer");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void selfCutCommandAndPlayerBleedAcceptNullEncodeId(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setPos(h.absoluteVec(new Vec3(2,2,2)));
        h.runAtTickTime(5,()->{
            h.assertTrue(player.getEncodeId()==null,"Regression must exercise a player with null encode ID");
            h.assertTrue("player".equals(Blood.ownerKey(player)),"Player blood identity not normalized");
            h.assertFalse(java.util.List.of("minecraft:cow").contains(Blood.ownerKey(player)),"Immutable blacklist rejected player identifier");
            var commands=h.getLevel().getServer().getCommands();
            commands.performPrefixedCommand(player.createCommandSourceStack().withPermission(4),"bloodysever cut @s left_arm");
            h.assertTrue(Wounds.mask(player)==Limb.LEFT_ARM.bit(),"Self cut command failed");
            player.tickCount=4;
            SeverEvents.tick(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
            player.tickCount=8;
            SeverEvents.tick(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(player));
            h.assertTrue(Wounds.until(player,Limb.LEFT_ARM)>h.getLevel().getGameTime(),"Self cut lost bleed timer");
            commands.performPrefixedCommand(player.createCommandSourceStack().withPermission(4),"bloodysever heal @s");
            h.assertTrue(Wounds.mask(player)==0,"Self heal command failed");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void leglessTorsoLowersAndRestoresCollision(GameTestHelper h){
        var victim=zombie(h,2);
        h.runAtTickTime(5,()->{
            float originalHeight=victim.getBbHeight(),eye=victim.getEyeHeight();
            double feet=victim.getY();Vec3 head=Bones.world(Bones.patch(victim),"Head",1);
            h.assertTrue(SeverEvents.sever(victim,Limb.LEFT_LEG,null),"First leg cut failed");
            h.assertTrue(BodySupport.drop(victim)==0,"One remaining leg must still support body");
            h.assertTrue(SeverEvents.sever(victim,Limb.RIGHT_LEG,null),"Second leg cut failed");
            h.assertTrue(Math.abs(BodySupport.drop(victim)-.75)<.001,"Legless torso not lowered to floor");
            h.assertTrue(Math.abs(victim.getBbHeight()-(originalHeight-.75))<.001,"Collision box still includes removed legs");
            h.assertTrue(Math.abs(victim.getEyeHeight()-(eye-.75))<.001,"Eye height not lowered with torso");
            h.assertTrue(Math.abs(victim.getY()-feet)<.001,"Grounded entity feet moved underground");
            Vec3 lowered=Bones.world(Bones.patch(victim),"Head",1);
            h.assertTrue(Math.abs(head.y-lowered.y-.75)<.001,"Bone and blood positions did not follow torso");
            Wounds.clear(victim);
            h.assertTrue(Math.abs(victim.getBbHeight()-originalHeight)<.001 && BodySupport.drop(victim)==0,"Healing did not restore original dimensions");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=35)
    public static void patchlessCowSupportsPartsBleedingAndSave(GameTestHelper h){
        var cow=h.spawn(EntityType.COW,2,2,2);cow.setNoAi(true);cow.setNoGravity(true);
        h.runAtTickTime(5,()->{
            h.assertTrue(Bones.patch(cow)==null,"Fallback regression requires a genuinely patchless cow");
            h.assertTrue(Bones.supported(cow),"Ordinary quadruped without EF patch not supported");
            for(Limb l:new Limb[]{Limb.LEFT_ARM,Limb.RIGHT_ARM,Limb.LEFT_LEG,Limb.RIGHT_LEG})h.assertTrue(SeverEvents.sever(cow,l,null),"Patchless limb failed: "+l);
            h.assertTrue(BodySupport.drop(cow)>0,"Quadruped without all four support legs remained floating");
            var drops=h.getLevel().getEntitiesOfClass(SeveredLimb.class,cow.getBoundingBox().inflate(6),l->cow.getUUID().equals(l.sourceUuid));
            h.assertTrue(drops.size()==4 && drops.stream().allMatch(l->l.vanillaFallback),"Patchless dropped parts not spawned");
            var saved=new CompoundTag();drops.get(0).saveWithoutId(saved);
            var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(saved);
            h.assertTrue(restored.vanillaFallback && restored.limb==drops.get(0).limb && restored.sourceType.equals(EntityType.getKey(EntityType.COW)),"Patchless render profile lost in save/spawn data");
            h.assertTrue(Wounds.until(cow,Limb.LEFT_ARM)>h.getLevel().getGameTime(),"Patchless wound has no bleed timer");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=40)
    public static void survivalPlayerDamageSeversAndRespawnClears(GameTestHelper h){
        var attacker=h.makeMockSurvivalPlayer();
        var victim=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"SeverVictimQA")){
            @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source){return false;}
            @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other){return true;}
        };
        net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(net.minecraft.server.level.ServerPlayer.class,victim,0,"f_8921_");
        attacker.setPos(h.absoluteVec(new Vec3(2,2,5)));
        victim.setPos(h.absoluteVec(new Vec3(2,2,2)));
        attacker.setItemSlot(EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);victim.setHealth(200);
        h.runAtTickTime(5,()->{
            boolean oldPlayers=SeverConfig.PLAYERS.get();double oldChance=SeverConfig.CHANCE.get();
            try{
                SeverConfig.CHANCE.set(1.0);
                h.assertTrue(Bones.supported(attacker) && Bones.supported(victim),"Players must have supported Epic Fight skeletons");
                aimAt(attacker,Bones.world(Bones.patch(victim),"Head",1).add(0,.25,0));
                SeverConfig.PLAYERS.set(false);
                h.assertTrue(victim.hurt(victim.damageSources().playerAttack(attacker),1),"Survival player did not receive real damage");
                h.assertTrue(Wounds.mask(victim)==0,"Disabled player dismemberment was ignored");
                victim.invulnerableTime=0;SeverConfig.PLAYERS.set(true);
                h.assertTrue(victim.hurt(victim.damageSources().playerAttack(attacker),1),"Second survival-player hit failed");
                h.assertTrue(Wounds.mask(victim)==Limb.HEAD.bit(),"Real player damage did not trigger aimed head sever");
                h.assertTrue(h.getLevel().getEntitiesOfClass(SeveredLimb.class,victim.getBoundingBox().inflate(5),l->victim.getUUID().equals(l.sourceUuid)).size()==1,"Player limb entity missing or duplicated");
                SeverEvents.respawn(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(victim,false));
                h.assertTrue(Wounds.mask(victim)==0,"Player respawn did not restore missing anatomy");
                h.succeed();
            }finally{SeverConfig.PLAYERS.set(oldPlayers);SeverConfig.CHANCE.set(oldChance);}
        });
    }
    @GameTest(template="empty",timeoutTicks=20)
    public static void playerWoundPacketRetainsIdentityAndMask(GameTestHelper h){
        var uuid=java.util.UUID.randomUUID();var state=new Network.State(27,uuid,31);
        var buffer=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try{
            Network.State.encode(state,buffer);var received=Network.State.decode(buffer);
            h.assertTrue(received.id()==27 && received.uuid().equals(uuid) && received.mask()==31,"Player wound identity or anatomy lost over network");
        }finally{buffer.release();}h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=60)
    public static void movingPlayerPushesLimbThenFrictionStopsIt(GameTestHelper h){
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)h.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var limb=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());
        limb.setPos(h.absoluteVec(new Vec3(2.5,2,3.5)));h.getLevel().addFreshEntity(limb);
        var player=h.makeMockPlayer();
        double[] start=new double[2];
        h.runAtTickTime(5,()->{
            limb.setDeltaMovement(Vec3.ZERO);
            player.setPos(limb.position().add(-.36,0,0));
            limb.interactWithPlayer(player);
            h.assertTrue(limb.getDeltaMovement().lengthSqr()==0,"First sample or idle contact pushed limb");
            player.setPos(player.position().add(.09,0,0));limb.interactWithPlayer(player);
            h.assertTrue(limb.getDeltaMovement().x>.05,"Walking into limb did not transfer momentum");
            Vec3 pushed=limb.getDeltaMovement();limb.interactWithPlayer(player);
            h.assertTrue(limb.getDeltaMovement().equals(pushed),"Stationary player kept injecting momentum");
            player.setPos(player.position().add(-.09,0,0));limb.interactWithPlayer(player);
            h.assertTrue(limb.getDeltaMovement().equals(pushed),"Walking away pulled limb backwards");
            start[0]=limb.getX();start[1]=limb.getDeltaMovement().horizontalDistanceSqr();
        });
        h.runAtTickTime(15,()->h.assertTrue(limb.getX()>start[0]+.1,"Pushed limb did not actually move in world"));
        h.runAtTickTime(45,()->{
            h.assertTrue(limb.getDeltaMovement().horizontalDistanceSqr()<start[1]*.1,"Ground friction failed to settle limb");
            h.assertTrue(limb.onGround(),"Limb fell through solid floor");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=20)
    public static void detachedLimbCollidesWithWall(GameTestHelper h){
        h.setBlock(4,2,3,net.minecraft.world.level.block.Blocks.STONE);
        var limb=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());
        limb.setPos(h.absoluteVec(new Vec3(2.5,2,3.5)));
        limb.move(MoverType.SELF,new Vec3(5,0,0));
        double wall=h.absolutePos(new net.minecraft.core.BlockPos(4,2,3)).getX();
        h.assertTrue(limb.getBoundingBox().maxX<=wall+.001,"Detached limb passed through wall");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void oneMinuteBleedAndTripleVolume(GameTestHelper h){
        var owner=zombie(h,2);
        h.runAtTickTime(5,()->{
            Wounds.add(owner,Limb.LEFT_ARM);
            h.assertTrue(Wounds.until(owner,Limb.LEFT_ARM)-h.getLevel().getGameTime()==1200,"Body wound does not last one minute");
            var limb=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());
            limb.age=1199;h.assertTrue(limb.isBleeding(),"Detached limb stopped bleeding before one minute");
            limb.age=1200;h.assertFalse(limb.isBleeding(),"Detached limb bleeds after one minute");
            h.assertTrue(SeverConfig.LIMB_LIFETIME.get()>SeverConfig.BLEED_TICKS.get(),"Limb despawns before bleeding finishes");
            Vec3 pos=owner.position().add(0,3,0);
            Blood.spray(h.getLevel(),owner,pos,new Vec3(0,1,0),1,.2);
            var sprays=h.getLevel().getEntitiesOfClass(dev.bloodysever.BloodDrop.class,
                owner.getBoundingBox().inflate(5),b->b.getOwner()==owner);
            h.assertTrue(sprays.size()==3,"One original spray must now create three Bloody Bits sprays");
            h.succeed();
        });
    }
    private static void aimAt(LivingEntity attacker,Vec3 point){
        Vec3 d=point.subtract(attacker.getEyePosition());
        attacker.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        attacker.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));
    }
    @GameTest(template="empty",timeoutTicks=40)
    public static void crosshairSelectsHeadLegAndSkipsMissing(GameTestHelper h){
        var victim=zombie(h,2);var attacker=zombie(h,5);
        h.runAtTickTime(5,()->{
            attacker.setPos(victim.position().add(0,0,3));
            var p=Bones.patch(victim);
            Vec3 neck=Bones.world(p,"Head",1);
            aimAt(attacker,neck.add(0,.25,0));
            var head=Bones.selectHit(attacker,victim,0);
            h.assertTrue(head!=null && head.limb()==Limb.HEAD,"Looking at head did not prefer head");
            Vec3 hip=Bones.world(p,"Thigh_L",1),knee=Bones.world(p,"Leg_L",1);
            aimAt(attacker,hip.add(knee.subtract(hip).scale(1.5)));
            var leg=Bones.selectHit(attacker,victim,0);
            h.assertTrue(leg!=null && leg.limb()==Limb.LEFT_LEG,"Looking down at left leg did not prefer left leg");
            var remaining=Bones.selectHit(attacker,victim,Limb.LEFT_LEG.bit());
            h.assertTrue(remaining!=null && remaining.limb()!=Limb.LEFT_LEG,"Crosshair selected already missing leg");
            aimAt(attacker,attacker.getEyePosition().add(0,0,10));
            h.assertTrue(Bones.selectHit(attacker,victim,0)==null,"Back-facing damage incorrectly severed a limb");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=20)
    public static void aimRayClampsSegmentEndpoints(GameTestHelper h){
        var r=Bones.raySegment(Vec3.ZERO,new Vec3(0,0,1),new Vec3(1,-1,3),new Vec3(1,1,3));
        h.assertTrue(Math.abs(r.distanceSquared()-1)<1.0E-8 && Math.abs(r.depth()-3)<1.0E-8,"Forward ray distance wrong");
        var behind=Bones.raySegment(Vec3.ZERO,new Vec3(0,0,1),new Vec3(0,0,-3),new Vec3(0,0,-2));
        h.assertTrue(behind.depth()==0 && Math.abs(behind.distanceSquared()-4)<1.0E-8,"Ray treated as infinite line");
        var endpoint=Bones.raySegment(Vec3.ZERO,new Vec3(0,0,1),new Vec3(0,2,3),new Vec3(0,4,3));
        h.assertTrue(Math.abs(endpoint.distanceSquared()-4)<1.0E-8,"Limb segment extended beyond endpoint");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40)
    public static void successiveCutsUseRemainingLimbs(GameTestHelper h){
        var victim=zombie(h,2);var attacker=zombie(h,4);
        h.runAtTickTime(5,()->{
            var t=Bones.patch(victim);var a=Bones.patch(attacker);
            Vec3 torso=Bones.world(t,"Chest",1),tool=Bones.world(a,"Tool_R",1);
            attacker.setPos(attacker.position().add(torso.subtract(tool)));
            for(int i=0;i<5;i++){
                int before=Wounds.mask(victim);
                var hit=Bones.closest(attacker,victim,before);
                h.assertTrue(hit!=null && hit.limb()!=null,"Torso blocked a remaining limb on cut "+i);
                h.assertTrue((before&hit.limb().bit())==0,"Already missing limb was selected");
                h.assertTrue(SeverEvents.sever(victim,hit.limb(),attacker),"Successive cut failed");
                h.assertTrue(Integer.bitCount(Wounds.mask(victim))==i+1,"Multiple cut mask incorrect");
            }
            h.assertTrue(Wounds.mask(victim)==31,"All five parts must be independently detachable");
            h.assertTrue(Bones.closest(attacker,victim,31)==null,"No parts remain after five cuts");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void shoulderCapFollowsTorsoNotMissingArm(GameTestHelper h){
        var victim=zombie(h,2);
        h.runAtTickTime(5,()->{
            var arm=Bones.patch(victim).getArmature();
            var rest=new yesman.epicfight.api.animation.Pose();
            var animated=new yesman.epicfight.api.animation.Pose();
            animated.putJointData("Arm_L",yesman.epicfight.api.animation.JointTransform.rotation(new org.joml.Quaternionf().rotateZ(1.2F)));
            var body=CutGeometry.frame(arm,rest,Limb.LEFT_ARM,false);
            var bodyAnimated=CutGeometry.frame(arm,animated,Limb.LEFT_ARM,false);
            h.assertTrue(body.center().distanceToSqr(bodyAnimated.center())<1.0E-10,"Body cap moved with removed arm");
            h.assertTrue(body.normal().dot(bodyAnimated.normal())>.9999,"Body cap rotated with removed arm");
            h.assertTrue(Math.abs(body.center().x+.25)<.015,"Shoulder cap not on torso side");
            h.assertTrue(Math.abs(body.center().y-1.375)<.001,"Shoulder cap not aligned with mesh shoulder height");
            h.assertTrue(body.normal().dot(new Vec3(-1,0,0))>.999,"Shoulder cap must face sideways");
            var drop=CutGeometry.frame(arm,rest,Limb.LEFT_ARM,true);
            var movedDrop=CutGeometry.frame(arm,animated,Limb.LEFT_ARM,true);
            h.assertTrue(drop.center().distanceToSqr(movedDrop.center())>.0001,"Detached cap did not follow arm rotation");
            h.assertTrue(drop.normal().dot(body.normal())<-.999,"Resting cut surfaces must oppose one another");
            h.succeed();
        });
    }
    private static Zombie zombie(GameTestHelper h,int x) {
        var v=h.spawn(EntityType.ZOMBIE,x,2,2);v.setNoAi(true);v.setPersistenceRequired();v.setBaby(false);
        v.setNoGravity(true);
        v.setItemSlot(EquipmentSlot.HEAD,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_HELMET));
        v.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);v.setHealth(200);return v;
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void nullAttackHandDoesNotCrash(GameTestHelper h){
        var victim=zombie(h,2);
        var player=h.makeMockPlayer();
        player.setItemSlot(EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        h.runAtTickTime(5,()->{
            var p=Bones.patch(player);
            h.assertTrue(p!=null,"Mock player must have an Epic Fight patch");
            h.assertTrue(p.getAttackingHand()==null,"Regression must exercise the null hand");
            h.assertTrue(Bones.attackingHand(player)==net.minecraft.world.InteractionHand.MAIN_HAND,"Null hand must fall back to main hand");
            SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(victim,victim.damageSources().playerAttack(player),1));
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void severBleedAndPersistence(GameTestHelper h){
        var v=zombie(h,2);
        h.runAtTickTime(5,()->{
            h.assertTrue(Bones.supported(v),"Zombie Epic Fight patch missing");
            h.assertTrue(SeverEvents.sever(v,Limb.LEFT_ARM,null),"First cut failed");
            h.assertFalse(SeverEvents.sever(v,Limb.LEFT_ARM,null),"Duplicate limb detached twice");
            h.assertTrue(Wounds.mask(v)==Limb.LEFT_ARM.bit(),"Wound mask incorrect");
            var saved=new CompoundTag();v.saveWithoutId(saved);
            var clone=EntityType.ZOMBIE.create(h.getLevel());clone.load(saved);
            h.assertTrue(Wounds.mask(clone)==Wounds.mask(v),"Missing limbs lost in NBT");
            h.assertTrue(Wounds.until(clone,Limb.LEFT_ARM)==Wounds.until(v,Limb.LEFT_ARM),"Bleed timer lost in NBT");
        });
        h.runAtTickTime(45,()->{
            h.assertTrue(v.getHealth()<200,"Bleeding did not cause server damage");
            h.assertTrue(Wounds.mask(v)==Limb.LEFT_ARM.bit(),"Bleeding recursively severed another limb");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SeveredLimb.class,v.getBoundingBox().inflate(10)).stream().anyMatch(l->l.limb==Limb.LEFT_ARM),"Detached limb not spawned");
            Wounds.data(v).putLong(Limb.LEFT_ARM.name(),0);
            v.setHealth(180);
        });
        h.runAtTickTime(85,()->{h.assertTrue(v.getHealth()==180,"Expired wound still inflicts damage");Wounds.clear(v);h.assertTrue(Wounds.mask(v)==0,"Heal did not clear wound");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void nearestBoneAndDirection(GameTestHelper h){
        var target=zombie(h,2);var attacker=zombie(h,4);
        h.runAtTickTime(5,()->{
            var t=Bones.patch(target);var a=Bones.patch(attacker);
            Vec3 goal=Bones.world(t,"Hand_L",1);
            Vec3 tool=Bones.world(a,"Tool_R",1);
            attacker.setPos(attacker.position().add(goal.subtract(tool)));
            var hit=Bones.closest(attacker,target,0);
            h.assertTrue(hit!=null && hit.limb()==Limb.LEFT_ARM,"Nearest bone did not select left arm");
            h.assertTrue(hit.distanceSquared()<1.0E-6,"Weapon and bone world coordinates differ");
            Vec3 dir=Bones.direction(t,Limb.LEFT_ARM,1);
            h.assertTrue(Math.abs(dir.length()-1)<1.0E-5,"Stump direction not normalized");
            var drop=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());drop.initialize(target,Limb.LEFT_ARM,Bones.world(t,"Arm_L",1),dir);
            h.assertTrue(drop.normal.dot(dir)<-.999,"Detached cut must face opposite body stump");
            var nbt=new CompoundTag();drop.saveWithoutId(nbt);
            var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(nbt);
            h.assertTrue(restored.frozen.length==drop.frozen.length,"Pose snapshot lost");
            for(int i=0;i<drop.frozen.length;i++)h.assertTrue(drop.frozen[i].toList().equals(restored.frozen[i].toList()),"Matrix serialization transposed pose");
            h.assertTrue(Wounds.mask(target)==0,"Distance query mutated victim");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void unsupportedSkeleton(GameTestHelper h){
        var blob=h.spawn(EntityType.SLIME,2,2,2);
        h.runAtTickTime(5,()->{h.assertFalse(SeverEvents.sever(blob,Limb.LEFT_ARM,null),"Limbless blob was assigned a fake arm");h.assertTrue(Wounds.mask(blob)==0,"Unsupported entity got wound");h.succeed();});
    }
}

