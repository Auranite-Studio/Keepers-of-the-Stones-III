package com.auranite.keepersofthestonesthree.network;

import com.auranite.keepersofthestonesthree.ability.WaterStoneState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncPureWaterPayload(boolean stoneActive, int pureWaterPoints) implements CustomPacketPayload {
    public static final String CLIENT_TAG = "Kots3ClientPureWaterPoints";
    public static final Type<SyncPureWaterPayload> TYPE = new Type<>(ResourceLocation.parse("kots:sync_pure_water"));
    public static final StreamCodec<FriendlyByteBuf, SyncPureWaterPayload> STREAM_CODEC =
            StreamCodec.ofMember(SyncPureWaterPayload::encode, SyncPureWaterPayload::new);

    private SyncPureWaterPayload(FriendlyByteBuf buffer) {
        this(buffer.readBoolean(), buffer.readVarInt());
    }

    private void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(stoneActive);
        buffer.writeVarInt(pureWaterPoints);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            CompoundTag data = context.player().getPersistentData();
            if (stoneActive) {
                data.putInt(CLIENT_TAG, Math.clamp(pureWaterPoints, 0, WaterStoneState.MAX_PURE_WATER_POINTS));
            } else {
                data.remove(CLIENT_TAG);
            }
        });
    }

    @Override
    public Type<SyncPureWaterPayload> type() {
        return TYPE;
    }
}
