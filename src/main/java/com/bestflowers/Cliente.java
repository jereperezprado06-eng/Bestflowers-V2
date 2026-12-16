package com.bestflowers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BestFlowers.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Cliente {
    static final ModelLayerLocation CAPA = new ModelLayerLocation(new ResourceLocation(BestFlowers.ID, "monstruo"), "main");
    static final ResourceLocation PIEL = new ResourceLocation(BestFlowers.ID, "textures/entity/monstruo.png");
    static final ResourceLocation OJO = new ResourceLocation(BestFlowers.ID, "textures/entity/ojo.png");
    private static SoundInstance sonando;

    static void musica(boolean activa) {
        Minecraft mc = Minecraft.getInstance();
        if (!activa) {
            if (sonando != null) mc.getSoundManager().stop(sonando);
            sonando = null;
        } else if (sonando == null || !mc.getSoundManager().isActive(sonando)) {
            mc.getMusicManager().stopPlaying();
            // canal MASTER, volumen máximo, sin atenuación, en bucle
            sonando = new SimpleSoundInstance(BestFlowers.TERROR.get().getLocation(), SoundSource.MASTER,
                    1F, 1F, SoundInstance.createUnseededRandom(), true, 0,
                    SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            mc.getSoundManager().play(sonando);
        }
    }

    @SubscribeEvent
    public static void capas(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(CAPA, Modelo::crear);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(BestFlowers.MONSTRUO.get(), Dibujo::new);
    }

    static class Modelo extends EntityModel<Monstruo> {
        private final ModelPart raiz;

        Modelo(ModelPart raiz) { this.raiz = raiz; }

        private static void caja(CubeListBuilder c, float ancho, float y, float alto, float fondo) {
            c.texOffs(0, 16).addBox(-ancho / 2, y, -fondo / 2, ancho, alto, fondo);
        }

        static LayerDefinition crear() {
            MeshDefinition malla = new MeshDefinition();
            CubeListBuilder c = CubeListBuilder.create();
            caja(c, 20, 8, 16, 10); // túnica
            caja(c, 18, 5, 3, 9);   // hombros
            caja(c, 14, 3, 2, 8);
            caja(c, 9, 1, 2, 6);
            caja(c, 6, -5, 6, 5);   // cuello
            int[] rombo = {2, 5, 8, 11, 14, 11, 9, 7}; // cabeza en punta
            for (int i = 0; i < rombo.length; i++) caja(c, rombo[i], -21 + i * 2, 2, 5);
            // ojo (plano por delante de la cara)
            c.texOffs(0, 0).addBox(-5F, -14.5F, -2.6F, 10, 5, 0);
            malla.getRoot().addOrReplaceChild("cuerpo", c, PartPose.ZERO);
            return LayerDefinition.create(malla, 128, 128);
        }

        @Override
        public void setupAnim(Monstruo m, float a, float b, float edad, float yaw, float pitch) {
            raiz.y = (float) Math.sin(edad * 0.05F) * 0.6F - 0.6F; // respira
        }

        @Override
        public void renderToBuffer(PoseStack p, VertexConsumer v, int luz, int overlay,
                                   float r, float g, float b, float a) {
            raiz.render(p, v, luz, overlay, r, g, b, a);
        }
    }

    static class Dibujo extends MobRenderer<Monstruo, Modelo> {
        Dibujo(EntityRendererProvider.Context ctx) {
            super(ctx, new Modelo(ctx.bakeLayer(CAPA)), 0.6F);
            addLayer(new EyesLayer<Monstruo, Modelo>(this) {
                @Override
                public RenderType renderType() { return RenderType.eyes(OJO); }
            });
        }

        @Override
        public ResourceLocation getTextureLocation(Monstruo m) { return PIEL; }
    }
}
