package com.bestflowers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/** En momentos al azar muestra la foto un instante en pantalla. */
@Mod.EventBusSubscriber(modid = BestFlowers.ID, value = Dist.CLIENT)
public class FotoAzar {
    private static final ResourceLocation FOTO = new ResourceLocation(BestFlowers.ID, "textures/gui/jere.png");
    private static final int DURACION = 30;          // 1,5 segundos
    private static final int ESPERA_MINIMA = 20 * 60; // al menos 1 minuto entre apariciones
    private static final Random AZAR = new Random();
    private static int restante = 0, enfriamiento = ESPERA_MINIMA;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { restante = 0; return; }
        if (restante > 0) { restante--; return; }
        if (enfriamiento > 0) { enfriamiento--; return; }
        // en promedio una vez cada ~4 minutos tras el mínimo
        if (mc.screen == null && AZAR.nextInt(20 * 60 * 3) == 0) {
            restante = DURACION;
            enfriamiento = ESPERA_MINIMA;
        }
    }

    @SubscribeEvent
    public static void dibujar(RenderGuiEvent.Post e) {
        if (restante <= 0) return;
        GuiGraphics g = e.getGuiGraphics();
        int ancho = g.guiWidth(), alto = g.guiHeight();
        g.fill(0, 0, ancho, alto, 0xFFFFFFFF);
        int w = alto * 3 / 4; // la foto es 3:4
        g.blit(FOTO, (ancho - w) / 2, 0, w, alto, 0F, 0F, 900, 1200, 900, 1200);
    }
}
