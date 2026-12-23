package com.zombienights.network;

import com.zombienights.ZombieNights;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

public final class Network {

    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(new ResourceLocation(ZombieNights.MODID, "main"))
            .clientAcceptedVersions((status, versions) -> true)
            .serverAcceptedVersions((status, versions) -> true)
            .networkProtocolVersion(1)
            .simpleChannel();

    private Network() {
    }

    public static void register() {
        CHANNEL.messageBuilder(WavePacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WavePacket::encode)
                .decoder(WavePacket::decode)
                .consumerMainThread(WavePacket::handle)
                .add();
    }

    /** total = 0 означает, что волны сейчас нет. */
    public static void sendWave(ServerPlayer player, int total, int alive) {
        CHANNEL.send(new WavePacket(total, alive), PacketDistributor.PLAYER.with(player));
    }
}
