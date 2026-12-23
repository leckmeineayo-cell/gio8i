package com.zombienights.client;

import com.zombienights.ZombieNights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Волна зомби на клиенте: полоска сверху и музыка, пока волна не побеждена. */
@Mod.EventBusSubscriber(modid = ZombieNights.MODID, value = Dist.CLIENT)
public final class WaveClient {

    /** Музыка, которая играет по кругу, пока идёт волна. */
    private static final class WaveMusic extends AbstractSoundInstance {
        WaveMusic(SoundEvent event) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.relative = true;
        }
    }

    private static int total;
    private static int alive;
    /** Сколько тиков назад пришли данные от сервера (сервер шлёт их минимум раз в 2 секунды). */
    private static int sinceUpdate;
    /** Плавно показываемая доля полоски (0..1). */
    private static float shown = 1.0F;
    private static WaveMusic music;

    private WaveClient() {
    }

    public static void onWave(int newTotal, int newAlive) {
        if (newTotal <= 0) {
            total = 0;
            alive = 0;
            return;
        }
        if (total <= 0) {
            shown = 1.0F;
        }
        total = newTotal;
        alive = Math.max(0, Math.min(newAlive, newTotal));
        sinceUpdate = 0;
    }

    public static boolean active() {
        return total > 0;
    }

    public static float shown() {
        return shown;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            total = 0;
            alive = 0;
            stopMusic(mc);
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (total > 0 && ++sinceUpdate > 200) {
            // сервер давно ничего не присылал: считаем, что волны нет
            total = 0;
            alive = 0;
        }

        if (total > 0) {
            float target = (float) alive / (float) total;
            shown += (target - shown) * 0.25F;
            if (Math.abs(target - shown) < 0.002F) {
                shown = target;
            }
            if (music == null) {
                mc.getMusicManager().stopPlaying();
                music = new WaveMusic(ZombieNights.WAVE_MUSIC.get());
                mc.getSoundManager().play(music);
            }
        } else {
            stopMusic(mc);
        }
    }

    private static void stopMusic(Minecraft mc) {
        if (music != null) {
            mc.getSoundManager().stop(music);
            music = null;
        }
    }
}
