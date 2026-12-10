package com.auranite.keepersofthestonesthree.client;

import com.auranite.keepersofthestonesthree.KeepersOfTheStonesIIIMod;
import com.auranite.keepersofthestonesthree.ability.FireStoneState;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncFlamePointsPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = KeepersOfTheStonesIIIMod.MODID, value = Dist.CLIENT)
public final class FlamePointsOverlay {
    private static final int ICON_SIZE = 16;
    private static final int ICON_GAP = 2;
    private static final ResourceLocation FULL_FLAME = ResourceLocation.fromNamespaceAndPath(
            KeepersOfTheStonesIIIMod.MODID, "textures/gui/flame_full.png");
    private static final ResourceLocation EMPTY_FLAME = ResourceLocation.fromNamespaceAndPath(
            KeepersOfTheStonesIIIMod.MODID, "textures/gui/flame_empty.png");

    private FlamePointsOverlay() {}

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.EXPERIENCE_LEVEL,
                ResourceLocation.fromNamespaceAndPath(KeepersOfTheStonesIIIMod.MODID, "flame_points"),
                FlamePointsOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || !minecraft.player.isAlive()
                || minecraft.player.isSpectator()
                || !minecraft.player.isHolding(Kots3Items.FIRE_SWORD.get())
                || !minecraft.player.getPersistentData().contains(SyncFlamePointsPayload.CLIENT_TAG)) {
            return;
        }
        int flamePoints = minecraft.player.getPersistentData().getInt(SyncFlamePointsPayload.CLIENT_TAG);
        int width = FireStoneState.FLAME_COST * ICON_SIZE + (FireStoneState.FLAME_COST - 1) * ICON_GAP;
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() - 78;
        for (int i = 0; i < FireStoneState.FLAME_COST; i++) {
            graphics.blit(i < flamePoints ? FULL_FLAME : EMPTY_FLAME,
                    x + i * (ICON_SIZE + ICON_GAP), y, 0.0F, 0.0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
        }
    }
}
