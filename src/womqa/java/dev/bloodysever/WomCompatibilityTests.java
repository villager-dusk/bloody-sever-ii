package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;
import yesman.epicfight.api.animation.AnimationProvider;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.WeaponCapability;

/** Opt-in integration probe against the user's exact WOM binary; never packaged. */
@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class WomCompatibilityTests {
    static final String[] ITEMS={"agony","antitheus","diamond_greataxe","diamond_staff","ender_blaster","gesetz","golden_greataxe","golden_staff","herrscher","iron_greataxe","iron_staff","moonless","netherite_greataxe","netherite_staff","ruine","satsujin","solar","stone_staff","tormented_mind","wooden_staff"};
    @GameTest(template="empty",batch="wom",timeoutTicks=100)
    public static void realWeaponAnimationMatrix(GameTestHelper h){
        h.runAtTickTime(5,()->{
            boolean old=SeverConfig.WEAPON_CUTS.get(),multi=SeverConfig.MULTI_CUTS.get(),stop=SeverConfig.CUT_HITSTOP.get();double chance=SeverConfig.CHANCE.get();
            List<String> rows=new ArrayList<>();rows.add("weapon,animation,phase,plane,livingCut,corpseHook,corpseCut,actualContact,damageEventCut,error");
            try{
                SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(false);SeverConfig.CHANCE.set(1.0);SeverConfig.CUT_HITSTOP.set(false);
                var field=WeaponCapability.class.getDeclaredField("autoAttackMotions");field.setAccessible(true);
                for(String name:java.util.stream.Stream.concat(Arrays.stream(ITEMS),java.util.stream.Stream.of("epicfight:iron_greatsword","epicfight:uchigatana")).toList()){
                    var attacker=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WomQA"));attacker.setPos(h.absoluteVec(new Vec3(3,3,7)));attacker.xOld=attacker.getX();attacker.yOld=attacker.getY();attacker.zOld=attacker.getZ();attacker.xo=attacker.getX();attacker.yo=attacker.getY();attacker.zo=attacker.getZ();
                    var item=ForgeRegistries.ITEMS.getValue(name.contains(":")?new ResourceLocation(name):new ResourceLocation("wom",name));if(item==null || item==Items.AIR)throw new IllegalStateException("Missing weapon item "+name);
                    var stack=new ItemStack(item);attacker.setItemSlot(EquipmentSlot.MAINHAND,stack);var cap=EpicFightCapabilities.getItemStackCapability(stack);
                    if(!(cap instanceof WeaponCapability)){rows.add(name+",SHIELD_SKIP,0,false,false,false,false,false,false,");continue;}
                    var map=(Map<?,?>)field.get(cap);Set<AttackAnimation> animations=Collections.newSetFromMap(new IdentityHashMap<>());
                    for(Object list:map.values())for(Object provider:(List<?>)list){var a=((AnimationProvider<?>)provider).get();if(a instanceof AttackAnimation attack)animations.add(attack);}
                    var pp=(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(attacker);var innate=cap.getInnateSkill(pp,stack);if(innate!=null)pp.getSkill(yesman.epicfight.skill.SkillSlots.WEAPON_INNATE).setSkill(innate);
                    for(String axis:new String[]{"xo","yo","zo"}){var f=yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.class.getDeclaredField(axis);f.setAccessible(true);f.setDouble(pp,axis.equals("xo")?attacker.getX():axis.equals("yo")?attacker.getY():attacker.getZ());}
                    if(name.equals("epicfight:iron_greatsword"))animations.add(yesman.epicfight.gameasset.Animations.STEEL_WHIRLWIND.get());
                    if(name.equals("epicfight:uchigatana")){animations.add(yesman.epicfight.gameasset.Animations.BATTOJUTSU.get());animations.add(yesman.epicfight.gameasset.Animations.BATTOJUTSU_DASH.get());}
                    for(var attack:animations)for(int i=0;i<attack.phases.length;i++){
                        boolean plane=false,live=false,hook=false,cut=false,contact=false,eventCut=false;String error="";var phase=attack.phases[i];
                        try{
                            String animationName=attack.getRegistryName().toString();attacker.setItemSlot(EquipmentSlot.OFFHAND,name.equals("herrscher") && animationName.contains("sword_dual")?new ItemStack(Items.IRON_SWORD):name.equals("ender_blaster") && animationName.contains("twohand")?stack.copy():ItemStack.EMPTY);
                            var patch=Bones.patch(attacker);var player=patch.getAnimator().getPlayerFor(null);player.setPlayAnimation(attack.getAccessor());player.setElapsedTime(phase.preDelay,phase.contact-.001F);
                            String tool=phase.hand==net.minecraft.world.InteractionHand.OFF_HAND?"Tool_L":"Tool_R";
                            var pose=attack.getPoseByTime(patch,(phase.preDelay+phase.contact)/2,1);var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),patch.getArmature().getBindedTransformFor(pose,patch.getArmature().searchJointByName(tool)),null);
                            Vec3 blade=attacker.position().add(OpenMatrix4f.transform(matrix,new Vec3(0,0,-.4)));
                            var target=EntityType.ZOMBIE.create(h.getLevel());target.setNoAi(true);target.setPos(attacker.position());h.getLevel().addFreshEntity(target);
                            target.setPos(target.position().add(blade.subtract(Bones.world(Bones.patch(target),"Hand_L",1))));
                            plane=WeaponTrajectory.capture(attacker,target,Limb.LEFT_ARM)!=null;live=SeverEvents.sever(target,Limb.LEFT_ARM,attacker);target.discard();
                            var z=EntityType.ZOMBIE.create(h.getLevel());z.setPos(attacker.position());h.getLevel().addFreshEntity(z);var body=Corpses.create(z,Bones.patch(z),Map.of(),0);body.setNoGravity(true);h.getLevel().addFreshEntity(body);z.discard();
                            var arm=CorpseCuts.armature(body);Vec3 head=CorpseCuts.world(body,OpenMatrix4f.transform(body.frozen[arm.searchJointByName("Head").getId()],Vec3.ZERO));body.setPos(body.position().add(blade.subtract(head)));
                            CorpseCuts.begin(attacker);attack.tick(patch);hook=body.lastCorpseHit==h.getLevel().getGameTime();cut=body.isRemoved();
                            for(var e:h.getLevel().getEntitiesOfClass(SeveredLimb.class,attacker.getBoundingBox().inflate(15)))e.discard();
                            var grid=new ArrayList<net.minecraft.world.entity.monster.Zombie>();
                            try{for(int x=-3;x<=3;x++)for(int d=-3;d<=3;d++){var actual=EntityType.ZOMBIE.create(h.getLevel());actual.setNoAi(true);actual.setPos(attacker.position().add(x,0,d));if(h.getLevel().addFreshEntity(actual))grid.add(actual);}
                                var hits=phase.getCollidingEntities(patch,attack,phase.preDelay,phase.contact-.001F,1);contact=grid.stream().anyMatch(hits::contains);
                                for(var actual:grid)if(hits.contains(actual)){var source=new yesman.epicfight.world.damagesource.EpicFightDamageSource(actual.damageSources().playerAttack(attacker)).setAnimation(attack.getAccessor());SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(actual,source,2));if(!CutHistory.get(actual).isEmpty()){eventCut=true;break;}}
                                if(!cut)for(var actual:grid)if(hits.contains(actual)){var source=EntityType.ZOMBIE.create(h.getLevel());source.setPos(actual.position());h.getLevel().addFreshEntity(source);var candidate=Corpses.create(source,Bones.patch(source),Map.of(),0);candidate.setNoGravity(true);h.getLevel().addFreshEntity(candidate);source.discard();CorpseCuts.begin(attacker);phase.getCollidingEntities(patch,attack,phase.preDelay,phase.contact-.001F,1);hook|=candidate.lastCorpseHit==h.getLevel().getGameTime();cut=candidate.isRemoved();if(!cut)candidate.discard();else break;}
                            }finally{for(var actual:grid)actual.discard();}
                        }catch(Throwable ex){error=ex.getClass().getSimpleName()+":"+String.valueOf(ex.getMessage()).replace(',',';').replace('\n',' ');}
                        String row=name+","+attack.getRegistryName()+","+i+","+plane+","+live+","+hook+","+cut+","+contact+","+eventCut+","+error;rows.add(row);System.out.println("WOM_QA "+row);
                        for(var e:h.getLevel().getEntitiesOfClass(SeveredLimb.class,attacker.getBoundingBox().inflate(15)))e.discard();
                    }
                }
                java.nio.file.Files.write(java.nio.file.Path.of("wom-weapon-results.csv"),rows);System.out.println("WOM_QA_DONE rows="+(rows.size()-1));h.succeed();
            }catch(Exception ex){throw new RuntimeException(ex);}finally{SeverConfig.WEAPON_CUTS.set(old);SeverConfig.MULTI_CUTS.set(multi);SeverConfig.CHANCE.set(chance);SeverConfig.CUT_HITSTOP.set(stop);}
        });
    }
}
