package com.auranite.keepersofthestonesthree.client;

import com.auranite.keepersofthestonesthree.ability.WaterStoneState;
import com.auranite.keepersofthestonesthree.item.Kots3Items;
import com.auranite.keepersofthestonesthree.network.SyncPureWaterPayload;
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
public final class PureWaterOverlay {
    private static final int ICON_SIZE = 16;
    private static final int ICON_GAP = 2;
    private static final ResourceLocation FULL_DROP = ResourceLocation.parse("kots:textures/gui/pure_water_full.png");
    private static final ResourceLocation EMPTY_DROP = ResourceLocation.parse("kots:textures/gui/pure_water_empty.png");

    private PureWaterOverlay() {}

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.EXPERIENCE_LEVEL, ResourceLocation.parse("kots:pure_water"),
                PureWaterOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null || !minecraft.player.isAlive()
                || minecraft.player.isSpectator() || !minecraft.player.isHolding(Kots3Items.WATER_KATANA.get())
                || !minecraft.player.getPersistentData().contains(SyncPureWaterPayload.CLIENT_TAG)) return;
        int points = minecraft.player.getPersistentData().getInt(SyncPureWaterPayload.CLIENT_TAG);
        int count = WaterStoneState.MAX_PURE_WATER_POINTS;
        int width = count * ICON_SIZE + (count - 1) * ICON_GAP;
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() - 78;
        for (int point = 0; point < count; point++) {
            graphics.blit(point < points ? FULL_DROP : EMPTY_DROP, x + point * (ICON_SIZE + ICON_GAP), y,
                    0.0F, 0.0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
        }
    }
}
