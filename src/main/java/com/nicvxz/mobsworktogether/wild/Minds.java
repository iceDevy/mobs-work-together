package com.nicvxz.mobsworktogether.wild;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Minds {
    private static final String FRIEND = "mwt.friend.";

    private final Wild wild;
    private final ServerLevel level;
    private final Map<Key, Long> rests = new HashMap<>();
    private final Map<Key, Long> met = new HashMap<>();
    private final Map<UUID, Presence> presences = new HashMap<>();
    private final Map<UUID, Loss> losses = new HashMap<>();
    private final List<Grave> graves = new ArrayList<>();

    private record Key(UUID of, Object why) {}

    private record Loss(Vec3 at, long since) {}

    private record Grave(Vec3 at, Class<?> kind, long from, long until) {}

    private static final class Presence {
        Vec3 at = Vec3.ZERO;
        long stillSince;
        double pace;
    }

    Minds(Wild wild, ServerLevel level) {
        this.wild = wild;
        this.level = level;
    }

    void clear() {
        this.rests.clear();
        this.met.clear();
        this.presences.clear();
        this.losses.clear();
        this.graves.clear();
    }

    private long now() {
        return this.level.getGameTime();
    }

    boolean rested(Entity of, Object why) {
        return this.rests.getOrDefault(new Key(of.getUUID(), why), 0L) <= this.now();
    }

    private void rest(Entity of, Object why, int ticks) {
        this.rests.put(new Key(of.getUUID(), why), this.now() + ticks);
    }

    private boolean rested(List<Animal> herd, Object why) {
        for (Animal a : herd) {
            if (!this.rested(a, why)) {
                return false;
            }
        }
        return true;
    }

    private void rest(List<Animal> herd, Object why, int ticks) {
        for (Animal a : herd) {
            this.rest(a, why, ticks);
        }
    }

    void tick(ServerPlayer player, long t) {
        if (t % 2 == 0) {
            this.feel(player);
        }
        if (t % 20 == 9) {
            this.think(player);
        }
        if (t % 20 == 19 && Config.on(PlayType.GOOD_NOSE) && !this.losses.isEmpty()) {
            this.sniff(player);
        }
    }

    void forget() {
        long now = this.now();
        this.rests.values().removeIf(until -> until < now);
        this.met.values().removeIf(at -> at + 12000 < now);
        this.losses.values().removeIf(l -> l.since + 6000 < now);
        this.graves.removeIf(g -> g.until < now);
        this.presences.keySet().removeIf(id -> this.level.getPlayerByUUID(id) == null);
    }

    private void feel(ServerPlayer player) {
        Presence p = this.presences.computeIfAbsent(player.getUUID(), k -> new Presence());
        p.pace = p.at.distanceTo(player.position()) / 2;
        p.at = player.position();
        if (p.pace > 0.03) {
            p.stillSince = this.now();
        }
    }

    boolean isCalm(Animal a) {
        return a.isAlive() && !a.isRemoved() && !a.isNoAi() && a.onGround() && a.hurtTime == 0 && !a.isPassenger() && !a.isVehicle() && !a.isLeashed() && !a.isInLove()
                && !(a instanceof NeutralMob) && !(a instanceof Enemy) && !(a instanceof TamableAnimal) && !Wild.isPet(a)
                && a.getNavigation() instanceof GroundPathNavigation && this.isIdle(a) && !this.isTempted(a);
    }

    private boolean isIdle(Animal a) {
        Errand e = this.wild.errands.get(a);
        return e == null || e.idle;
    }

    boolean isTempted(Animal a) {
        for (ServerPlayer p : this.level.players()) {
            if (p.distanceToSqr(a) < 9 * 9 && (a.isFood(p.getMainHandItem()) || a.isFood(p.getOffhandItem()))) {
                return true;
            }
        }
        return false;
    }

    private void think(ServerPlayer player) {
        List<Animal> all = this.level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(26, 8, 26), this::isCalm);
        if (all.isEmpty() || all.size() > 80) {
            return;
        }
        if (Config.on(PlayType.TRUST)) {
            this.greet(player, all);
        }
        if (Config.on(PlayType.CURIOUS)) {
            this.comeLook(player, all);
        }
        if (Config.on(PlayType.GOODBYE) && !this.graves.isEmpty()) {
            this.sayGoodbye(player, all);
        }
        List<Animal> left = new ArrayList<>(all);
        int herds = 0;
        while (!left.isEmpty() && herds++ < 6) {
            Animal first = left.get(0);
            List<Animal> herd = new ArrayList<>();
            int packed = 0;
            for (Animal a : left) {
                if (a.getClass() == first.getClass() && a.distanceToSqr(first) < 13 * 13) {
                    herd.add(a);
                    if (a.distanceToSqr(first) < 3 * 3) {
                        packed++;
                    }
                }
            }
            left.removeAll(herd);
            if (packed <= 9) {
                this.live(player, herd);
            }
        }
    }

    private void live(ServerPlayer player, List<Animal> herd) {
        RandomSource random = this.level.getRandom();
        boolean day = this.level.isBrightOutside();
        boolean wet = this.level.isRaining();
        if (Config.on(PlayType.LOOKOUT) && herd.size() >= 3) {
            this.keepWatch(player, herd);
        }
        if (Config.on(PlayType.LOST_CHILD)) {
            this.findChild(player, herd);
        }
        if (Config.on(PlayType.SHELTER) && wet) {
            this.goUnder(player, herd);
        }
        if (Config.on(PlayType.PLAYTIME) && day && !wet && random.nextInt(8) == 0) {
            this.playTag(player, herd);
        }
        if (Config.on(PlayType.WATERHOLE) && day && !wet && random.nextInt(40) == 0) {
            this.goDrink(player, herd);
        }
    }

    private boolean isFree(Animal a) {
        return this.isCalm(a);
    }

    private Errand errand(Mob m, int ticks) {
        Errand e = this.wild.errand(m, ticks, 1, 1.5);
        if (m instanceof Animal a && !Wild.isPet(a)) {
            e.peace = () -> a.hurtTime == 0 && (a.tickCount % 10 != 0 || !a.isInLove() && !this.isTempted(a));
        }
        return e;
    }

    private void look(Animal a, Vec3 at, int ticks) {
        if (!this.isFree(a)) {
            return;
        }
        Errand e = this.errand(a, ticks);
        e.idle = true;
        e.act = now -> {
            a.getLookControl().setLookAt(at.x, at.y, at.z, 30, 40);
            return true;
        };
        this.wild.send(e);
    }

    private void seen(ServerPlayer player, PlayType type, Entity near) {
        if (player.distanceToSqr(near) < 24 * 24) {
            Playbook.seen(player, type);
        }
    }

    void keepWatch(ServerPlayer player, List<Animal> herd) {
        List<Animal> old = new ArrayList<>(herd);
        old.removeIf(Animal::isBaby);
        if (old.isEmpty()) {
            return;
        }
        old.sort(Comparator.comparing(Animal::getUUID));
        Animal guard = old.get((int) (this.now() / 400 % old.size()));
        LivingEntity danger = this.rested(herd, PlayType.LOOKOUT) ? this.danger(guard, herd) : null;
        if (danger == null) {
            if (this.level.getRandom().nextInt(3) != 0) {
                double side = this.level.getRandom().nextDouble() * Math.PI * 2;
                this.look(guard, guard.position().add(Math.cos(side) * 12, guard.getBbHeight() + 1, Math.sin(side) * 12), 30);
            }
            return;
        }
        this.rest(herd, PlayType.LOOKOUT, 500);
        Voice.call(guard);
        for (Animal a : herd) {
            this.look(a, danger.getEyePosition(), a == guard ? 26 : 20);
        }
        this.seen(player, PlayType.LOOKOUT, guard);
        this.wild.manager.after(28, () -> {
            if (!danger.isAlive() || danger.isRemoved() || !guard.isAlive() || danger.distanceToSqr(guard) > 15 * 15) {
                return;
            }
            List<Animal> ready = new ArrayList<>(herd);
            ready.removeIf(a -> !this.isFree(a));
            if (!ready.isEmpty() && !this.wild.runTogether(ready.get(0), danger.position(), ready, player, danger)) {
                for (Animal a : ready) {
                    this.wild.flee(a, danger.position(), danger, 1, true);
                }
            }
        });
    }

    private LivingEntity danger(Animal guard, List<Animal> herd) {
        LivingEntity worst = null;
        for (Mob m : this.level.getEntitiesOfClass(Mob.class, guard.getBoundingBox().inflate(14, 5, 14),
                m -> m.isAlive() && (m instanceof Monster && !(m instanceof NeutralMob) || m.getTarget() != null && m.getTarget().getClass() == guard.getClass()))) {
            if ((worst == null || m.distanceToSqr(guard) < worst.distanceToSqr(guard)) && guard.getSensing().hasLineOfSight(m)) {
                worst = m;
            }
        }
        return worst;
    }

    public void fed(Animal a, Player player) {
        if (Config.on(PlayType.TRUST) && !Wild.isPet(a)) {
            a.addTag(FRIEND + player.getUUID());
            this.met.put(new Key(player.getUUID(), a.getUUID()), this.now());
        }
    }

    static boolean trusts(Animal a, Player player) {
        return a.entityTags().contains(FRIEND + player.getUUID());
    }

    void betrayed(Animal a, Player player) {
        a.removeTag(FRIEND + player.getUUID());
    }

    private void greet(ServerPlayer player, List<Animal> all) {
        long now = this.now();
        int n = 0;
        for (Animal a : all) {
            if (!trusts(a, player) || a.distanceToSqr(player) > 18 * 18) {
                continue;
            }
            Long last = this.met.put(new Key(player.getUUID(), a.getUUID()), now);
            if (last != null && now - last < 900 || n >= 3 || player.isSpectator()) {
                continue;
            }
            if (this.welcome(a, player)) {
                n++;
            }
        }
    }

    boolean welcome(Animal a, ServerPlayer player) {
        if (!this.isFree(a)) {
            return false;
        }
        Errand e = this.errand(a, 220);
        long[] there = {0};
        Voice.call(a);
        e.act = now -> {
            a.getLookControl().setLookAt(player, 30, 40);
            if (there[0] == 0) {
                if (player.distanceToSqr(a) > 26 * 26 || e.failed()) {
                    return false;
                }
                if (e.go(player.position(), this.wild.speed(a, 0.25), 1.6 + a.getBbWidth() / 2)) {
                    there[0] = now;
                    Voice.call(a);
                    this.level.sendParticles(ParticleTypes.HEART, a.getX(), a.getY(1) + 0.3, a.getZ(), 3, 0.3, 0.2, 0.3, 0);
                    Playbook.seen(player, PlayType.TRUST);
                }
                return true;
            }
            if (now - there[0] == 12) {
                a.getJumpControl().jump();
            }
            return now - there[0] < 50;
        };
        this.wild.send(e);
        return true;
    }

    boolean runToFriend(Animal a, LivingEntity attacker) {
        if (!Config.on(PlayType.TRUST) || !Config.on(PlayType.COME_TO_YOU)) {
            return false;
        }
        ServerPlayer friend = null;
        for (ServerPlayer p : this.level.players()) {
            if (p != attacker && p.isAlive() && !p.isSpectator() && trusts(a, p) && p.distanceToSqr(a) < 24 * 24 && (friend == null || p.distanceToSqr(a) < friend.distanceToSqr(a))) {
                friend = p;
            }
        }
        if (friend == null || a.isPassenger() || a.isLeashed() || a.isNoAi()) {
            return false;
        }
        ServerPlayer p = friend;
        Errand e = this.wild.errand(a, 120, 1, 1.5);
        e.flight = true;
        e.act = now -> {
            if (!attacker.isAlive() || e.failed()) {
                return false;
            }
            Vec3 behind = p.position().subtract(attacker.position()).multiply(1, 0, 1);
            behind = behind.lengthSqr() < 0.01 ? Vec3.ZERO : behind.normalize().scale(1.8);
            if (e.go(p.position().add(behind), this.wild.speed(a, 0.36), 1.4)) {
                a.getLookControl().setLookAt(attacker, 30, 40);
            }
            return true;
        };
        this.wild.send(e);
        Voice.call(a);
        this.seen(p, PlayType.COME_TO_YOU, a);
        return true;
    }

    private void comeLook(ServerPlayer player, List<Animal> all) {
        Presence p = this.presences.get(player.getUUID());
        if (p == null || this.now() - p.stillSince < 100 || !this.rested(player, PlayType.CURIOUS) || player.isSpectator()) {
            return;
        }
        Animal nosy = null;
        for (Animal a : all) {
            double d = a.distanceToSqr(player);
            if (d > 4 * 4 && d < 13 * 13 && !this.wild.fears.containsKey(a) && (nosy == null || d < nosy.distanceToSqr(player)) && a.getSensing().hasLineOfSight(player)) {
                nosy = a;
            }
        }
        if (nosy != null && this.wonder(nosy, player)) {
            this.rest(player, PlayType.CURIOUS, 900);
        }
    }

    boolean wonder(Animal a, ServerPlayer player) {
        if (!this.isFree(a)) {
            return false;
        }
        Errand e = this.errand(a, 360);
        long begun = this.now();
        long[] there = {0};
        e.act = now -> {
            Presence p = this.presences.get(player.getUUID());
            a.getLookControl().setLookAt(player, 30, 40);
            if (p == null || e.failed() || player.distanceToSqr(a) > 18 * 18) {
                return false;
            }
            if (now - begun > 20 && p.pace > 0.17 && player.distanceToSqr(a) < 6 * 6) {
                Voice.call(a);
                this.wild.manager.after(1, () -> {
                    if (this.isFree(a)) {
                        this.wild.flee(a, player.position(), player, 0, true);
                    }
                });
                return false;
            }
            if (there[0] > 0) {
                if (now - there[0] == 15) {
                    Voice.call(a);
                }
                return now - there[0] < 70;
            }
            if ((now - begun) % 60 < 18 || a.distanceToSqr(player) < 5 * 5 && (now - begun) % 30 < 12) {
                e.stand();
                return true;
            }
            if (e.go(player.position(), this.wild.speed(a, 0.19), 1.3 + a.getBbWidth() / 2)) {
                there[0] = now;
                Playbook.seen(player, PlayType.CURIOUS);
            }
            return true;
        };
        this.wild.send(e);
        return true;
    }

    void findChild(ServerPlayer player, List<Animal> herd) {
        for (Animal child : herd) {
            if (!child.isBaby() || !this.rested(child, PlayType.LOST_CHILD)) {
                continue;
            }
            Animal parent = null;
            for (Animal a : this.level.getEntitiesOfClass(Animal.class, child.getBoundingBox().inflate(24, 6, 24), a -> a.getClass() == child.getClass() && a.isAlive() && !a.isBaby())) {
                if (parent == null || a.distanceToSqr(child) < parent.distanceToSqr(child)) {
                    parent = a;
                }
            }
            if (parent == null || parent.distanceToSqr(child) < 9 * 9 || !this.isFree(parent)) {
                continue;
            }
            this.fetch(player, child, parent);
            return;
        }
    }

    void fetch(ServerPlayer player, Animal child, Animal parent) {
        this.rest(child, PlayType.LOST_CHILD, 1200);
        Vec3 home = parent.position();
        Voice.call(child);
        this.look(child, parent.getEyePosition(), 160);
        Errand e = this.errand(parent, 400);
        long begun = this.now();
        boolean[] found = {false};
        e.act = now -> {
            if (!child.isAlive() || child.isRemoved() || e.failed()) {
                return false;
            }
            if (now - begun < 14) {
                parent.getLookControl().setLookAt(child, 30, 40);
                return true;
            }
            if ((now - begun) % 50 == 20 && !found[0]) {
                Voice.call((now - begun) % 100 == 20 ? parent : child);
            }
            if (!found[0]) {
                if (e.go(child.position(), this.wild.speed(parent, 0.28), 1.2 + parent.getBbWidth())) {
                    found[0] = true;
                    Voice.call(parent);
                    this.seen(player, PlayType.LOST_CHILD, parent);
                    Errand back = this.errand(child, 300);
                    back.act = n -> !back.failed() && parent.isAlive() && this.wild.errands.containsKey(parent)
                            && (back.go(parent.position(), this.wild.speed(child, 0.27), 1.2 + parent.getBbWidth() / 2) || true);
                    this.wild.send(back);
                }
                return true;
            }
            if (child.distanceToSqr(parent) > 5 * 5) {
                e.stand();
                parent.getLookControl().setLookAt(child, 30, 40);
                return true;
            }
            return !e.go(home, this.wild.speed(parent, 0.22), 2);
        };
        this.wild.send(e);
    }

    void goUnder(ServerPlayer player, List<Animal> herd) {
        if (!this.rested(herd.get(0), PlayType.SHELTER)) {
            return;
        }
        this.rest(herd, PlayType.SHELTER, 200);
        List<Animal> wet = new ArrayList<>();
        for (Animal a : herd) {
            if (this.isFree(a) && this.level.isRainingAt(a.blockPosition().above())) {
                wet.add(a);
            }
        }
        if (wet.isEmpty()) {
            return;
        }
        Animal first = wet.get(0);
        RandomSource random = this.level.getRandom();
        List<Vec3> dry = new ArrayList<>();
        for (int i = 0; i < 40 && dry.size() < wet.size() + 3; i++) {
            double side = random.nextDouble() * Math.PI * 2;
            double far = 2 + random.nextDouble() * 13;
            Vec3 at = this.wild.ground(first, first.getX() + Math.cos(side) * far, first.getZ() + Math.sin(side) * far);
            if (at != null && !this.level.isRainingAt(BlockPos.containing(at).above())) {
                dry.add(at);
            }
        }
        if (dry.isEmpty()) {
            this.rest(herd, PlayType.SHELTER, 900);
            return;
        }
        for (Animal a : wet) {
            Vec3 best = null;
            for (Vec3 at : dry) {
                if (best == null || a.distanceToSqr(at) < a.distanceToSqr(best)) {
                    best = at;
                }
            }
            if (dry.size() > 1) {
                dry.remove(best);
            }
            Vec3 to = best;
            Errand e = this.errand(a, 700 + random.nextInt(200));
            boolean[] there = {false};
            e.act = now -> {
                if (e.failed() || !this.level.isRaining()) {
                    return false;
                }
                if (!there[0] && e.go(to, this.wild.speed(a, 0.28), 1)) {
                    there[0] = true;
                    this.level.sendParticles(ParticleTypes.SPLASH, a.getX(), a.getY(0.8), a.getZ(), 10, 0.3, 0.2, 0.3, 0);
                    this.seen(player, PlayType.SHELTER, a);
                }
                return true;
            };
            this.wild.send(e);
        }
    }

    boolean goDrink(ServerPlayer player, List<Animal> herd) {
        if (herd.size() < 2 || !this.rested(herd, PlayType.WATERHOLE)) {
            return false;
        }
        this.rest(herd, PlayType.WATERHOLE, 6000);
        Animal first = herd.get(0);
        List<BlockPos[]> banks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(first.blockPosition().offset(-13, -3, -13), first.blockPosition().offset(13, 1, 13))) {
            if (!this.level.isLoaded(p) || !this.level.getFluidState(p).is(FluidTags.WATER) || !this.level.getBlockState(p.above()).isAir()) {
                continue;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos bank = p.relative(d).above();
                if (this.level.getBlockState(bank.below()).isCollisionShapeFullBlock(this.level, bank.below()) && this.level.getBlockState(bank).getCollisionShape(this.level, bank).isEmpty()
                        && this.level.getFluidState(bank).isEmpty() && this.level.getBlockState(bank.above()).getCollisionShape(this.level, bank.above()).isEmpty()) {
                    banks.add(new BlockPos[] {bank, p.immutable()});
                    break;
                }
            }
        }
        if (banks.isEmpty()) {
            return false;
        }
        banks.sort(Comparator.comparingDouble(b -> first.distanceToSqr(Vec3.atBottomCenterOf(b[0]))));
        int n = 0;
        List<BlockPos> taken = new ArrayList<>();
        for (BlockPos[] bank : banks) {
            if (n >= 5 || n >= herd.size()) {
                break;
            }
            if (taken.stream().anyMatch(t -> t.distSqr(bank[0]) < 2.5)) {
                continue;
            }
            taken.add(bank[0]);
            Animal a = herd.get(n);
            this.wild.manager.after(1 + n * 25, () -> this.drink(player, a, Vec3.atBottomCenterOf(bank[0]), Vec3.atCenterOf(bank[1])));
            n++;
        }
        return n > 0;
    }

    private void drink(ServerPlayer player, Animal a, Vec3 bank, Vec3 water) {
        if (!this.isFree(a)) {
            return;
        }
        Errand e = this.errand(a, 420);
        long[] there = {0};
        e.act = now -> {
            if (e.failed()) {
                return false;
            }
            if (there[0] == 0) {
                if (e.go(bank, this.wild.speed(a, 0.21), 0.8)) {
                    there[0] = now;
                    this.seen(player, PlayType.WATERHOLE, a);
                }
                return true;
            }
            long t = now - there[0];
            a.getLookControl().setLookAt(water.x, water.y - 0.5, water.z, 30, 60);
            if (t > 15 && t % 9 == 0) {
                this.level.sendParticles(ParticleTypes.SPLASH, water.x, water.y + 0.5, water.z, 4, 0.15, 0, 0.15, 0);
                this.level.playSound(null, a, Compat.sound("entity.generic.drink"), a.getSoundSource(), 0.35F, 0.8F + a.getRandom().nextFloat() * 0.2F);
            }
            return t < 90;
        };
        this.wild.send(e);
    }

    boolean playTag(ServerPlayer player, List<Animal> herd) {
        List<Animal> young = new ArrayList<>(herd);
        young.removeIf(a -> !a.isBaby() || !this.isFree(a) || !this.rested(a, PlayType.PLAYTIME));
        if (young.size() < 2) {
            return false;
        }
        Animal one = young.get(0);
        young.sort(Comparator.comparingDouble(a -> a.distanceToSqr(one)));
        Animal two = young.get(1);
        if (two.distanceToSqr(one) > 9 * 9) {
            return false;
        }
        this.rest(one, PlayType.PLAYTIME, 1800);
        this.rest(two, PlayType.PLAYTIME, 1800);
        Vec3 middle = one.position();
        Animal[] it = {one};
        long[] swap = {this.now() + 20};
        for (Animal a : List.of(one, two)) {
            Animal other = a == one ? two : one;
            Errand e = this.errand(a, 300);
            Vec3[] to = {null};
            e.act = now -> {
                if (e.failed() || !other.isAlive() || !this.wild.errands.containsKey(other) && now > swap[0]) {
                    return false;
                }
                if (it[0] == a) {
                    if (now < swap[0]) {
                        a.getLookControl().setLookAt(other, 30, 40);
                        e.stand();
                        return true;
                    }
                    double near = 0.7 + a.getBbWidth();
                    e.go(other.position(), this.wild.speed(a, 0.34), 0.3);
                    if (a.distanceToSqr(other) < near * near) {
                        it[0] = other;
                        swap[0] = now + 24;
                        a.getJumpControl().jump();
                        Voice.call(a);
                        this.seen(player, PlayType.PLAYTIME, a);
                    }
                    return true;
                }
                if (to[0] == null || now % 14 == 0 && other.distanceToSqr(a) < 3.5 * 3.5) {
                    Vec3 away = a.position().subtract(other.position()).multiply(1, 0, 1);
                    double side = Math.atan2(away.z, away.x) + (a.getRandom().nextDouble() - 0.5) * 2.2;
                    Vec3 next = this.wild.ground(a, a.getX() + Math.cos(side) * 4, a.getZ() + Math.sin(side) * 4);
                    to[0] = next != null && next.distanceToSqr(middle) < 9 * 9 ? next : middle;
                }
                e.go(to[0], this.wild.speed(a, 0.32), 0.8);
                return true;
            };
            this.wild.send(e);
        }
        return true;
    }

    public void died(LivingEntity victim, Entity killer) {
        long now = this.now();
        if (victim instanceof ServerPlayer player) {
            this.losses.put(player.getUUID(), new Loss(player.position(), now));
        } else if (victim instanceof Animal a && killer instanceof LivingEntity && Config.on(PlayType.GOODBYE) && !(a instanceof NeutralMob) && !(a instanceof Enemy) && !(a instanceof TamableAnimal)
                && a.onGround() && this.graves.size() < 20 && this.graves.stream().noneMatch(g -> g.at.distanceToSqr(a.position()) < 24 * 24)) {
            int around = this.level.getEntitiesOfClass(Animal.class, a.getBoundingBox().inflate(12, 4, 12), o -> o != a && o.getClass() == a.getClass() && o.isAlive()).size();
            if (around >= 2 && around <= 12) {
                this.graves.add(new Grave(a.position(), a.getClass(), now + 260, now + 2400));
            }
        }
    }

    private void sayGoodbye(ServerPlayer player, List<Animal> all) {
        long now = this.now();
        for (Grave g : new ArrayList<>(this.graves)) {
            if (now < g.from || player.position().distanceToSqr(g.at) < 7 * 7) {
                continue;
            }
            List<Animal> herd = new ArrayList<>(all);
            herd.removeIf(a -> a.getClass() != g.kind || a.position().distanceToSqr(g.at) > 30 * 30);
            if (herd.size() < 2 || !this.level.getEntitiesOfClass(Monster.class, new AABB(g.at, g.at).inflate(12, 5, 12), Mob::isAlive).isEmpty()) {
                continue;
            }
            this.graves.remove(g);
            this.mourn(player, herd, g.at);
            return;
        }
    }

    void mourn(ServerPlayer player, List<Animal> herd, Vec3 at) {
        List<Animal> near = new ArrayList<>(herd);
        near.removeIf(a -> !this.isFree(a));
        near.sort(Comparator.comparingDouble(a -> a.distanceToSqr(at)));
        int n = Math.min(5, near.size());
        for (int i = 0; i < n; i++) {
            Animal a = near.get(i);
            this.wild.fears.remove(a);
            double side = Math.PI * 2 * i / n;
            Vec3 place = at.add(Math.cos(side) * (1.3 + a.getBbWidth() / 2), 0, Math.sin(side) * (1.3 + a.getBbWidth() / 2));
            Errand e = this.errand(a, 500);
            long[] there = {0};
            boolean leads = i == 0;
            e.act = now -> {
                if (e.failed()) {
                    return false;
                }
                if (there[0] == 0) {
                    if (e.go(place, this.wild.speed(a, 0.19), 1)) {
                        there[0] = now;
                        this.seen(player, PlayType.GOODBYE, a);
                    }
                    return true;
                }
                a.getLookControl().setLookAt(at.x, at.y, at.z, 20, 60);
                if (leads && now - there[0] == 70) {
                    Voice.mutter(a);
                }
                return now - there[0] < 180;
            };
            this.wild.send(e);
        }
    }

    private void sniff(ServerPlayer player) {
        Loss loss = this.losses.get(player.getUUID());
        if (loss == null || !player.isAlive() || player.isPassenger() || this.now() - loss.since > 6000) {
            return;
        }
        double far = loss.at.distanceToSqr(player.position());
        if (far > 250 * 250) {
            return;
        }
        if (far < 7 * 7) {
            this.losses.remove(player.getUUID());
            return;
        }
        for (Wolf w : this.level.getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(12, 5, 12),
                w -> w.isAlive() && w.isTame() && !w.isBaby() && !w.isOrderedToSit() && !w.isLeashed() && !w.isPassenger() && w.getTarget() == null && w.getOwner() == player && !this.wild.errands.containsKey(w))) {
            if (this.rested(w, PlayType.GOOD_NOSE)) {
                this.lead(w, player, loss.at);
                return;
            }
        }
    }

    void lead(Wolf w, ServerPlayer player, Vec3 to) {
        this.rest(w, PlayType.GOOD_NOSE, 200);
        Errand e = this.wild.errand(w, 2400, 1, 1.5);
        Vec3[] next = {null};
        long begun = this.now();
        Voice.call(w);
        e.act = now -> {
            if (w.getTarget() != null || w.isOrderedToSit() || !player.isAlive() || player.level() != this.level || e.failed() || player.distanceToSqr(w) > 30 * 30) {
                return false;
            }
            if (w.position().distanceToSqr(to) < 3 * 3) {
                w.getLookControl().setLookAt(player, 30, 40);
                if (now % 30 == 0) {
                    Voice.call(w);
                }
                if (player.position().distanceToSqr(to) < 6 * 6) {
                    this.losses.remove(player.getUUID());
                    Playbook.seen(player, PlayType.GOOD_NOSE);
                    w.getJumpControl().jump();
                    return false;
                }
                return true;
            }
            if (now - begun < 20 || player.distanceToSqr(w) > 8 * 8 && player.position().distanceToSqr(to) > w.position().distanceToSqr(to)) {
                e.stand();
                w.getLookControl().setLookAt(player, 30, 40);
                if (now % 50 == 0) {
                    Voice.call(w);
                }
                next[0] = null;
                return true;
            }
            if (next[0] == null || w.position().distanceToSqr(next[0]) < 3 * 3) {
                next[0] = this.step(w, to);
                if (next[0] == null) {
                    return false;
                }
            }
            e.go(next[0], this.wild.speed(w, 0.33), 1.5);
            return true;
        };
        this.wild.send(e);
    }

    private Vec3 step(Mob m, Vec3 to) {
        Vec3 way = to.subtract(m.position()).multiply(1, 0, 1);
        if (way.length() < 11) {
            return to;
        }
        double base = Math.atan2(way.z, way.x);
        for (int i = 0; i < 9; i++) {
            double side = base + (i + 1) / 2 * (i % 2 == 0 ? 0.35 : -0.35);
            Vec3 at = this.wild.ground(m, m.getX() + Math.cos(side) * 10, m.getZ() + Math.sin(side) * 10);
            if (at != null) {
                return at;
            }
        }
        return null;
    }

    public boolean show(PlayType type, List<Animal> cast, ServerPlayer player) {
        switch (type) {
            case TRUST, COME_TO_YOU -> cast.forEach(a -> {
                this.fed(a, player);
                this.met.clear();
            });
            case CURIOUS -> this.wonder(cast.get(0), player);
            case LOST_CHILD -> this.fetch(player, cast.get(1), cast.get(0));
            case PLAYTIME -> {
                return this.playTag(player, cast);
            }
            case WATERHOLE -> {
                return this.goDrink(player, cast);
            }
            case GOODBYE -> this.mourn(player, cast, player.position().add(player.getViewVector(1).multiply(1, 0, 1).normalize().scale(9)));
            default -> {
            }
        }
        return true;
    }

    public void showWay(Wolf w, ServerPlayer player, Vec3 to) {
        this.losses.put(player.getUUID(), new Loss(to, this.now()));
        this.lead(w, player, to);
    }
}
