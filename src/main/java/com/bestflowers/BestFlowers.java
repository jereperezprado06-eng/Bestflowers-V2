package com.bestflowers;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(BestFlowers.ID)
public class BestFlowers {
    public static final String ID = "bestflowers";

    static final DeferredRegister<EntityType<?>> ENTIDADES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    static final DeferredRegister<SoundEvent> SONIDOS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    public static final RegistryObject<EntityType<Monstruo>> MONSTRUO = ENTIDADES.register("monstruo",
            () -> EntityType.Builder.<Monstruo>of(Monstruo::new, MobCategory.MISC)
                    .sized(0.9F, 2.8F).clientTrackingRange(10).build("monstruo"));
    public static final RegistryObject<SoundEvent> HOLA = sonido("hola");
    public static final RegistryObject<SoundEvent> TERROR = sonido("terror");

    public static final SimpleChannel RED = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ID, "red"), () -> "1", "1"::equals, "1"::equals);

    public record Musica(boolean activa) {}

    private static RegistryObject<SoundEvent> sonido(String nombre) {
        return SONIDOS.register(nombre,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, nombre)));
    }

    public BestFlowers() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTIDADES.register(bus);
        SONIDOS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) ->
                e.put(MONSTRUO.get(), PathfinderMob.createMobAttributes().build()));
        RED.registerMessage(0, Musica.class,
                (Musica m, FriendlyByteBuf b) -> b.writeBoolean(m.activa()),
                b -> new Musica(b.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> Cliente.musica(m.activa())));
                    ctx.get().setPacketHandled(true);
                });
        MinecraftForge.EVENT_BUS.register(new Director());
    }
}
