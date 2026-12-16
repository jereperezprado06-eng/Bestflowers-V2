package com.bestflowers;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;

public class Director {
    /** Duración de tu audio en ticks. */
    private static final int TICKS_AUDIO = 103;
    private static final int TICKS_CONTADOR = 200; // 10 segundos
    private static final double VELOCIDAD = 0.2;   // bloques por tick

    private enum Fase { NADA, VENTANA, PUERTA, OBSERVA }

    private record Casa(BlockPos cama, BlockPos ventana, BlockPos puerta, Vec3 enVentana, Vec3 enPuerta) {}

    static class Datos extends SavedData {
        int nivel = 0;
        long ultimaNoche = -1;
        final List<UUID> victimas = new ArrayList<>(); // no vacía = está cazando

        static Datos leer(CompoundTag t) {
            Datos d = new Datos();
            d.nivel = t.getInt("nivel");
            d.ultimaNoche = t.getLong("noche");
            for (Tag u : t.getList("victimas", Tag.TAG_INT_ARRAY)) d.victimas.add(NbtUtils.loadUUID(u));
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t) {
            t.putInt("nivel", nivel);
            t.putLong("noche", ultimaNoche);
            ListTag l = new ListTag();
            victimas.forEach(u -> l.add(NbtUtils.createUUID(u)));
            t.put("victimas", l);
            return t;
        }
    }

    private final Random azar = new Random();
    private Fase fase = Fase.NADA;
    private Casa casa;
    private Monstruo monstruo;
    private int reloj, pagado;
    private int proximaFrase = 1200;
    private UUID vigilado;
    private int mirando;

    private static Datos datos(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(Datos::leer, Datos::new, "bestflowers");
    }

    // ---------- precios ----------
    private static Item pedido(int n) {
        return switch (n) {
            case 0, 1, 3 -> Items.DIAMOND;
            case 2 -> Items.IRON_BLOCK;
            case 4, 5 -> Items.DIAMOND_BLOCK;
            default -> Items.NETHERITE_INGOT;
        };
    }

    private static int cantidad(int n) {
        return switch (n) {
            case 0, 2, 4 -> 1;
            case 1, 5 -> 3;
            case 3 -> 10;
            default -> n - 5;
        };
    }

    // ---------- ciclo principal ----------
    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer s = e.getServer();
        ServerLevel mundo = s.overworld();
        Datos d = datos(s);

