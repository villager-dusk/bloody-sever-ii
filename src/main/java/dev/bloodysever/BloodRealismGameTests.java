package dev.bloodysever;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class BloodRealismGameTests {
    private static ConfigValues previous;
    @BeforeBatch(batch="blood_realism")
    public static void enableDetails(net.minecraft.server.level.ServerLevel level){previous=ConfigValues.current();SeverConfig.detailOptions().forEach(option->option.set(true));}
    @AfterBatch(batch="blood_realism")
    public static void restoreDetails(net.minecraft.server.level.ServerLevel level){if(previous!=null)previous.apply();}
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=20)
    public static void wallFlowStopsAtGapsAndTransfersToTouchingWallWithoutCreatingMass(GameTestHelper h){
        h.setBlock(3,3,3,Blocks.STONE);h.setBlock(3,1,3,Blocks.STONE);h.setBlock(6,3,3,Blocks.STONE);h.setBlock(6,2,3,Blocks.STONE);
        var gapBlock=h.absolutePos(new BlockPos(3,3,3));var solidBlock=h.absolutePos(new BlockPos(6,3,3));
        var gap=BloodDecal.impact(h.getLevel(),new BlockHitResult(Vec3.atLowerCornerOf(gapBlock).add(.5,.5,0),Direction.NORTH,gapBlock,false),.2F,.3,null);
        gap.age=400;h.assertTrue(gap.flow()<=.53,"Wall stream jumped across an unsupported gap");
        var solid=BloodDecal.impact(h.getLevel(),new BlockHitResult(Vec3.atLowerCornerOf(solidBlock).add(.5,.5,0),Direction.NORTH,solidBlock,false),.2F,.3,null);
        solid.age=399;solid.tick();var patches=h.getLevel().getEntitiesOfClass(BloodDecal.class,solid.getBoundingBox().inflate(1.8),d->d.getX()>solid.getX()-1);
        h.assertTrue(patches.size()==2 && patches.stream().anyMatch(d->d.support.getY()==solidBlock.getY()-1),"Flow never entered the touching lower wall");
        h.assertTrue(Math.abs(patches.stream().mapToDouble(BloodDecal::volume).sum()-.2)<1E-6,"Wall transfer duplicated blood");h.succeed();
    }
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=20)
    public static void bleedingChangesFromBurstToPulseToSparseDrops(GameTestHelper h){
        var burst=BloodPhase.sample(0,1200,4,false);var late=BloodPhase.sample(700,1200,20,false);
        h.assertTrue(burst.count()>late.count() && burst.speed()>late.speed()*10,"Burst did not lose pressure");
        h.assertTrue(BloodPhase.sample(100,1200,12,false).count()==0,"Pressure phase never pauses");
        h.assertTrue(BloodPhase.sample(700,1200,8,false).count()==0,"Late blood still sprays continuously");
        h.assertTrue(BloodPhase.sample(1200,1200,20,false).count()==0,"Blood continued after expiry");
        h.assertTrue(BloodPhase.sample(150,1200,4,true).speed()<BloodPhase.sample(150,1200,4,false).speed(),"Detached tissue retained arterial pressure");h.succeed();
    }
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=20)
    public static void glancingImpactsRememberDirectionAcrossSaveAndSpawn(GameTestHelper h){
        h.setBlock(3,2,3,Blocks.STONE);var block=h.absolutePos(new BlockPos(3,2,3));Vec3 point=Vec3.atLowerCornerOf(block).add(.5,.6,0);
        var d=BloodDecal.impact(h.getLevel(),new BlockHitResult(point,Direction.NORTH,block,false),.08F,new Vec3(.8,-.1,.08),null);
        h.assertTrue(d.stretch()>2 && d.tangent().x>.9,"Glancing hit became a radial stain");
        var tag=new CompoundTag();d.saveWithoutId(tag);var copy=new BloodDecal(BloodySever.DECAL.get(),h.getLevel());copy.load(tag);
        h.assertTrue(copy.tangent().distanceTo(d.tangent())<1E-6 && copy.stretch()==d.stretch(),"Impact direction lost on reload");
        var b=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{d.writeSpawnData(b);copy.readSpawnData(b);h.assertTrue(copy.tangent().equals(d.tangent()),"Spawn lost impact direction");}finally{b.release();}h.succeed();
    }
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=20)
    public static void saturatedPoolsRetainNewVolumeAndFootprintsNeverConvertPoolShape(GameTestHelper h){
        h.setBlock(3,1,3,Blocks.STONE);var block=h.absolutePos(new BlockPos(3,1,3));var hit=new BlockHitResult(Vec3.atLowerCornerOf(block).add(.5,1,.5),Direction.UP,block,false);
        var full=BloodDecal.impact(h.getLevel(),hit,1.49F,.4,null);var extra=BloodDecal.impact(h.getLevel(),hit,.1F,.4,null);
        h.assertTrue(full!=extra && Math.abs(full.volume()+extra.volume()-1.59)<1E-5,"Saturated pool silently lost blood");
        var print=BloodDecal.mark(h.getLevel(),hit,.002F,new Vec3(1,0,0),1);
        h.assertTrue(print!=full && print!=extra && full.kind()==0 && print.kind()==1,"Footprint changed its source pool");h.succeed();
    }
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=25)
    public static void steppingInBloodLeavesFiniteFadingPrints(GameTestHelper h){
        for(int x=1;x<=7;x++)for(int z=1;z<=5;z++)h.setBlock(x,1,z,Blocks.STONE);
        var block=h.absolutePos(new BlockPos(3,1,3));Vec3 top=Vec3.atLowerCornerOf(block).add(.5,1,.5);
        var pool=BloodDecal.impact(h.getLevel(),new BlockHitResult(top,Direction.UP,block,false),.2F,.1,null);
        var p=h.makeMockSurvivalPlayer();p.setPos(top.add(-.6,.002,0));p.setOnGround(true);BloodTrails.tick(p);
        h.runAtTickTime(6,()->{p.setPos(top.add(0,.002,0));p.setOnGround(true);BloodTrails.tick(p);h.assertTrue(pool.volume()<.2F,"Shoe pickup did not take actual pool volume");});
        h.runAtTickTime(12,()->{p.setPos(top.add(.6,.002,0));p.setOnGround(true);BloodTrails.tick(p);var prints=h.getLevel().getEntitiesOfClass(BloodDecal.class,new AABB(top.add(-2,-1,-1),top.add(3,1,1)),d->d.kind()==1);h.assertTrue(prints.size()>=2 && prints.get(prints.size()-1).volume()<prints.get(0).volume(),"Footprints failed to fade with finite carried blood");h.succeed();});
    }
    @GameTest(template="empty",batch="blood_realism",timeoutTicks=20)
    public static void bodyStainsKeepImpactAndArmorMaterialAndWashOff(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,3);z.setNoAi(true);z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        BloodStains.add(z,z.position().add(0,z.getBbHeight()*.65,-.2),new Vec3(0,0,-1),new Vec3(.7,-.1,.1));
        var stains=BloodStains.read(BloodStains.data(z));h.assertTrue(stains.size()==1 && stains.get(0).stretch()>1.5 && stains.get(0).material()==2,"Metal stain lost its material or impact geometry");
        h.setBlock(z.blockPosition().subtract(h.absolutePos(BlockPos.ZERO)),Blocks.WATER);
        h.runAtTickTime(8,()->{BloodStains.tick(z);h.assertTrue(BloodStains.data(z).isEmpty(),"New directional stain did not wash off");h.succeed();});
    }
}
