package com.bestflowers;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** El cuerpo del monstruo. Lo controla Director. */
public class Monstruo extends PathfinderMob {
    public Monstruo(EntityType<? extends PathfinderMob> tipo, Level level) {
        super(tipo, level);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource fuente) {
        return !fuente.is(DamageTypes.GENERIC_KILL);
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
}
