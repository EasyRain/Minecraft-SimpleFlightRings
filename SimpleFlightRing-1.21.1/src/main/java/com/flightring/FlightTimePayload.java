package com.flightring;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client payload carrying the server-authoritative total remaining
 * flight time (in seconds) and the active ring's flight modifiers (cloudstride horizontal,
 * updraft vertical, efficiency horizontal), including rings stored inside backpacks.
 */
public record FlightTimePayload(int totalSeconds, int cloudstridePercent, int updraftPercent,
                                int efficiencyPercent)
        implements CustomPacketPayload {

    public static final Type<FlightTimePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, "flight_time"));

    public static final StreamCodec<ByteBuf, FlightTimePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            FlightTimePayload::totalSeconds,
            ByteBufCodecs.VAR_INT,
            FlightTimePayload::cloudstridePercent,
            ByteBufCodecs.VAR_INT,
            FlightTimePayload::updraftPercent,
            ByteBufCodecs.VAR_INT,
            FlightTimePayload::efficiencyPercent,
            FlightTimePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
