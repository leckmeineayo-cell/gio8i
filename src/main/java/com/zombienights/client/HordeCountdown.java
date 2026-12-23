package com.zombienights.client;

import com.zombienights.NightSpawner;
import com.zombienights.ZombieNights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * За 3:25 до 00:00 включается музыка, а часы начинают гореть красным и время от времени трястись.
 * 3:25 это 205 секунд, то есть 4100 тиков (игровые сутки идут 20 тиков в секунду).
 */
@Mod.EventBusSubscriber(modid = ZombieNights.MODID, value = Dist.CLIENT)
public final class HordeCountdown {

    /** За сколько тиков до орды всё начинается: 3 минуты 25 секунд. */
    public static final long COUNTDOWN_TICKS = (3 * 60 + 25) * 20L;
    public static final long COUNTDOWN_START = NightSpawner.HORDE_START - COUNTDOWN_TICKS;
    /** Если зашёл в мир уже посреди отсчёта и опоздал больше чем на 10 секунд, музыку не включаем. */
    private static final long LATE_LIMIT = 200L;

    private static final Random RANDOM = new Random();

    private static SimpleSoundInstance music;
    private static boolean played;

    private static boolean countdown;
    private static long remaining;
    private static int shakeLeft;
    private static int nextShake = 40;
    private static int shakeX;
    private static int shakeY;

    private HordeCountdown() {
    }

    public static boolean isCountdown() {
        return countdown;
    }

    public static int shakeX() {
        return shakeX;
    }

    public static int shakeY() {
        return shakeY;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level.dimension() != Level.OVERWORLD) {
            reset(mc);
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        long timeOfDay = mc.level.getDayTime() % 24000L;
        boolean inWindow = timeOfDay >= COUNTDOWN_START && timeOfDay < NightSpawner.HORDE_START;
        if (!inWindow) {
            // окно закончилось (наступил 00:00, проспали ночь, поменяли время): всё выключаем
            reset(mc);
            return;
        }

        countdown = true;
        remaining = NightSpawner.HORDE_START - timeOfDay;

        // музыка
        if (!played && timeOfDay - COUNTDOWN_START <= LATE_LIMIT) {
            played = true;
            mc.getMusicManager().stopPlaying();
            music = SimpleSoundInstance.forMusic(ZombieNights.HORDE_MUSIC.get());
            mc.getSoundManager().play(music);
        }

        // тряска: чем ближе полночь, тем чаще и сильнее
        if (shakeLeft > 0) {
            shakeLeft--;
            if (shakeLeft % 2 == 0) {
                int amp = remaining < 1200L ? 5 : 3;
                shakeX = RANDOM.nextInt(amp * 2 + 1) - amp;
                shakeY = RANDOM.nextInt(amp * 2 + 1) - amp;
            }
            if (shakeLeft == 0) {
                shakeX = 0;
                shakeY = 0;
            }
        } else {
            shakeX = 0;
            shakeY = 0;
            if (--nextShake <= 0) {
                shakeLeft = 10 + RANDOM.nextInt(15);
                nextShake = 30 + (int) (remaining / 40L) + RANDOM.nextInt(40);
            }
        }
    }

    private static void reset(Minecraft mc) {
        if (music != null) {
            mc.getSoundManager().stop(music);
            music = null;
        }
        played = false;
        countdown = false;
        shakeLeft = 0;
        nextShake = 40;
        shakeX = 0;
        shakeY = 0;
    }
}
