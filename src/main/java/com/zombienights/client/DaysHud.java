package com.zombienights.client;

import com.zombienights.NightSpawner;
import com.zombienights.ZombieNights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Сверху по центру экрана: сколько дней прожито, время (как на часах) и номер ночи, когда идёт орда. */
@Mod.EventBusSubscriber(modid = ZombieNights.MODID, value = Dist.CLIENT)
public final class DaysHud {

    private DaysHud() {
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) {
            return;
        }
        long dayTime = mc.level.getDayTime();
        long days = dayTime / 24000L;
        long timeOfDay = dayTime % 24000L;

        // В Майнкрафте начало суток (тик 0) это 06:00, полночь 00:00 это тик 18000
        long hour = (timeOfDay / 1000L + 6L) % 24L;
        long minute = (timeOfDay % 1000L) * 60L / 1000L;
        String clock = String.format("%02d:%02d", hour, minute);

        boolean horde = timeOfDay >= NightSpawner.HORDE_START && timeOfDay <= NightSpawner.HORDE_END;

        GuiGraphics g = event.getGuiGraphics();
        int cx = g.guiWidth() / 2;

        // Пока идёт волна зомби, сверху полоска «Волна зомби», а надписи сдвигаются ниже
        int top = 0;
        if (WaveClient.active()) {
            drawWaveBar(g, mc, cx);
            top = 24;
        }

        g.drawCenteredString(mc.font, "Прожито дней: " + days, cx, top + 4, 0xFFFFFF);
        String timeText = "Время: " + clock;
        if (HordeCountdown.isCountdown()) {
            // до орды осталось меньше 3:25: часы пульсируют красным и время от времени трясутся
            float pulse = (float) (Math.sin(System.currentTimeMillis() / 150.0) + 1.0) / 2.0F;
            int gb = (int) (pulse * 90.0F);
            int color = 0xFF000000 | (255 << 16) | (gb << 8) | gb;
            g.drawCenteredString(mc.font, timeText, cx + HordeCountdown.shakeX(),
                    top + 16 + HordeCountdown.shakeY(), color);
        } else {
            g.drawCenteredString(mc.font, timeText, cx, top + 16, horde ? 0xFF5555 : 0xFFDD55);
        }
        if (horde) {
            g.drawCenteredString(mc.font, "Ночь " + (days + 1) + ": орда!", cx, top + 28, 0xFF5555);
        }
    }

    /** Полоска как у босса: чем меньше зомби осталось в волне, тем она короче. */
    private static void drawWaveBar(GuiGraphics g, Minecraft mc, int cx) {
        int w = 182;
        int h = 13;
        int x = cx - w / 2;
        int y = 6;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        g.fill(x, y, x + w, y + h, 0xFF3A0A0A);
        int filled = Math.round(w * Math.max(0.0F, Math.min(1.0F, WaveClient.shown())));
        if (filled > 0) {
            g.fill(x, y, x + filled, y + h, 0xFFB01818);
            g.fill(x, y, x + filled, y + 2, 0xFFE04848);
        }
        g.drawCenteredString(mc.font, "Волна зомби", cx, y + 3, 0xFFFFFFFF);
    }
}
