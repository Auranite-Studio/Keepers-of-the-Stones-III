package com.auranite.keepersofthestonesthree.client;

import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncCrushingPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = "kots", value = Dist.CLIENT)
public final class CrushingOverlay {
    private static final int ICON_SIZE = 16;
    private static final ResourceLocation EARTH_ICON = ResourceLocation.parse("kots:textures/gui/earth_element.png");
    private static final ResourceLocation EMPTY_EARTH_ICON = ResourceLocation.parse("kots:textures/gui/earth_element_empty.png");
    private static final ResourceLocation ARMED_EARTH_ICON = ResourceLocation.parse("kots:textures/gui/earth_element_armed.png");

    private CrushingOverlay() {}

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.EXPERIENCE_LEVEL, ResourceLocation.parse("kots:crushing"), CrushingOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || !minecraft.player.isAlive()
                || minecraft.player.isSpectator() || !minecraft.player.isHolding(Kots3Items.EARTH_HAMMER.get())
                || !minecraft.player.getPersistentData().contains(SyncCrushingPayload.CLIENT_TAG)) return;
        var data = minecraft.player.getPersistentData();
        boolean armed = data.getBoolean(SyncCrushingPayload.CLIENT_ARMED_TAG);
        boolean available = armed || data.getInt(SyncCrushingPayload.CLIENT_TAG) > 0;
        int x = (graphics.guiWidth() - ICON_SIZE) / 2;
        int y = graphics.guiHeight() - 78;
        ResourceLocation icon = armed ? ARMED_EARTH_ICON : available ? EARTH_ICON : EMPTY_EARTH_ICON;
        graphics.blit(icon,
                x, y, 0.0F, 0.0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
    }
}
