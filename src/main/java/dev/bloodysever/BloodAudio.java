package dev.bloodysever;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Short server-triggered sounds. Never emit a voice for each rendered particle. */
public final class BloodAudio {
    private BloodAudio() {}
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, BloodySever.ID);
    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(new ResourceLocation(BloodySever.ID, name), 12));
    }
    public static final RegistryObject<SoundEvent> SPRAY = register("blood_spray");
    public static final RegistryObject<SoundEvent> SPLATTER = register("blood_splatter");
    public static final RegistryObject<SoundEvent> POOL = register("blood_pool");
    public static final RegistryObject<SoundEvent> DRIP = register("blood_drip");
    private static final Map<ServerLevel, Budget> BUDGETS = new WeakHashMap<>();

    /** Bounded, constant-time cell lookup; all impact variants share a cooldown. */
    static final class Budget {
        record Cell(int x, int y, int z, boolean spray) {}
        private final LinkedHashMap<Cell, Long> next = new LinkedHashMap<>(64, .75F, true);
        private long tick = Long.MIN_VALUE;
        private int voices;
        boolean acquire(long now, Vec3 point, boolean spray) {
            if (now != tick) { tick = now; voices = 0; }
            if (voices >= 12) return false;
            var pos = BlockPos.containing(point);
            var cell = new Cell(Math.floorDiv(pos.getX(), 4), Math.floorDiv(pos.getY(), 4), Math.floorDiv(pos.getZ(), 4), spray);
            if (now < next.getOrDefault(cell, Long.MIN_VALUE)) return false;
            next.put(cell, now + (spray ? 14 : 6));
            if (next.size() > 2048) next.remove(next.keySet().iterator().next());
            voices++;
            return true;
        }
        int size() { return next.size(); }
    }

    public static void unload(ServerLevel level) { BUDGETS.remove(level); }
    private static void play(ServerLevel level, Vec3 point, RegistryObject<SoundEvent> sound, float gain, boolean spray) {
        if (!SeverConfig.BLOOD_SOUNDS.get() || SeverConfig.BLOOD_SOUND_VOLUME.get() <= 0) return;
        if (!BUDGETS.computeIfAbsent(level, key -> new Budget()).acquire(level.getGameTime(), point, spray)) return;
        float volume = gain * SeverConfig.BLOOD_SOUND_VOLUME.get().floatValue();
        level.playSound(null, point.x, point.y, point.z, sound.get(), SoundSource.PLAYERS,
            volume, .92F + level.random.nextFloat() * .16F);
    }

    public static void spray(ServerLevel level, Vec3 point, int count, double speed) {
        if (count < 1 || speed < .12) return; // Quiet late-stage oozing does not hiss continuously.
        play(level, point, SPRAY, .34F, true);
    }

    public static void impact(ServerLevel level, Vec3 point, float amount, double speed, boolean wetPool) {
        if (!(amount > 0) || speed < .035) return;
        var sound = wetPool ? POOL : amount < .012F ? DRIP : SPLATTER;
        play(level, point, sound, wetPool ? .30F : amount < .012F ? .12F : .23F, false);
    }
}
