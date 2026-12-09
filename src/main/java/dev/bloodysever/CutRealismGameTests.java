package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class CutRealismGameTests {
    private static ConfigValues original;
    @BeforeBatch(batch="cut_realism") public static void before(net.minecraft.server.level.ServerLevel level){
        original=ConfigValues.current();SeverConfig.PROGRESSIVE_CUTS.set(true);SeverConfig.ROUGH_CUTS.set(false);
        SeverConfig.CHANCE.set(1.0);SeverConfig.WEAPON_CUTS.set(false);SeverConfig.MAX_BLOOD.set(0);SeverConfig.ENTITY_BLOOD.set(false);
    }
    @AfterBatch(batch="cut_realism") public static void after(net.minecraft.server.level.ServerLevel level){original.applyRuntime();}
    private static CompoundTag state(Entity e){return e.getPersistentData().getCompound(Wounds.KEY).getCompound(ProgressiveCuts.KEY);}
    private static boolean hit(net.minecraft.world.entity.player.Player player,Entity victim,Vec3 point,double damage,boolean epic){
        try(var scope=ProgressiveCuts.hit(player,damage,epic)){return ProgressiveCuts.allow(victim,Limb.HEAD,point,true);}
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void defaultsOffAndDamageRequiresAtLeastTwoHits(GameTestHelper h){
        h.assertTrue(!SeverConfig.PROGRESSIVE_CUTS.getDefault() && !SeverConfig.ROUGH_CUTS.getDefault(),"New realism flags default on");
        h.assertTrue(ProgressiveCuts.hitsRequired(4)==4 && ProgressiveCuts.hitsRequired(6)==3 && ProgressiveCuts.hitsRequired(9)==2 && ProgressiveCuts.hitsRequired(1000)==2,"Weapon damage does not produce 2-4 hits");
        var p=h.makeMockSurvivalPlayer();var z=h.spawn(EntityType.HUSK,3,2,3);
        try(var scope=ProgressiveCuts.hit(p,1000,false)){h.assertTrue(!ProgressiveCuts.allow(z,Limb.HEAD,new Vec3(0,1.6,0),true),"Huge damage severed on first hit");}
        boolean enabled=SeverConfig.PROGRESSIVE_CUTS.get();SeverConfig.PROGRESSIVE_CUTS.set(false);
        try(var scope=ProgressiveCuts.hit(p,1,false)){h.assertTrue(ProgressiveCuts.allow(z,Limb.HEAD,Vec3.ZERO,true),"Disabled mode gated a cut");}finally{SeverConfig.PROGRESSIVE_CUTS.set(enabled);}
        h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=25)
    public static void livingDamageEventsNeedFourWeakHitsBeforeDetaching(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();p.setPos(h.absoluteVec(new Vec3(3,2,1)));p.setYRot(0);p.setXRot(0);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.WOODEN_SWORD));
        var z=h.spawn(EntityType.HUSK,3,2,3);z.setNoAi(true);z.setNoGravity(true);
        for(int i=1;i<=4;i++){int strike=i;h.runAtTickTime(3+i*3,()->{
            SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(z,z.damageSources().playerAttack(p),4));
            h.assertTrue(strike<4?Wounds.mask(z)==0:Wounds.mask(z)!=0,"Wrong detachment on weak hit "+strike+" mask="+Wounds.mask(z));
            if(strike==4)h.succeed();
        });}
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=25)
    public static void nearbyHitsShareButSeparatedLocationsDoNot(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();var z=h.spawn(EntityType.HUSK,3,2,3);z.setNoAi(true);z.setNoGravity(true);
        Vec3 a=new Vec3(0,1.5,0),b=new Vec3(0,1.85,0);
        h.runAtTickTime(3,()->h.assertTrue(!hit(p,z,a,9,false),"First near hit finished"));
        h.runAtTickTime(5,()->h.assertTrue(!hit(p,z,b,9,false),"Different location borrowed work"));
        h.runAtTickTime(7,()->h.assertTrue(hit(p,z,a.add(.035,.02,0),9,false),"Nearby second hit did not finish"));
        h.runAtTickTime(9,()->{h.assertTrue(hit(p,z,b,9,false),"Independent second site lost its work");h.succeed();});
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=25)
    public static void repeatedDamageInOneEpicSwingDoesNotAdvanceWork(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();var z=h.spawn(EntityType.HUSK,3,2,3);z.setNoAi(true);z.setNoGravity(true);var point=new Vec3(0,1.7,0);
        h.runAtTickTime(3,()->{CorpseCuts.begin(p);h.assertTrue(!hit(p,z,point,4,true),"First swing finished");for(int i=0;i<8;i++)h.assertTrue(!hit(p,z,point,4,true),"One swing counted multiple times");});
        h.runAtTickTime(5,()->{h.assertTrue(!hit(p,z,point,4,true),"Later phase in the same swing advanced work");h.assertTrue(state(z).getList("Sites",Tag.TAG_COMPOUND).getCompound(0).getInt("Hits")==1,"Duplicate swing increments");});
        h.runAtTickTime(7,()->{CorpseCuts.begin(p);h.assertTrue(!hit(p,z,point,4,true),"Second weak swing finished");});
        h.runAtTickTime(9,()->{CorpseCuts.begin(p);h.assertTrue(!hit(p,z,point,4,true),"Third weak swing finished");});
        h.runAtTickTime(11,()->{CorpseCuts.begin(p);h.assertTrue(hit(p,z,point,4,true),"Fourth distinct weak swing did not finish");h.succeed();});
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void progressPersistsAndCopiesToCorpsesAndHealingClearsIt(GameTestHelper h){
        var p=h.makeMockSurvivalPlayer();var z=h.spawn(EntityType.HUSK,3,2,3);z.setNoAi(true);z.setNoGravity(true);
        hit(p,z,new Vec3(0,1.6,0),6,false);var tag=new CompoundTag();z.saveWithoutId(tag);
        var loaded=EntityType.HUSK.create(h.getLevel());loaded.load(tag);h.assertTrue(state(loaded).equals(state(z)),"Save/load lost cutting work");
        var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());ProgressiveCuts.copy(z,body);h.assertTrue(state(body).equals(state(z)),"Corpse conversion lost cutting work");
        Wounds.clear(z);h.assertTrue(!z.getPersistentData().getCompound(Wounds.KEY).contains(ProgressiveCuts.KEY),"Healing retained cutting work");
        h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void anatomicalCoordinatesAgreeAcrossJointDrivers(GameTestHelper h){
        var z=h.spawn(EntityType.HUSK,3,2,3);var arm=Bones.patch(z).getArmature();Vec3 bindPoint=new Vec3(0,1.5,0);
        for(String name:List.of("Head","Torso","Chest")){
            var joint=arm.searchJointByName(name);var local=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(joint.getToOrigin(),bindPoint);
            h.assertTrue(ProgressiveCuts.canonical(arm,name,local).distanceToSqr(bindPoint)<1E-10,"Joint driver changed the anatomical cut position");
        }
        h.succeed();
    }
    private static PlanarCut.Triangle cap(){var n=new Vec3(0,0,1);return new PlanarCut.Triangle(new PlanarCut.Vertex(Vec3.ZERO,n,0,0),new PlanarCut.Vertex(new Vec3(1,0,0),n,1,0),new PlanarCut.Vertex(new Vec3(0,1,0),n,0,1));}
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void incompleteCutProjectsPersistentWoundWithStainingDisabled(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setPos(h.absoluteVec(new Vec3(3,2,1)));
        var victim=h.spawn(EntityType.HUSK,3,2,3);victim.setNoAi(true);victim.setNoGravity(true);
        CorpseCuts.begin(player);h.assertTrue(!hit(player,victim,new Vec3(0,1.7,0),4,true),"First hit detached");
        var spots=BloodStains.read(BloodStains.data(victim));h.assertTrue(spots.size()==1 && spots.get(0).wound(),"Incomplete hit did not create a wound with entityBloodStains=false");
        var spot=spots.get(0);var patch=Bones.patch(victim);var m=yesman.epicfight.api.utils.math.OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,spot.joint(),1),null);
        var at=victim.position().add(yesman.epicfight.api.utils.math.OpenMatrix4f.transform(m,spot.point()));
        var expected=BloodStains.surface(victim,player.getEyePosition(),at.add(at.subtract(player.getEyePosition()).normalize().scale(.2)));
        h.assertTrue(expected!=null && expected.point().distanceTo(at)<1E-4,"Wound is inside rather than on the visible skin");
        hit(player,victim,new Vec3(0,1.7,0),4,true);h.assertTrue(BloodStains.read(BloodStains.data(victim)).size()==1,"Duplicate swing painted repeated wounds");
        var saved=new CompoundTag();victim.saveWithoutId(saved);var loaded=EntityType.HUSK.create(h.getLevel());loaded.load(saved);
        h.assertTrue(BloodStains.read(BloodStains.data(loaded)).get(0).wound(),"Save/load lost wound type");h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void corpseWoundSurvivesBodySaveAndSpawn(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setPos(h.absoluteVec(new Vec3(3,2,1)));
        var source=h.spawn(EntityType.HUSK,3,2,3);source.setNoAi(true);source.setNoGravity(true);
        var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.initializeCorpse(source,Bones.patch(source));
        var arm=CorpseCuts.armature(body);var joint=arm.searchJointByName("Head");
        var matrix=yesman.epicfight.api.utils.math.OpenMatrix4f.mul(body.frozen[joint.getId()],joint.getToOrigin(),null);
        var center=CorpseCuts.world(body,yesman.epicfight.api.utils.math.OpenMatrix4f.transform(matrix,new Vec3(0,1.7,0)));
        player.setPos(center.add(0,-player.getEyeHeight(),-2));BloodStains.wound(body,player,Limb.HEAD,center,new Vec3(0,1,0));
        h.assertTrue(BloodStains.read(body.stains).stream().anyMatch(BloodStains.Stain::wound),"Corpse surface has no wound");
        var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());var copy=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());
        try{body.writeSpawnData(buf);copy.readSpawnData(buf);h.assertTrue(copy.stains.equals(body.stains),"Corpse spawn lost wounds");}finally{buf.release();}
        var data=new CompoundTag();body.saveWithoutId(data);copy.load(data);h.assertTrue(copy.stains.equals(body.stains),"Corpse save lost wounds");h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void severBurstStartsAtFaceFansOutAndHonorsBloodCap(GameTestHelper h){
        int cap=SeverConfig.MAX_BLOOD.get(),mistLifetime=SeverConfig.BURST_MIST_LIFETIME.get();var victim=h.spawn(EntityType.HUSK,3,2,3);var at=victim.position().add(0,1.5,0);var normal=new Vec3(0,0,-1);
        try{
            SeverConfig.MAX_BLOOD.set(10);SeverConfig.BURST_MIST_LIFETIME.set(45);Blood.burst(h.getLevel(),victim,at,normal);
            var drops=h.getLevel().getEntitiesOfClass(BloodDrop.class,victim.getBoundingBox().inflate(3),d->d.getOwner()==victim);
            h.assertTrue(drops.size()==10,"Burst ignored entity cap");double spread=0;
            int mistCount=0;
            for(var d:drops){
                double forward=d.getDeltaMovement().dot(normal);
                h.assertTrue(d.position().distanceTo(at)<.02 && forward>0,"Burst started away from cut or entered body");
                if(d.burstMist){
                    mistCount++;
                    h.assertTrue(forward<.25 && d.volume<=.0051F,"Mist hit like a heavy drop");
                    var packet=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
                    try{
                        d.writeSpawnData(packet);
                        var copy=new BloodDrop(BloodySever.DROP.get(),h.getLevel());
                        copy.readSpawnData(packet);
                        h.assertTrue(copy.burstMist && copy.mistLifetimeTicks==45 && copy.red==d.red && copy.volume==d.volume && !packet.isReadable(),"Mist lifetime was lost or changed the spawn packet layout");
                    }finally{packet.release();}
                    d.age=44;
                    d.tick();
                    h.assertTrue(!d.isRemoved(),"Mist expired before configured lifetime");
                    d.tick();
                    h.assertTrue(d.isRemoved(),"Mist outlived the burst");
                }else{
                    h.assertTrue(d.burstStreak && forward>.19 && d.volume>=.02F,"Heavy drop lost its streak or momentum");
                    spread=Math.max(spread,Math.hypot(d.getDeltaMovement().x,d.getDeltaMovement().y));
                    d.discard();
                }
            }
            h.assertTrue(mistCount==3,"Burst lost a layer or exceeded its droplet budget");
            h.assertTrue(spread>.3,"Burst stayed a narrow bleeding jet");SeverConfig.MAX_BLOOD.set(0);Blood.burst(h.getLevel(),victim,at,normal);
            h.assertTrue(h.getLevel().getEntitiesOfClass(BloodDrop.class,victim.getBoundingBox().inflate(3),d->d.getOwner()==victim).isEmpty(),"Zero blood limit ignored");
        }finally{SeverConfig.MAX_BLOOD.set(cap);SeverConfig.BURST_MIST_LIFETIME.set(mistLifetime);}h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=25)
    public static void corpseAndDetachedHeadNeedTwoStrongHitsAndDoNotCopyCompletedWork(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();var bodies=new ArrayList<SeveredLimb>();var planes=new ArrayList<PlanarCut.Plane>();
        for(int i=0;i<2;i++){
            var source=h.spawn(EntityType.HUSK,2+i*3,2,3);source.setNoAi(true);source.setNoGravity(true);
            var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.initializeCorpse(source,Bones.patch(source));
            if(i==1){body.corpse=false;body.limb=Limb.HEAD;body.materialMask=Limb.HEAD.bit();body.slice=null;body.fragment=null;}
            var arm=CorpseCuts.armature(body);var joint=arm.searchJointByName("Head");
            var matrix=yesman.epicfight.api.utils.math.OpenMatrix4f.mul(body.frozen[joint.getId()],joint.getToOrigin(),null);
            planes.add(new PlanarCut.Plane(yesman.epicfight.api.utils.math.OpenMatrix4f.transform(matrix,new Vec3(0,1.7,0)),WeaponSlice.direction(matrix,new Vec3(0,1,0))));bodies.add(body);
        }
        h.runAtTickTime(3,()->{
            for(int i=0;i<bodies.size();i++)try(var scope=ProgressiveCuts.hit(player,9,false)){
                var body=bodies.get(i);var result=CorpseCuts.dissect(body,Limb.HEAD,planes.get(i),true);
                h.assertTrue(result==body && !body.isRemoved() && body.corpseCuts==0,"First corpse/head hit detached material");
            }
        });
        h.runAtTickTime(6,()->{
            for(int i=0;i<bodies.size();i++)try(var scope=ProgressiveCuts.hit(player,9,false)){
                var body=bodies.get(i);var result=CorpseCuts.dissect(body,Limb.HEAD,planes.get(i),true);
                h.assertTrue(result!=null && result!=body && body.isRemoved() && result.corpseCuts==1,"Second strong corpse/head hit did not cut");
                h.assertTrue(state(result).getList("Sites",Tag.TAG_COMPOUND).isEmpty(),"Normalized fragment copied completed cutting work");
            }
            h.succeed();
        });
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void storedCuttingSitesStayBounded(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();var victim=h.spawn(EntityType.HUSK,3,2,3);
        for(int i=0;i<27;i++){
            state(victim).putLong("LastTick",h.getLevel().getGameTime()-1);
            hit(player,victim,new Vec3((i%3)*.2-.2,1.55+(i/3%3)*.2,(i/9)*.2-.2),4,false);
        }
        h.assertTrue(state(victim).getList("Sites",Tag.TAG_COMPOUND).size()==24,"Cutting sites were not capped at 24");h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void roughCapsHaveReliefButKeepTheirSealedBoundaryAndUvs(GameTestHelper h){
        var input=cap();var pieces=RoughCutGeometry.relief(input,4,1.7);h.assertTrue(pieces.size()==16,"Unexpected relief tessellation");
        double projected=0,max=0;
        for(var t:pieces){
            projected+=Math.abs(t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).z)/2;
            for(var v:List.of(t.a(),t.b(),t.c())){
                var p=v.point();max=Math.max(max,Math.abs(p.z));
                h.assertTrue(Double.isFinite(p.lengthSqr()) && Math.abs(p.z)<=RoughCutGeometry.MAX_RELIEF+1E-8,"Invalid or excessive relief");
                h.assertTrue(Math.abs(v.u()-p.x)<1E-9 && Math.abs(v.v()-p.y)<1E-9,"UVs changed across relief");
                if(p.x<1E-9 || p.y<1E-9 || p.x+p.y>1-1E-9)h.assertTrue(Math.abs(p.z)<1E-10,"Rough boundary separated from side skin");
                h.assertTrue(v.normal().z>0 && Math.abs(v.normal().length()-1)<1E-8,"Rough normals face inward or are invalid");
            }
        }
        h.assertTrue(max>.001 && Math.abs(projected-.5)<1E-9,"Cap stayed flat or lost projected coverage");h.succeed();
    }
    @GameTest(template="empty",batch="cut_realism",timeoutTicks=20)
    public static void roughRenderingIsBoundedAndOffRetainsOriginalGeometry(GameTestHelper h){
        var face=new CutMesh.Face(cap(),Limb.HEAD,true);var input=new ArrayList<CutMesh.Face>();for(int i=0;i<1000;i++)input.add(face);
        h.assertTrue(RoughCutGeometry.apply(input)==input,"Disabled roughness rebuilt geometry");
        var rough=RoughCutGeometry.sculpt(input);h.assertTrue(rough.size()<=input.size()+RoughCutGeometry.MAX_EXTRA_TRIANGLES,"Rough mesh exceeds extra triangle budget");
        var side=new CutMesh.Face(cap(),Limb.HEAD,false);var mixed=RoughCutGeometry.sculpt(List.of(face,side));h.assertTrue(mixed.contains(side),"Roughness altered uncut skin");h.succeed();
    }
}
