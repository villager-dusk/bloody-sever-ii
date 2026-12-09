package dev.bloodysever;

import net.minecraftforge.common.ForgeConfigSpec;

/** Local visual preference, never included in authoritative world configuration packets. */
public final class PreviewConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue CUT_TRAJECTORY;
    static {
        var builder=new ForgeConfigSpec.Builder();
        CUT_TRAJECTORY=builder.comment("Show a local cut contour on the reachable, visible enemy under your aim while holding a supported melee weapon.",
            "Precision mode estimates the next basic attack, or the current attack phase. Skills, movement, timing and server state can change the actual result.",
            "Visual only; does not force a sever or change damage, chance, reach or collisions. Disabled by default.")
            .define("cutTrajectoryPreview",false);
        SPEC=builder.build();
    }
    private PreviewConfig() {}
}
