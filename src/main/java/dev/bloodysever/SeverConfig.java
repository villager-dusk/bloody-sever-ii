package dev.bloodysever;

import net.minecraftforge.common.ForgeConfigSpec;

public final class SeverConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue BLOOD_TRAILS, CORPSE_TRAILS, PHASED_BLOOD, DIRECTIONAL_BLOOD, WALL_FLOW, PIXEL_BLOOD, EDGE_FLOW, POOL_FUSION, BODY_DETAILS, WATER_CLOUDS;
    public static final ForgeConfigSpec.DoubleValue CHANCE, DAMAGE, AIM_TOLERANCE;
    public static final ForgeConfigSpec.BooleanValue BLOOD_SOUNDS;
    public static final ForgeConfigSpec.DoubleValue BLOOD_SOUND_VOLUME;
    public static final ForgeConfigSpec.BooleanValue PROGRESSIVE_CUTS,ROUGH_CUTS;
    public static final ForgeConfigSpec.IntValue BLEED_TICKS, INTERVAL, LIMB_LIFETIME, MAX_BLOOD, BLOOD_MULTIPLIER, MAX_CUTS, MAX_CORPSE_CUTS, MAX_DECALS, DECAL_LIFETIME;
    public static final ForgeConfigSpec.IntValue BURST_MIST_LIFETIME;
    public static final ForgeConfigSpec.BooleanValue PLAYERS, AIM_ASSIST, WEAPON_CUTS, PATCH_CORPSES, SCREEN_BLOOD, WATER_BLOOD, MULTI_CUTS, CUT_SOUND, CUT_SHAKE, CUT_HITSTOP, ENTITY_BLOOD;
    static {
        var b = new ForgeConfigSpec.Builder();
        PHASED_BLOOD=b.comment("2.1 detail: burst, pulse and late drip stages. Disabled uses the simpler original spray.").define("phasedBloodSpray",false);
        DIRECTIONAL_BLOOD=b.comment("2.1 detail: stretch surface splashes along impact direction.").define("directionalBloodImpacts",false);
        PIXEL_BLOOD=b.define("pixelBloodStyle",false);
        EDGE_FLOW=b.comment("Fresh blood pools can spill down exposed block edges.").define("bloodEdgeFlow",false);
        WALL_FLOW=b.comment("2.1 detail: branching wall rivulets and transfer to touching surfaces. Disabled keeps simple wall stains and drips.").define("advancedWallBloodFlow",false);
        POOL_FUSION=b.comment("2.1 detail: generate connected blood pool contours. Disabled skips contour mesh generation.").define("fusedBloodPools",false);
        BODY_DETAILS=b.comment("2.1 detail: directional body stains, material differences, rivulets and movement shedding. Basic attached stains remain available separately.").define("detailedEntityBlood",false);
        WATER_CLOUDS=b.comment("2.1 detail: rolling translucent blood clouds and smoothed water color. Disabled keeps basic water tint.").define("volumetricWaterBlood",false);
        BLOOD_TRAILS=b.comment("2.1 detail: finite bloody footprints. Replaces the old bloodTrails option so existing 2.1.0 worlds also default to off.").define("bloodFootprints",false);
        CORPSE_TRAILS=b.comment("2.1 detail: blood smears from moving corpses and fragments.").define("bloodCorpseTrails",false);
        CHANCE = b.comment("Chance per successful player-owned melee, projectile or skill hit; 1 = always.").defineInRange("severChance", 0.8, 0, 1);
        DAMAGE = b.comment("Health points per wound per bleeding pulse.").defineInRange("bleedDamage", 1.0, 0, 40);
        BLEED_TICKS = b.defineInRange("bleedDurationTicks", 1200, 20, 72000);
        BURST_MIST_LIFETIME = b.comment("Cut burst mist lifetime in ticks (20 ticks = 1 second).").defineInRange("burstMistLifetimeTicks",10,1,60);
        INTERVAL = b.defineInRange("bleedDamageIntervalTicks", 20, 10, 1200);
        LIMB_LIFETIME = b.defineInRange("limbLifetimeTicks", 1800, 40, 72000);
        MAX_BLOOD = b.comment("Maximum independent airborne blood droplets per dimension.").defineInRange("maxExtraBloodEntities",480,0,2000);
        MAX_DECALS=b.comment("Maximum blood patches per dimension; nearby wet impacts merge.").defineInRange("maxBloodDecals",600,0,4000);
        DECAL_LIFETIME=b.comment("Surface blood lifetime including drying. Rain and water wash it away.").defineInRange("bloodDecalLifetimeTicks",6000,100,72000);
        BLOOD_MULTIPLIER = b.comment("Blood volume multiplier; does not multiply bleeding damage.").defineInRange("bloodVolumeMultiplier", 3, 1, 10);
        MAX_CUTS = b.comment("Maximum successful trajectory cuts per anatomical region, including torso. One linked cut counts once for each affected region. Existing cuts are retained when lowered.").defineInRange("maxCutsPerLimb", 3, 1, 16);
        MAX_CORPSE_CUTS=b.comment("Maximum successful postmortem dismemberments per retained corpse; independent of living-limb limits. 0 disables corpse dismemberment. One multi-region operation counts once. Misses do not count.").defineInRange("maxCorpseCuts",8,0,64);
        PLAYERS = b.define("allowSeverPlayers", true);
        AIM_ASSIST = b.comment("Prefer remaining limbs under the player's server-side eye/look ray. Fall back to weapon-bone distance if the ray misses all remaining limbs.").define("crosshairLimbPriority", true);
        AIM_TOLERANCE = b.comment("Extra aim allowance in blocks beyond the limb's approximate radius.").defineInRange("crosshairTolerance", 0.08, 0, 0.5);
        WEAPON_CUTS = b.comment("True: cut Epic Fight humanoid skin and armor along the animated weapon's sweep plane. Never fall back to whole-limb drops in this mode.","False: detach whole anatomical limbs. Only affects new cuts; existing wounds retain their saved shape.").define("weaponTrajectoryCuts",false);
        PATCH_CORPSES=b.comment("Preserve the frozen final body of entities with an Epic Fight patch, using limbLifetimeTicks from the time of death.").define("retainPatchedCorpses",true);
        SCREEN_BLOOD=b.comment("Nearby players receive directional, occlusion-checked blood spatters on their screen.").define("nearbyScreenBlood",true);
        WATER_BLOOD=b.comment("Blood entering water temporarily tints connected nearby water; does not replace blocks.").define("bloodInWater",true);
        MULTI_CUTS=b.comment("Trajectory cutting only: true cuts multiple body regions along one plane; false clips only the struck region. Existing fragments and cut histories are preserved.").define("simultaneousLimbCuts",true);
        CUT_SOUND=b.comment("Play a wet blade cutting sound after a successful live or corpse split.").define("cuttingSounds",true);
        CUT_SHAKE=b.comment("Short camera impulse after a successful live or corpse split.").define("cuttingScreenShake",true);
        CUT_HITSTOP=b.comment("Briefly slow the attack animation after an actual cut; never pauses the world.").define("cuttingHitStop",true);
        ENTITY_BLOOD=b.comment("Blood droplets leave attached surface stains on entities; water washes them away.").define("entityBloodStains",true);
        BLOOD_SOUNDS=b.comment("Optional blood spray, drops, surface splashes and wet pool sounds. Off by default; independent of cuttingSounds.").define("bloodSounds",false);
        BLOOD_SOUND_VOLUME=b.comment("Blood sound volume from 0 to 1, also affected by the Players and Master sound sliders. Does not change cutting sounds.").defineInRange("bloodSoundVolume",.65,0,1);
        PROGRESSIVE_CUTS=b.comment("Accumulate cutting work around the same anatomical position instead of severing on the first successful hit. OFF by default.","Normally 2-4 distinct hits: required hits = clamp(ceil(16 / effective hit damage), 2, 4). Cut chance still applies to finishing attempts.","Hits within 0.16 bind-model blocks share work. Records are limited to 24 sites per target; turning and posing do not reset matching wounds.").define("progressiveDismemberment",false);
        ROUGH_CUTS=b.comment("Render uneven flesh cut surfaces and small torn-edge flaps. OFF by default.","Preserves the sealed base and existing physical cut planes; this is a bounded visual treatment, not soft-body tissue simulation.").define("roughCutSurfaces",false);
        SPEC = b.build();
    }
    public static java.util.List<ForgeConfigSpec.BooleanValue> detailOptions(){return java.util.List.of(PHASED_BLOOD,DIRECTIONAL_BLOOD,WALL_FLOW,POOL_FUSION,BODY_DETAILS,WATER_CLOUDS,BLOOD_TRAILS,CORPSE_TRAILS);}
}


