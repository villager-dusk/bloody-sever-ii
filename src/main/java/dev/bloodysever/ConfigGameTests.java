package dev.bloodysever;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class ConfigGameTests {
    @GameTest(template="empty",batch="config_gui",timeoutTicks=20)
    public static void newDetailsDefaultOffAndDisabledPathsKeepBasicBlood(GameTestHelper h){
        var previous=ConfigValues.current();try{
            h.assertTrue(SeverConfig.detailOptions().size()==8,"Missing a detail switch");
            for(var option:SeverConfig.detailOptions()){h.assertTrue(!option.getDefault(),"A new detail defaults to enabled");option.set(false);}
            var z=h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,3,2,3);z.setNoAi(true);
            BloodStains.add(z,z.position().add(0,1.2,-.2),new net.minecraft.world.phys.Vec3(0,0,-1),new net.minecraft.world.phys.Vec3(.8,0,.1));
            var stains=BloodStains.read(BloodStains.data(z));h.assertTrue(!stains.isEmpty() && stains.get(0).stretch()==1 && stains.get(0).material()==0,"Basic attached blood was disabled, or detail metadata still applied");
            var block=h.absolutePos(new net.minecraft.core.BlockPos(5,2,3));h.getLevel().setBlockAndUpdate(block,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(block).add(.5,.7,0),net.minecraft.core.Direction.NORTH,block,false);
            var d=BloodDecal.impact(h.getLevel(),hit,.2F,new net.minecraft.world.phys.Vec3(.8,0,.1),null);
            h.assertTrue(d.stretch()==1 && d.tangent().lengthSqr()==0,"Direction option did not disable new impact detail");
            d.age=400;h.assertTrue(d.flow()>.6,"Disabled wall detail did not use simple flow");
            var print=BloodDecal.mark(h.getLevel(),hit,.003F,new net.minecraft.world.phys.Vec3(1,0,0),1);print.tick();h.assertTrue(print.isRemoved(),"Existing footprint survived its switch being off");
            h.succeed();
        }finally{previous.apply();}
    }
    private static void check(GameTestHelper h,boolean condition,String message){if(!condition)h.fail(message);}
    @GameTest(template="empty",batch="config_gui",timeoutTicks=20)
    public static void configRejectsMalformedAndUnauthorizedUpdates(GameTestHelper h){
        var original=ConfigValues.current();var tag=original.tag();
        check(h,ConfigValues.parse(tag)!=null,"Current settings rejected");
        tag.putDouble("severChance",Double.NaN);check(h,ConfigValues.parse(tag)==null,"NaN accepted");
        tag=original.tag();tag.putDouble("severChance",1.01);check(h,ConfigValues.parse(tag)==null,"Probability above one accepted");
        tag=original.tag();tag.putDouble("bleedDurationTicks",100.5);check(h,ConfigValues.parse(tag)==null,"Fractional tick accepted");
        tag=original.tag();tag.putInt("maxCutsPerLimb",0);check(h,ConfigValues.parse(tag)==null,"Zero cut limit accepted");
        tag=original.tag();tag.putInt("maxCutsPerLimb",17);check(h,ConfigValues.parse(tag)==null,"Excessive cut limit accepted");
        tag=original.tag();tag.putInt("maxCorpseCuts",-1);check(h,ConfigValues.parse(tag)==null,"Negative corpse cut limit accepted");
        tag=original.tag();tag.putInt("maxCorpseCuts",65);check(h,ConfigValues.parse(tag)==null,"Excessive corpse cut limit accepted");
        tag=original.tag();tag.remove("weaponTrajectoryCuts");check(h,ConfigValues.parse(tag)==null,"Partial update could reset missing values");
        var server=h.getLevel().getServer();var profile=new GameProfile(java.util.UUID.randomUUID(),"ConfigPermissionQA");var player=new ServerPlayer(server,h.getLevel(),profile);
        check(h,!ConfigPackets.canEdit(player),"Unprivileged player may edit configuration");
        check(h,!ConfigPackets.apply(player,ConfigValues.defaults().tag()),"Unprivileged update accepted");
        check(h,!ConfigPackets.apply(null,ConfigValues.defaults().tag()),"Missing sender accepted");
        check(h,ConfigValues.current().tag().equals(original.tag()),"Rejected update changed settings");h.succeed();
    }
    @GameTest(template="empty",batch="config_gui",timeoutTicks=20)
    public static void adminUpdatePersistsAllTogglesAndNumericValues(GameTestHelper h){
        var original=ConfigValues.current();var server=h.getLevel().getServer();var profile=new GameProfile(java.util.UUID.randomUUID(),"ConfigAdminQA");var player=new ServerPlayer(server,h.getLevel(),profile);
        server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(profile,2,false));
        try{
            check(h,ConfigPackets.canEdit(player),"Administrator cannot edit configuration");
            var changed=original.tag();changed.putDouble("severChance",.63);changed.putInt("bleedDurationTicks",1800);changed.putBoolean("weaponTrajectoryCuts",true);changed.putBoolean("allowSeverPlayers",false);
            changed.putInt("maxCutsPerLimb",4);
            changed.putBoolean("simultaneousLimbCuts",false);
            changed.putInt("maxCorpseCuts",12);
            for(var option:ConfigValues.Option.values())if(SeverConfig.detailOptions().contains(option.config))changed.putBoolean(option.key,true);
            check(h,ConfigPackets.apply(player,changed),"Valid administrator update rejected");
            check(h,SeverConfig.CHANCE.get()==.63 && SeverConfig.BLEED_TICKS.get()==1800 && SeverConfig.WEAPON_CUTS.get() && !SeverConfig.PLAYERS.get(),"Settings did not reach server config");
            check(h,ConfigValues.current().tag().equals(changed),"Applied settings differ from snapshot");
        }finally{original.apply();server.getPlayerList().deop(profile);}
        h.succeed();
    }
}
