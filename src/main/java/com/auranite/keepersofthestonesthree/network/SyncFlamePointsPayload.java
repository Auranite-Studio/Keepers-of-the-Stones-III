package com.auranite.keepersofthestonesthree.network;

import com.auranite.keepersofthestonesthree.KeepersOfTheStonesIIIMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncFlamePointsPayload(boolean stoneActive, int flamePoints) implements CustomPacketPayload {
    public static final String CLIENT_TAG = "Kots3ClientFlamePoints";
    public static final Type<SyncFlamePointsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(KeepersOfTheStonesIIIMod.MODID, "sync_flame_points"));
    public static final StreamCodec<FriendlyByteBuf, SyncFlamePointsPayload> STREAM_CODEC =
            StreamCodec.ofMember(SyncFlamePointsPayload::encode, SyncFlamePointsPayload::new);

    private SyncFlamePointsPayload(FriendlyByteBuf buffer) {
        this(buffer.readBoolean(), buffer.readVarInt());
    }

    private void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(stoneActive);
        buffer.writeVarInt(flamePoints);
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            CompoundTag data = context.player().getPersistentData();
            if (stoneActive) {
                data.putInt(CLIENT_TAG, Math.max(0, flamePoints));
            } else {
                data.remove(CLIENT_TAG);
            }
        });
    }

    @Override
    public Type<SyncFlamePointsPayload> type() {
        return TYPE;
    }
}
