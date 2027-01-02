package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.team.Instinct;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.TeamManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public abstract class Play {
    public final PlayType type;
    public final Team team;
    protected final ServerLevel level;
    protected final List<Member> cast = new ArrayList<>();
    protected int age;
    protected int maxAge = 400;
    private boolean over;
    private boolean seen;
    private boolean beaten;

    protected Play(PlayType type, Team team) {
        this.type = type;
        this.team = team;
        this.level = team.level;
    }

    public final boolean run() {
        if (this.over) {
            return false;
        }
        if (++this.age > this.maxAge || this.team.player == null) {
            this.end();
            return false;
        }
        for (Member m : new ArrayList<>(this.cast)) {
            if (!m.mob.isAlive() || m.mob.isRemoved() || m.play != this) {
                this.gone(m, null);
                if (this.over) {
                    return false;
                }
            }
        }
        for (Member m : this.cast) {
            if (!m.ownWill) {
                Instinct.pause(m.mob, 3);
            }
        }
        this.tick();
        return !this.over;
    }

    public final void died(Member m, DamageSource source) {
        if (!this.over) {
            this.gone(m, playerBehind(source));
        }
    }

    private void gone(Member m, ServerPlayer killer) {
        this.cast.remove(m);
        if (m.play == this) {
            m.play = null;
        }
        this.lost(m, killer);
    }

    public final void end() {
        if (this.over) {
            return;
        }
        this.over = true;
        this.cleanUp();
        for (Member m : new ArrayList<>(this.cast)) {
            this.release(m);
        }
        this.team.playEnded(this);
    }

    public final boolean isOver() {
        return this.over;
    }

    public final boolean wasBeaten() {
        return this.beaten;
    }

    public final boolean wasSeen() {
        return this.seen;
    }

    public final int cast() {
        return this.cast.size();
    }

    protected abstract void tick();

    protected void lost(Member m, ServerPlayer killer) {}

    public void hurt(Member m, DamageSource source, float amount) {}

    public void blocked(DamageSource source) {}

    public void playerHurt(DamageSource source, float amount) {}

    protected void cleanUp() {}

    protected void enlist(Member m) {
        m.play = this;
        m.ownWill = false;
        m.clearOrder();
        this.cast.add(m);
    }

    protected void letGo(Member m) {
        m.ownWill = true;
        Instinct.resume(m.mob);
        if (m.mob.getTarget() == null && this.player() != null) {
            m.mob.setTarget(this.player());
        }
    }

    protected void release(Member m) {
        this.cast.remove(m);
        if (m.play == this) {
            m.play = null;
        }
        if (!m.ownWill) {
            m.mob.stopUsingItem();
            m.stopWalking();
            Instinct.resume(m.mob);
        }
        m.ownWill = false;
    }

    protected ServerPlayer player() {
        return this.team.player;
    }

    protected RandomSource random() {
        return this.level.getRandom();
    }

    protected void nowVisible() {
        if (!this.seen) {
            this.seen = true;
            this.team.playSeen(this);
        }
    }

    protected void beatenBy(ServerPlayer player) {
        if (!this.beaten) {
            this.beaten = true;
            this.nowVisible();
            if (player != null) {
                Playbook.beaten(player, this.type);
            }
        }
    }

    protected static ServerPlayer playerBehind(DamageSource source) {
        Entity e = source.getEntity();
        return e instanceof ServerPlayer p ? p : null;
    }

    protected void mount(Mob rider, Entity vehicle) {
        rider.stopRiding();
        if (Compat.ride(rider, vehicle)) {
            rider.addTag(TeamManager.RIDING);
            vehicle.positionRider(rider);
        }
    }

    protected static void dismount(Mob rider) {
        rider.removeTag(TeamManager.RIDING);
        if (rider.isPassenger()) {
            rider.stopRiding();
        }
    }

    public static void push(Entity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        Compat.sendMotion(e);
        e.setOnGround(false);
    }

    public static Vec3 toss(Vec3 from, Vec3 to, int ticks) {
        double side = 0.09 / (1 - Math.pow(0.91, ticks));
        double up = (to.y - from.y + 3.92 * ticks) * 0.02 / (1 - Math.pow(0.98, ticks)) - 3.92;
        return new Vec3((to.x - from.x) * side, up, (to.z - from.z) * side);
    }

    protected Vec3 ahead(double ticks) {
        ServerPlayer p = this.player();
        Vec3 v = Compat.movement(p);
        return p.position().add(v.x * ticks, 0, v.z * ticks);
    }

    protected void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        if (Config.sounds) {
            this.level.playSound(null, at, sound, SoundSource.HOSTILE, volume, pitch);
        }
    }

    protected static boolean touches(Entity a, Entity b) {
        return a.getBoundingBox().inflate(0.35, 0.2, 0.35).intersects(b.getBoundingBox());
    }

    protected static double flat(Entity a, Entity b) {
        return Math.sqrt(flatSqr(a.position(), b.position()));
    }

    protected static double flatSqr(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    protected static boolean watches(ServerPlayer player, Vec3 at, double least) {
        Vec3 look = player.getViewVector(1).multiply(1, 0, 1);
        return look.lengthSqr() < 1e-4 || look.normalize().dot(flatDirection(player.position(), at)) > least;
    }

    protected static boolean swung(ServerPlayer player) {
        //#if MC >= 260300
        return player.isSwinging();
        //#else
        //$$ return player.swinging;
        //#endif
    }

    protected static Vec3 flatDirection(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
    }
}
