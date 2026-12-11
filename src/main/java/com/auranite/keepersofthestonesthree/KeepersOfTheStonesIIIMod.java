package com.auranite.keepersofthestonesthree;

import com.auranite.keepersofthestonesthree.effect.Kots3Effects;
import com.auranite.keepersofthestonesthree.event.ElementalStoneCuriosHandler;
import com.auranite.keepersofthestonesthree.event.FireStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.event.WindStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.event.EarthStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.event.WaterStoneAbilityHandler;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.item.Kots3Tabs;
import com.auranite.keepersofthestonesthree.network.SyncFlamePointsPayload;
import com.auranite.keepersofthestonesthree.network.SyncCrushingPayload;
import com.auranite.keepersofthestonesthree.network.SyncPureWaterPayload;
import net.neoforged.fml.ModContainer;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.util.thread.SidedThreadGroups;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.IEventBus;

import net.minecraft.util.Tuple;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.FriendlyByteBuf;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.Map;
import java.util.List;
import java.util.HashMap;
import java.util.Collection;
import java.util.ArrayList;

@Mod("kots")
public class KeepersOfTheStonesIIIMod {
    public static final Logger LOGGER = LogManager.getLogger(KeepersOfTheStonesIIIMod.class);
    public static final String MODID = "kots";

    public KeepersOfTheStonesIIIMod(IEventBus modEventBus, ModContainer modContainer) {

        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(new ElementalStoneCuriosHandler());
        NeoForge.EVENT_BUS.register(new FireStoneAbilityHandler());
        NeoForge.EVENT_BUS.register(new WindStoneAbilityHandler());
        NeoForge.EVENT_BUS.register(new EarthStoneAbilityHandler());
        NeoForge.EVENT_BUS.register(new WaterStoneAbilityHandler());
        modEventBus.addListener(this::registerNetworking);

        // Register mod items and tabs
        Kots3Items.REGISTRY.register(modEventBus);
        Kots3Tabs.REGISTRY.register(modEventBus);
        Kots3Effects.REGISTRY.register(modEventBus);
    }


    private static boolean networkingRegistered = false;
    private static final Map<CustomPacketPayload.Type<?>, NetworkMessage<?>> MESSAGES = new HashMap<>();

    private record NetworkMessage<T extends CustomPacketPayload>(StreamCodec<? extends FriendlyByteBuf, T> reader,
                                                                 IPayloadHandler<T> handler) {
    }

    public static <T extends CustomPacketPayload> void addNetworkMessage(CustomPacketPayload.Type<T> id, StreamCodec<? extends FriendlyByteBuf, T> reader, IPayloadHandler<T> handler) {
        if (networkingRegistered)
            throw new IllegalStateException("Cannot register new network messages after networking has been registered");
        MESSAGES.put(id, new NetworkMessage<>(reader, handler));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void registerNetworking(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(MODID);
        registrar.playToClient(SyncFlamePointsPayload.TYPE, SyncFlamePointsPayload.STREAM_CODEC,
                (payload, context) -> payload.handle(context));
        registrar.playToClient(SyncCrushingPayload.TYPE, SyncCrushingPayload.STREAM_CODEC,
                (payload, context) -> payload.handle(context));
        registrar.playToClient(SyncPureWaterPayload.TYPE, SyncPureWaterPayload.STREAM_CODEC,
                (payload, context) -> payload.handle(context));
        MESSAGES.forEach((id, networkMessage) -> registrar.playBidirectional(id, ((NetworkMessage) networkMessage).reader(), ((NetworkMessage) networkMessage).handler()));

        networkingRegistered = true;
    }

    private static final Collection<Tuple<Runnable, Integer>> workQueue = new ConcurrentLinkedQueue<>();

    public static void queueServerWork(int tick, Runnable action) {
        if (Thread.currentThread().getThreadGroup() == SidedThreadGroups.SERVER)
            workQueue.add(new Tuple<>(action, tick));
    }

    @SubscribeEvent
    public void tick(ServerTickEvent.Post event) {
        if (workQueue.isEmpty()) {
            return;
        }
        List<Tuple<Runnable, Integer>> actions = new ArrayList<>();
        workQueue.forEach(work -> {
            work.setB(work.getB() - 1);
            if (work.getB() == 0)
                actions.add(work);
        });
        actions.forEach(e -> e.getA().run());
        workQueue.removeAll(actions);
    }
}
