package dev.bloodysever;

import java.io.IOException;
import java.nio.file.*;
import net.minecraft.nbt.*;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.loading.FMLPaths;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;

/** One validated value set shared by the configuration screen and server packets. */
public final class ConfigValues {
    public enum Option {
        CHANCE("severChance",SeverConfig.CHANCE,0,1,100,false),
        PLAYERS("allowSeverPlayers",SeverConfig.PLAYERS),
        CUTS("weaponTrajectoryCuts",SeverConfig.WEAPON_CUTS),
        AIM("crosshairLimbPriority",SeverConfig.AIM_ASSIST),
        TOLERANCE("crosshairTolerance",SeverConfig.AIM_TOLERANCE,0,.5,1,false),
        LIFETIME("limbLifetimeTicks",SeverConfig.LIMB_LIFETIME,40,72000,.05,true),
        CAP("maxExtraBloodEntities",SeverConfig.MAX_BLOOD,0,2000,1,true),
        DURATION("bleedDurationTicks",SeverConfig.BLEED_TICKS,20,72000,.05,true),
        DAMAGE("bleedDamage",SeverConfig.DAMAGE,0,40,1,false),
        INTERVAL("bleedDamageIntervalTicks",SeverConfig.INTERVAL,10,1200,.05,true),
        MULTIPLIER("bloodVolumeMultiplier",SeverConfig.BLOOD_MULTIPLIER,1,10,1,true),
        MAX_CUTS("maxCutsPerLimb",SeverConfig.MAX_CUTS,1,16,1,true),
        CORPSES("retainPatchedCorpses",SeverConfig.PATCH_CORPSES),
        SCREEN("nearbyScreenBlood",SeverConfig.SCREEN_BLOOD),
        WATER("bloodInWater",SeverConfig.WATER_BLOOD),
        MULTI_CUTS("simultaneousLimbCuts",SeverConfig.MULTI_CUTS),
        CORPSE_CUTS("maxCorpseCuts",SeverConfig.MAX_CORPSE_CUTS,0,64,1,true),
        SOUND("cuttingSounds",SeverConfig.CUT_SOUND),
        SHAKE("cuttingScreenShake",SeverConfig.CUT_SHAKE),
        HITSTOP("cuttingHitStop",SeverConfig.CUT_HITSTOP),
        ENTITY_BLOOD("entityBloodStains",SeverConfig.ENTITY_BLOOD), DECALS("maxBloodDecals",SeverConfig.MAX_DECALS,0,4000,1,true), DECAL_TIME("bloodDecalLifetimeTicks",SeverConfig.DECAL_LIFETIME,100,72000,.05,true),
        PHASED_BLOOD("phasedBloodSpray",SeverConfig.PHASED_BLOOD),
        DIRECTIONAL_BLOOD("directionalBloodImpacts",SeverConfig.DIRECTIONAL_BLOOD),
        WALL_FLOW("advancedWallBloodFlow",SeverConfig.WALL_FLOW),
        POOL_FUSION("fusedBloodPools",SeverConfig.POOL_FUSION),
        BODY_DETAILS("detailedEntityBlood",SeverConfig.BODY_DETAILS),
        WATER_CLOUDS("volumetricWaterBlood",SeverConfig.WATER_CLOUDS),
        TRAILS("bloodFootprints",SeverConfig.BLOOD_TRAILS),
        CORPSE_TRAILS("bloodCorpseTrails",SeverConfig.CORPSE_TRAILS),
        BLOOD_SOUNDS("bloodSounds",SeverConfig.BLOOD_SOUNDS),
        BLOOD_VOLUME("bloodSoundVolume",SeverConfig.BLOOD_SOUND_VOLUME,0,1,100,false),
        PROGRESSIVE("progressiveDismemberment",SeverConfig.PROGRESSIVE_CUTS),
        ROUGH("roughCutSurfaces",SeverConfig.ROUGH_CUTS),
        MIST_LIFETIME("burstMistLifetimeTicks",SeverConfig.BURST_MIST_LIFETIME,1,60,1,true),
        EDGE_FLOW("bloodEdgeFlow",SeverConfig.EDGE_FLOW),
        PIXEL_BLOOD("pixelBloodStyle",SeverConfig.PIXEL_BLOOD);
        public final String key;public final ForgeConfigSpec.ConfigValue<?> config;
        public final double min,max,displayScale;public final boolean integer,bool;
        Option(String key,ForgeConfigSpec.ConfigValue<?> config){this(key,config,0,1,1,false,true);}
        Option(String key,ForgeConfigSpec.ConfigValue<?> config,double min,double max,double displayScale,boolean integer){this(key,config,min,max,displayScale,integer,false);}
        Option(String key,ForgeConfigSpec.ConfigValue<?> config,double min,double max,double displayScale,boolean integer,boolean bool){this.key=key;this.config=config;this.min=min;this.max=max;this.displayScale=displayScale;this.integer=integer;this.bool=bool;}
        public String label(){return "config.bloodysever."+key;}
        public String hint(){return label()+".hint";}
        public boolean valid(double value){return Double.isFinite(value) && value>=min && value<=max && (!integer || Math.abs(value-Math.rint(value))<1E-6);}
        public void put(CompoundTag tag,Object value){if(bool)tag.putBoolean(key,Boolean.TRUE.equals(value));else if(integer)tag.putInt(key,((Number)value).intValue());else tag.putDouble(key,((Number)value).doubleValue());}
        public Object value(CompoundTag tag){return bool?tag.getBoolean(key):integer?(Object)tag.getInt(key):tag.getDouble(key);}
    }
    private final CompoundTag values;
    private ConfigValues(CompoundTag values){this.values=values.copy();}
    public CompoundTag tag(){return values.copy();}
    public static ConfigValues defaults(){var tag=new CompoundTag();for(var option:Option.values())option.put(tag,option.config.getDefault());return new ConfigValues(tag);}
    public static ConfigValues current(){var tag=new CompoundTag();for(var option:Option.values())option.put(tag,option.config.get());return new ConfigValues(tag);}
    public static ConfigValues parse(CompoundTag tag){
        if(tag==null || tag.size()!=Option.values().length)return null;
        var normalized=new CompoundTag();
        for(var option:Option.values()){
            if(option.bool){if(!tag.contains(option.key,Tag.TAG_BYTE))return null;}
            else if(!tag.contains(option.key,Tag.TAG_ANY_NUMERIC) || !option.valid(tag.getDouble(option.key)))return null;
            option.put(normalized,option.value(tag));
        }
        return new ConfigValues(normalized);
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    public void applyRuntime(){for(var option:Option.values())((ForgeConfigSpec.ConfigValue)option.config).set(option.value(values));}
    public void apply(){applyRuntime();SeverConfig.SPEC.save();}
    public static Path defaultPath(){return FMLPaths.GAMEDIR.get().resolve("defaultconfigs").resolve("bloodysever-server.toml");}
    public static ConfigValues readDefaults(){
        var defaults=defaults();if(!Files.exists(defaultPath()))return defaults;
        try(var file=CommentedFileConfig.builder(defaultPath()).sync().build()){
            file.load();var tag=defaults.tag();
            for(var option:Option.values()){
                Object value=file.get(option.key);
                if(option.bool && value instanceof Boolean || !option.bool && value instanceof Number number && option.valid(number.doubleValue()))option.put(tag,value);
            }
            return new ConfigValues(tag);
        }
    }
    public void writeDefaults() throws IOException {
        Files.createDirectories(defaultPath().getParent());
        try(var file=CommentedFileConfig.builder(defaultPath()).sync().build()){
            if(Files.exists(defaultPath()))file.load();
            for(var option:Option.values())file.set(option.key,option.value(values));
            SeverConfig.SPEC.correct(file);file.save();
        }
    }
}