        if (--proximaFrase <= 0) {
            decir(s, Textos.FRASES[azar.nextInt(Textos.FRASES.length)]);
            proximaFrase = 3600 + azar.nextInt(4800); // cada 3 a 7 minutos
        }
        if (!d.victimas.isEmpty()) {
            cazar(s, d);
            return;
        }
        switch (fase) {
            case NADA -> {
                long hora = mundo.getDayTime() % 24000;
                long noche = mundo.getDayTime() / 24000;
                if (mundo.getGameTime() % 40 == 0) {
                    if (hora >= 12500 && hora < 23000 && noche != d.ultimaNoche) nocheNueva(s, d, noche);
                    else if (hora >= 1000 && hora < 11000 && azar.nextInt(150) == 0) observar(s); // ~cada 5 min de día
                }
            }
            case OBSERVA -> {
                ServerPlayer p = vigilado == null ? null : s.getPlayerList().getPlayer(vigilado);
                if (monstruo == null || monstruo.isRemoved() || p == null || !p.isAlive()
                        || p.level() != monstruo.level() || mundo.getDayTime() % 24000 >= 12000) {
                    terminar();
                    return;
                }
                reloj++;
                mirar(p.position());
                Vec3 haciaEl = monstruo.getEyePosition().subtract(p.getEyePosition()).normalize();
                mirando = p.getViewVector(1F).dot(haciaEl) > 0.97 ? mirando + 1 : Math.max(0, mirando - 1);
                // desaparece si te acercas, si lo miras 3 segundos o pasado un minuto
                if (monstruo.distanceTo(p) < 14 || mirando > 60 || reloj > 1200) terminar();
            }
            case VENTANA -> {
                if (monstruo.isRemoved()) { terminar(); return; }
                mirar(casa.ventana);
                if (--reloj <= 0) {
                    fase = Fase.PUERTA;
                    reloj = TICKS_CONTADOR;
                    pagado = 0;
                    monstruo.teleportTo(casa.enPuerta.x, casa.enPuerta.y, casa.enPuerta.z);
                    decir(s, Component.literal(Textos.t("dame ", "give me ") + cantidad(d.nivel) + " x ")
                            .append(new ItemStack(pedido(d.nivel)).getHoverName()));
                }
            }
            case PUERTA -> {
                if (monstruo.isRemoved()) { terminar(); return; }
                mirar(casa.puerta);
                for (ItemEntity it : mundo.getEntitiesOfClass(ItemEntity.class, monstruo.getBoundingBox().inflate(2))) {
                    if (cobrar(s, it.getItem())) {
                        if (it.getItem().isEmpty()) it.discard();
                        if (fase == Fase.NADA) return;
                    }
                }
                Component texto = Component.literal("§c" + ((reloj + 19) / 20) + " s §f- " + Textos.t("entrega ", "give ")
                        + (cantidad(d.nivel) - pagado) + " x ").append(new ItemStack(pedido(d.nivel)).getHoverName());
                for (ServerPlayer p : mundo.players()) {
                    if (p.blockPosition().closerThan(casa.cama, 24)) p.displayClientMessage(texto, true);
                }
                if (--reloj <= 0) empezarCaza(s, d);
            }
        }
    }

    private boolean visitar(MinecraftServer s, Datos d) {
        List<ServerPlayer> lista = new ArrayList<>(s.overworld().players());
        Collections.shuffle(lista, azar);
        for (ServerPlayer p : lista) {
            if (!p.isSpectator() && visitar(s, d, p)) return true;
        }
        return false;
    }

    private boolean visitar(MinecraftServer s, Datos d, ServerPlayer p) {
        ServerLevel mundo = s.overworld();
        Casa c = buscarCasa(mundo, p.blockPosition());
        if (c == null) return false;
        casa = c;
        aparecer(mundo, c.enVentana);
        mirar(c.ventana);
        mundo.playSound(null, monstruo.blockPosition(), BestFlowers.HOLA.get(), SoundSource.MASTER, 3F, 1F);
        fase = Fase.VENTANA;
        reloj = TICKS_AUDIO;
        d.ultimaNoche = mundo.getDayTime() / 24000;
        d.setDirty();
        return true;
    }

    /** Una vez por noche: elige un jugador. Con casa lo visita; sin casa (o lejos de ella) 30% de que lo cace. */
    private void nocheNueva(MinecraftServer s, Datos d, long noche) {
        List<ServerPlayer> lista = new ArrayList<>(s.overworld().players());
        lista.removeIf(Player::isSpectator);
        if (lista.isEmpty()) return;
        d.ultimaNoche = noche;
        d.setDirty();
        ServerPlayer p = lista.get(azar.nextInt(lista.size()));
        if (!visitar(s, d, p) && !p.isCreative() && azar.nextInt(100) < 30) cazaLejana(s, d, p);
    }

    /** Aparece a 30 bloques y lo persigue como si no le hubieran pagado. */
    private void cazaLejana(MinecraftServer s, Datos d, ServerPlayer p) {
        ServerLevel m = p.serverLevel();
        double ang = azar.nextDouble() * Math.PI * 2;
        int x = (int) Math.floor(p.getX() + Math.cos(ang) * 30);
        int z = (int) Math.floor(p.getZ() + Math.sin(ang) * 30);
        int y = m.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        aparecer(m, new Vec3(x + 0.5, y, z + 0.5));
        d.victimas.clear();
        d.victimas.add(p.getUUID());
        d.setDirty();
        fase = Fase.NADA;
        decir(s, Textos.t("no tienes casa... te encontré", "you have no home... i found you"));
    }

    /** De día: te mira desde lejos, quieto, y se esfuma. */
    private boolean observar(MinecraftServer s) {
        ServerLevel m = s.overworld();
        List<ServerPlayer> lista = new ArrayList<>(m.players());
        lista.removeIf(Player::isSpectator);
        if (lista.isEmpty()) return false;
        ServerPlayer p = lista.get(azar.nextInt(lista.size()));
        if (!m.canSeeSky(p.blockPosition())) return false; // solo si estás afuera
        for (int i = 0; i < 8; i++) {
            double ang = azar.nextDouble() * Math.PI * 2, dist = 28 + azar.nextInt(14);
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * dist);
            int z = (int) Math.floor(p.getZ() + Math.sin(ang) * dist);
            int y = m.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - p.getY()) > 12 || !m.getBlockState(new BlockPos(x, y - 1, z)).getFluidState().isEmpty()) continue;
            aparecer(m, new Vec3(x + 0.5, y, z + 0.5));
            fase = Fase.OBSERVA;
            vigilado = p.getUUID();
            reloj = 0;
            mirando = 0;
            return true;
        }
        return false;
    }

    /** Casa = puerta + cama + vidrio cerca del jugador, con lugar afuera. */
    private Casa buscarCasa(ServerLevel m, BlockPos centro) {
        BlockPos cama = null;
        List<BlockPos> puertas = new ArrayList<>(), vidrios = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(centro.offset(-9, -3, -9), centro.offset(9, 5, 9))) {
            BlockState b = m.getBlockState(pos);
            if (b.getBlock() instanceof BedBlock) cama = pos.immutable();
            else if (b.getBlock() instanceof DoorBlock && b.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                puertas.add(pos.immutable());
            else if (b.is(Tags.Blocks.GLASS) || b.is(Tags.Blocks.GLASS_PANES)) vidrios.add(pos.immutable());
        }
        if (cama == null) return null;
        for (BlockPos v : vidrios) {
            Vec3 enVentana = afuera(m, v, cama);
            if (enVentana == null) continue;
            for (BlockPos pu : puertas) {
                Vec3 enPuerta = afuera(m, pu, cama);
                if (enPuerta != null) return new Casa(cama, v, pu, enVentana, enPuerta);
            }
        }
        return null;
    }

    private Vec3 afuera(ServerLevel m, BlockPos p, BlockPos cama) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            // el lado de afuera se aleja de la cama
            if ((p.getX() - cama.getX()) * dir.getStepX() + (p.getZ() - cama.getZ()) * dir.getStepZ() <= 0) continue;
            BlockPos q = p.relative(dir);
            // sin techo encima
            if (m.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()) > p.getY() + 2) continue;
            for (int i = 0; i < 5 && m.getBlockState(q.below()).getCollisionShape(m, q.below()).isEmpty(); i++) q = q.below();
            if (m.getBlockState(q).getCollisionShape(m, q).isEmpty()
                    && m.getBlockState(q.above()).getCollisionShape(m, q.above()).isEmpty()) {
                return Vec3.atBottomCenterOf(q);
            }
        }
        return null;
    }

    private void aparecer(ServerLevel m, Vec3 pos) {
        if (monstruo != null) monstruo.discard();
        monstruo = BestFlowers.MONSTRUO.get().create(m);
        monstruo.setPos(pos.x, pos.y, pos.z);
        monstruo.setNoAi(true);
        m.addFreshEntity(monstruo);
    }

    private void mirar(BlockPos p) {
        mirar(Vec3.atCenterOf(p));
    }

    private void mirar(Vec3 v) {
        float giro = (float) (Math.atan2(v.z - monstruo.getZ(), v.x - monstruo.getX()) * 180 / Math.PI) - 90F;
        monstruo.setYRot(giro);
        monstruo.setYBodyRot(giro);
        monstruo.setYHeadRot(giro);
    }

    // ---------- pago ----------
    private boolean cobrar(MinecraftServer s, ItemStack pila) {
        Datos d = datos(s);
        if (fase != Fase.PUERTA || !pila.is(pedido(d.nivel))) return false;
        int toma = Math.min(pila.getCount(), cantidad(d.nivel) - pagado);
        pila.shrink(toma);
        pagado += toma;
        if (pagado >= cantidad(d.nivel)) {
            decir(s, Textos.t("gracias... nos vemos mañana", "thank you... see you tomorrow"));
            d.nivel++;
            d.setDirty();
            terminar();
        }
        return true;
    }

    @SubscribeEvent
    public void clicMonstruo(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof Monstruo && e.getHand() == InteractionHand.MAIN_HAND
                && e.getEntity() instanceof ServerPlayer p && cobrar(p.server, p.getMainHandItem())) {
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void clicPuerta(PlayerInteractEvent.RightClickBlock e) {
        if (fase == Fase.PUERTA && e.getHand() == InteractionHand.MAIN_HAND
                && e.getEntity() instanceof ServerPlayer p
                && e.getLevel().getBlockState(e.getPos()).getBlock() instanceof DoorBlock
                && (e.getPos().equals(casa.puerta) || e.getPos().equals(casa.puerta.above()))
                && cobrar(p.server, p.getMainHandItem())) {
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void dormir(PlayerSleepInBedEvent e) {
        if (e.getEntity() instanceof ServerPlayer p
                && (fase == Fase.VENTANA || fase == Fase.PUERTA || !datos(p.server).victimas.isEmpty())) {
            e.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
            p.displayClientMessage(Component.literal(Textos.t("No puedes dormir. Te está mirando.", "You cannot sleep. It is watching you.")), true);
        }
    }

    // ---------- cacería ----------
    private void empezarCaza(MinecraftServer s, Datos d) {
        for (ServerPlayer p : s.overworld().players()) {
            if (!p.isCreative() && !p.isSpectator() && p.blockPosition().closerThan(casa.cama, 24)) {
                d.victimas.add(p.getUUID());
            }
        }
        Collections.shuffle(d.victimas, azar);
        d.setDirty();
        fase = Fase.NADA;
        if (d.victimas.isEmpty()) terminar();
        else decir(s, Textos.t("no me quisiste dar nada", "you gave me nothing"));
    }

    private void cazar(MinecraftServer s, Datos d) {
        ServerPlayer p = s.getPlayerList().getPlayer(d.victimas.get(0));
        if (p == null) { // desconectado: espera a que vuelva y sigue con otro
            Collections.rotate(d.victimas, -1);
            if (d.victimas.stream().allMatch(u -> s.getPlayerList().getPlayer(u) == null) && monstruo != null) {
                monstruo.discard();
            }
            return;
        }
        if (!p.isAlive() || p.isCreative() || p.isSpectator()) {
            quitarVictima(s, d, p);
            return;
        }
        if (s.getTickCount() % 20 == 0) {
            for (UUID u : d.victimas) {
                ServerPlayer v = s.getPlayerList().getPlayer(u);
                if (v != null) musica(v, true);
            }
        }
        ServerLevel m = p.serverLevel();
        if (monstruo == null || monstruo.isRemoved() || monstruo.level() != m
                || monstruo.distanceToSqr(p) > 48 * 48) {
            Vec3 atras = p.position().subtract(Vec3.directionFromRotation(0, p.getYRot()).scale(20));
            aparecer(m, atras);
        }
        Vec3 paso = p.position().subtract(monstruo.position());
        if (paso.length() > VELOCIDAD) paso = paso.normalize().scale(VELOCIDAD);
        Vec3 nuevo = monstruo.position().add(paso);
        romper(m, nuevo, p.getY() < monstruo.getY() - 1);
        monstruo.teleportTo(nuevo.x, nuevo.y, nuevo.z);
        mirar(p.position());

        if (monstruo.distanceToSqr(p) < 2.5) {
            p.kill();
            quitarVictima(s, d, p);
            if (!d.victimas.isEmpty()) decir(s, Textos.t("falta otro...", "one more..."));
        }
    }

    private void quitarVictima(MinecraftServer s, Datos d, ServerPlayer p) {
        d.victimas.remove(p.getUUID());
        d.setDirty();
        musica(p, false);
        if (d.victimas.isEmpty()) {
            d.nivel = 0; // todo vuelve a empezar
            terminar();
        }
    }

    private void romper(ServerLevel m, Vec3 v, boolean bajando) {
        int base = (int) Math.floor(v.y + (bajando ? -0.5 : 0.5));
        for (BlockPos pos : BlockPos.betweenClosed(
                BlockPos.containing(v.x - 0.6, base, v.z - 0.6),
                BlockPos.containing(v.x + 0.6, v.y + 2.7, v.z + 0.6))) {
            BlockState b = m.getBlockState(pos);
            // la bedrock y similares no se rompen
            if (!b.isAir() && b.getFluidState().isEmpty() && b.getDestroySpeed(m, pos) >= 0) {
                m.destroyBlock(pos, true);
            }
        }
    }

    // ---------- utilidades ----------
    private void terminar() {
        fase = Fase.NADA;
        if (monstruo != null) monstruo.discard();
        monstruo = null;
    }

    private static void musica(ServerPlayer p, boolean activa) {
        BestFlowers.RED.send(PacketDistributor.PLAYER.with(() -> p), new BestFlowers.Musica(activa));
    }

    private static void decir(MinecraftServer s, String texto) {
        decir(s, Component.literal(texto));
    }

    private static void decir(MinecraftServer s, Component texto) {
        s.getPlayerList().broadcastSystemMessage(Component.literal("<§8???§r> ").append(texto), false);
    }

    @SubscribeEvent
    public void parar(ServerStoppedEvent e) {
        fase = Fase.NADA;
        monstruo = null;
        casa = null;
    }

    // ---------- comandos para probar (con trucos activados) ----------
    @SubscribeEvent
    public void comandos(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("bestflowers").requires(c -> c.hasPermission(2))
                .then(Commands.literal("visita").executes(c -> {
                    MinecraftServer s = c.getSource().getServer();
                    boolean ok = fase == Fase.NADA && datos(s).victimas.isEmpty() && visitar(s, datos(s));
                    if (!ok) c.getSource().sendFailure(Component.literal(
                            Textos.t("No encontré casa (cama, puerta y vidrio) o ya está activo.", "No house found (bed, door and glass) or it is already active.")));
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("vigilar").executes(c -> {
                    MinecraftServer s = c.getSource().getServer();
                    boolean ok = fase == Fase.NADA && datos(s).victimas.isEmpty() && observar(s);
                    if (!ok) c.getSource().sendFailure(Component.literal(
                            Textos.t("No se pudo (debes estar afuera, de día).", "Could not (be outside, in daytime).")));
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("cazar").executes(c -> {
                    MinecraftServer s = c.getSource().getServer();
                    if (fase != Fase.NADA || !datos(s).victimas.isEmpty()) return 0;
                    cazaLejana(s, datos(s), c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("reiniciar").executes(c -> {
                    MinecraftServer s = c.getSource().getServer();
                    Datos d = datos(s);
                    s.getPlayerList().getPlayers().forEach(p -> musica(p, false));
                    d.victimas.clear();
                    d.nivel = 0;
                    d.ultimaNoche = -1;
                    d.setDirty();
                    terminar();
                    return 1;
                })));
    }
}
