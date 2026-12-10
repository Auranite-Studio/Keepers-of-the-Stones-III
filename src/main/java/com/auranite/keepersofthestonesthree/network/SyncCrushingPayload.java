package com.auranite.keepersofthestonesthree.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncCrushingPayload(boolean stoneActive, int crushingStacks, boolean earthquakeArmed) implements CustomPacketPayload {
    public static final String CLIENT_TAG = "Kots3ClientCrushing";
    public static final String CLIENT_ARMED_TAG = "Kots3ClientEarthquakeArmed";
    public static final Type<SyncCrushingPayload> TYPE = new Type<>(ResourceLocation.parse("kots:sync_crushing"));
    public static final StreamCodec<FriendlyByteBuf, SyncCrushingPayload> STREAM_CODEC =
            StreamCodec.ofMember(SyncCrushingPayload::encode, SyncCrushingPayload::new);

    private SyncCrushingPayload(FriendlyByteBuf buffer) {
        this(buffer.readBoolean(), buffer.readVarInt(), buffer.readBoolean());
    }

    private void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(stoneActive);
        buffer.writeVarInt(crushingStacks);
        buffer.writeBoolean(earthquakeArmed);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            CompoundTag data = context.player().getPersistentData();
            if (stoneActive) {
                data.putInt(CLIENT_TAG, Math.max(0, crushingStacks));
                data.putBoolean(CLIENT_ARMED_TAG, earthquakeArmed);
            } else {
                data.remove(CLIENT_TAG);
                data.remove(CLIENT_ARMED_TAG);
            }
        });
    }

    @Override
    public Type<SyncCrushingPayload> type() {
        return TYPE;
    }
}
