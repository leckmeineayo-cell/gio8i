package com.zombienights.network;

import com.zombienights.client.WaveClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.event.network.CustomPayloadEvent;

/** Сервер -> клиент: сколько зомби в текущей волне и сколько из них ещё живы (total = 0: волны нет). */
public final class WavePacket {
    public final int total;
    public final int alive;

    public WavePacket(int total, int alive) {
        this.total = total;
        this.alive = alive;
    }

    public static void encode(WavePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.total);
        buf.writeVarInt(msg.alive);
    }

    public static WavePacket decode(FriendlyByteBuf buf) {
        int total = buf.readVarInt();
        int alive = buf.readVarInt();
        return new WavePacket(total, alive);
    }

    public static void handle(WavePacket msg, CustomPayloadEvent.Context ctx) {
        WaveClient.onWave(msg.total, msg.alive);
    }
}
