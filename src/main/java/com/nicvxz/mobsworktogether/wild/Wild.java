package com.nicvxz.mobsworktogether.wild;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Wild {
    private static final Map<ServerLevel, Wild> ALL = new IdentityHashMap<>();

    private final ServerLevel level;
    final TeamManager manager;
    public final Minds minds;
    final Map<Mob, Errand> errands = new LinkedHashMap<>();
    private final Map<UUID, Long> waiting = new HashMap<>();
    final Map<Animal, Fear> fears = new LinkedHashMap<>();
    private long nextAlarm;
    private long nextBang;
    private UUID alarmAbout;
    private long alarmAt;

    record Fear(UUID of, long until) {}

    private Wild(ServerLevel level) {
        this.level = level;
        this.manager = TeamManager.of(level);
        this.minds = new Minds(this, level);
    }

    public static Wild of(ServerLevel level) {
        return ALL.computeIfAbsent(level, Wild::new);
    }

    public static void closeAll() {
        for (Wild w : ALL.values()) {
            for (Errand e : new ArrayList<>(w.errands.values())) {
                e.finish();
            }
            w.errands.clear();
            w.fears.clear();
            w.minds.clear();
        }
        ALL.clear();
    }

    public int busy() {
        return this.errands.size();
    }

    public void tick() {
        long now = this.level.getGameTime();
        if (!this.errands.isEmpty()) {
            for (Errand e : new ArrayList<>(this.errands.values())) {
                if (!e.run(now)) {
                    this.errands.remove(e.mob, e);
                    e.finish();
                }
            }
        }
        for (ServerPlayer player : this.level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            long t = now + player.getId();
            this.minds.tick(player, t);
            if (t % 10 == 0 && Config.on(PlayType.WOLF_PACK)) {
                this.dogs(player);
            }
            if (t % 4 == 1 && Config.on(PlayType.FUSE_EARS)) {
                this.hearFuses(player);
            }
            if (t % 10 == 4 && !this.fears.isEmpty()) {
                this.keepAway(player, now);
            }
            if (t % 20 == 5 && Config.on(PlayType.VILLAGE_WATCH) && now >= this.nextAlarm) {
                this.watch(player);
            }
            if (t % 20 == 12 && Config.on(PlayType.GUARD_DOG)) {
                this.guardDogs(player);
            }
            if (t % 20 == 17 && Config.on(PlayType.CAT_GUARD)) {
                this.cats(player);
            }
            if (t % 160 == 33 && Config.on(PlayType.HUDDLE) && !this.level.isBrightOutside()) {
                this.huddle(player);
            }
            if (t % 80 == 15 && Config.on(PlayType.GOLEM_CREW)) {
                this.repair(player);
            }
        }
        if (now % 1200 == 0) {
            this.minds.forget();
            this.waiting.values().removeIf(until -> until < now);
            this.fears.entrySet().removeIf(e -> e.getValue().until < now || e.getKey().isRemoved());
        }
    }

    void send(Errand e) {
        Errand old = this.errands.remove(e.mob);
        if (old != null) {
            old.finish();
        }
        this.errands.put(e.mob, e);
        e.begin();
    }

    Errand errand(Mob mob, int ticks, double speed, double reach) {
        Errand e = new Errand(mob, this.manager, ticks);
        e.speed = speed;
        e.reach = reach;
        return e;
    }

    public void hurt(LivingEntity victim, DamageSource source) {
        if (victim instanceof Animal animal && source.getEntity() instanceof LivingEntity attacker && attacker != victim && !(victim instanceof NeutralMob) && !(victim instanceof Enemy)
                && !isPet(animal)) {
            this.manager.after(0, () -> this.react(animal, attacker));
        }
    }

    private void react(Animal animal, LivingEntity attacker) {
        if (animal.isRemoved() && !animal.isDeadOrDying() || animal.level() != this.level) {
            return;
        }
        List<Animal> herd = this.level.getEntitiesOfClass(Animal.class, animal.getBoundingBox().inflate(11, 4, 11),
                a -> a.getClass() == animal.getClass() && a.isAlive() && !a.isNoAi() && !a.isPassenger() && !a.isVehicle() && !isPet(a) && !a.isLeashed());
        ServerPlayer player = attacker instanceof ServerPlayer p ? p : null;
        if (animal.isBaby() && Config.on(PlayType.ANGRY_PARENTS) && !(player != null && (player.isCreative() || player.isSpectator()))) {
            this.defend(animal, attacker, herd, player);
        }
        if (player != null) {
            this.minds.betrayed(animal, player);
        }
        boolean safe = player != null && (player.isCreative() || player.isSpectator());
        if (Config.on(PlayType.WARY) && player != null && !safe) {
            for (Animal a : herd) {
                this.fear(a, player);
            }
        }
        if (!animal.isDeadOrDying() && this.minds.runToFriend(animal, attacker)) {
            herd.remove(animal);
        }
        if (Config.on(PlayType.HERD_RUN) && this.runTogether(animal, attacker.position(), herd, player, attacker)) {
            return;
        }
        if (Config.on(PlayType.GET_AWAY) && !animal.isDeadOrDying() && herd.contains(animal)) {
            Errand busy = this.errands.get(animal);
            if ((busy == null || !busy.flight && busy.follow == null) && this.flee(animal, attacker.position(), attacker, 4, true) && player != null) {
                Playbook.seen(player, PlayType.GET_AWAY);
            }
        }
    }

    public void fear(Animal a, ServerPlayer player) {
        if (this.fears.size() < 200) {
            this.fears.put(a, new Fear(player.getUUID(), this.level.getGameTime() + 2400));
        }
    }

    private void keepAway(ServerPlayer player, long now) {
        double near = player.isShiftKeyDown() ? 3.5 : 8;
        int n = 0;
        for (Map.Entry<Animal, Fear> e : new ArrayList<>(this.fears.entrySet())) {
            Animal a = e.getKey();
            if (!e.getValue().of.equals(player.getUUID()) || a.distanceToSqr(player) > near * near) {
                continue;
            }
            if (!Config.on(PlayType.WARY) || !a.isAlive() || a.isRemoved() || e.getValue().until < now || player.isCreative() || isPet(a) || a.isLeashed()
                    || a.isFood(player.getMainHandItem()) || a.isFood(player.getOffhandItem())) {
                this.fears.remove(a);
                continue;
            }
            Errand busy = this.errands.get(a);
            if (busy != null && (busy.flight || busy.follow != null) || a.isPassenger() || a.isVehicle() || !a.getSensing().hasLineOfSight(player)) {
                continue;
            }
            if (!this.flee(a, player.position(), player, 1, false)) {
                this.fears.remove(a);
                continue;
            }
            Playbook.seen(player, PlayType.WARY);
            if (++n >= 6) {
                return;
            }
        }
    }

    private void hearFuses(ServerPlayer player) {
        for (Creeper c : this.level.getEntitiesOfClass(Creeper.class, player.getBoundingBox().inflate(20, 8, 20), c -> c.isAlive() && (c.getSwellDir() > 0 || c.isIgnited()))) {
            int n = 0;
            for (Mob m : this.level.getEntitiesOfClass(Mob.class, c.getBoundingBox().inflate(7, 4, 7), this::minds)) {
                Errand busy = this.errands.get(m);
                if (busy != null && (busy.flight || busy.follow != null)) {
                    continue;
                }
                if (this.flee(m, c.position(), null, 0, true)) {
                    Playbook.seen(player, PlayType.FUSE_EARS);
                }
                if (++n >= 12) {
                    break;
                }
            }
        }
    }

    private boolean minds(Mob m) {
        if (!m.isAlive() || m.isNoAi() || m.isPassenger() || m.isVehicle() || m.isLeashed() || m instanceof NeutralMob || m instanceof Enemy) {
            return false;
        }
        return m instanceof Animal a ? !isPet(a) : m instanceof Villager v && !v.isSleeping() && !v.isTrading();
    }

    double speed(Mob m, double wanted) {
        return Math.max(0.5, Math.min(2.2, wanted / Math.max(0.05, m.getAttributeValue(Attributes.MOVEMENT_SPEED))));
    }

    private static double pace(Mob m, boolean fast) {
        return Math.max(0.5, Math.min(2.2, (fast ? 0.36 : 0.31) / Math.max(0.05, m.getAttributeValue(Attributes.MOVEMENT_SPEED))));
    }

    boolean flee(Mob m, Vec3 from, LivingEntity threat, int legs, boolean fast) {
        Vec3 to = this.wayOut(m, from);
        if (to == null) {
            return false;
        }
        Errand e = this.errand(m, 60, pace(m, fast), 1.5);
        e.flight = true;
        e.to = to;
        e.arrive = () -> {};
        Vec3 start = m.position();
        e.over = () -> {
            if (m.distanceToSqr(start) < 2.5 * 2.5) {
                this.fears.remove(m);
            } else if (legs > 0 && threat != null) {
                this.manager.after(1, () -> {
                    if (m.isAlive() && !m.isRemoved() && threat.isAlive() && m.level() == this.level && threat.level() == this.level && !this.errands.containsKey(m)
                            && !m.isLeashed() && !m.isPassenger() && m.distanceToSqr(threat) < 12 * 12 && m.getSensing().hasLineOfSight(threat)) {
                        this.flee(m, threat.position(), threat, legs - 1, legs > 2);
                    }
                });
            }
        };
        this.send(e);
        return true;
    }

    private Vec3 wayOut(Mob m, Vec3 from) {
        Vec3 away = m.position().subtract(from).multiply(1, 0, 1);
        double base = away.lengthSqr() < 0.01 ? m.getRandom().nextDouble() * Math.PI * 2 : Math.atan2(away.z, away.x);
        Vec3 best = null;
        double most = -1000;
        for (int i = 0; i < 11; i++) {
            double turn = (i + 1) / 2 * (i % 2 == 0 ? 0.34 : -0.34);
            double far = 9 + m.getRandom().nextInt(4);
            Vec3 at = this.ground(m, m.getX() + Math.cos(base + turn) * far, m.getZ() + Math.sin(base + turn) * far);
            if (at == null) {
                continue;
            }
            double score = Math.sqrt(at.distanceToSqr(from)) - Math.abs(turn) * 2.5 + m.getRandom().nextDouble() * 3;
            if (this.level.clip(new ClipContext(from.add(0, 1.6, 0), at.add(0, m.getEyeHeight(), 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, m)).getType() != HitResult.Type.MISS) {
                score += 5;
            }
            if (score > most) {
                most = score;
                best = at;
            }
        }
        return best;
    }

    Vec3 ground(Mob m, double x, double z) {
        BlockPos p = BlockPos.containing(x, m.getY() + 3, z);
        if (!this.level.isLoaded(p)) {
            return null;
        }
        for (int i = 0; i < 7; i++) {
            if (Compat.isWalkable(m, p)) {
                return Vec3.atBottomCenterOf(p);
            }
            p = p.below();
        }
        return null;
    }

    static boolean isPet(Animal a) {
        return a instanceof TamableAnimal t && t.isTame() || a instanceof AbstractHorse h && h.isTamed();
    }

    public void bang(Vec3 at) {
        long now = this.level.getGameTime();
        if (!Config.on(PlayType.HERD_RUN) || now < this.nextBang) {
            return;
        }
        this.nextBang = now + 20;
        this.manager.after(0, () -> this.scare(at));
    }

    private void scare(Vec3 at) {
        List<Animal> all = this.level.getEntitiesOfClass(Animal.class, new AABB(at, at).inflate(16, 8, 16),
                a -> a.isAlive() && !a.isNoAi() && !a.isPassenger() && !a.isVehicle() && !(a instanceof NeutralMob) && !(a instanceof Enemy) && !isPet(a) && !a.isLeashed());
        while (!all.isEmpty()) {
            Animal first = all.get(0);
            List<Animal> herd = new ArrayList<>();
            for (Animal a : all) {
                if (a.getClass() == first.getClass() && a.distanceToSqr(first) < 12 * 12) {
                    herd.add(a);
                }
            }
            all.removeAll(herd);
            this.runTogether(first, at, herd, this.level.getNearestPlayer(first, 32) instanceof ServerPlayer p ? p : null, null);
        }
    }

    boolean runTogether(Animal victim, Vec3 from, List<Animal> herd, ServerPlayer player, LivingEntity threat) {
        herd.removeIf(a -> {
            Errand e = this.errands.get(a);
            return e != null && (e.follow != null || e.until - this.level.getGameTime() > 45);
        });
        if (herd.size() < 3) {
            return false;
        }
        Vec3 middle = Vec3.ZERO;
        for (Animal a : herd) {
            middle = middle.add(a.position());
        }
        middle = middle.scale(1.0 / herd.size());
        Vec3 way = middle.subtract(from).multiply(1, 0, 1);
        if (way.lengthSqr() < 1) {
            way = victim.position().subtract(from).multiply(1, 0, 1);
        }
        way = way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize();
        Vec3 out = this.wayOut(victim, from);
        if (out != null) {
            Vec3 better = out.subtract(victim.position()).multiply(1, 0, 1);
            way = better.lengthSqr() < 1 ? way : better.normalize();
        }
        int n = 0;
        for (Animal a : herd) {
            if (n++ >= 16) {
                break;
            }
            Errand e = this.errand(a, 75 + this.level.getRandom().nextInt(20), pace(a, true), 2);
            e.flight = true;
            Vec3 place = middle.add(a.position().subtract(middle).multiply(0.75, 0, 0.75));
            e.to = new Vec3(place.x + way.x * 13, a.getY(), place.z + way.z * 13);
            e.arrive = () -> {};
            if (threat != null && Config.on(PlayType.GET_AWAY)) {
                e.over = () -> this.manager.after(1, () -> {
                    if (a.isAlive() && !a.isRemoved() && threat.isAlive() && a.level() == threat.level() && !this.errands.containsKey(a) && a.distanceToSqr(threat) < 11 * 11) {
                        this.flee(a, threat.position(), threat, 2, false);
                    }
                });
            }
            this.send(e);
        }
        if (player != null) {
            Playbook.seen(player, PlayType.HERD_RUN);
        }
        return true;
    }

    private void defend(Animal baby, LivingEntity attacker, List<Animal> herd, ServerPlayer player) {
        herd.sort(Comparator.comparingDouble(a -> a.distanceToSqr(baby)));
        int n = 0;
        for (Animal parent : herd) {
            Errand busy = this.errands.get(parent);
            if (parent.isBaby() || busy != null && busy.follow != null) {
                continue;
            }
            if (n++ >= 3) {
                break;
            }
            Errand e = this.errand(parent, 110, 1.7, 0.9 + parent.getBbWidth() / 2 + attacker.getBbWidth() / 2);
            e.follow = attacker;
            e.arrive = () -> this.headbutt(parent, attacker);
            this.send(e);
            if (n == 1) {
                Voice.call(parent);
            }
        }
        if (n > 0 && player != null) {
            Playbook.seen(player, PlayType.ANGRY_PARENTS);
        }
    }

    private void headbutt(Animal parent, LivingEntity attacker) {
        float damage = parent instanceof Chicken ? 1 : parent instanceof AbstractHorse ? 4 : 2;
        Compat.hurt(this.level, attacker, this.level.damageSources().mobAttack(parent), damage);
        Compat.knockBack(attacker, parent instanceof Chicken ? 0.3 : 1.1, parent.getX() - attacker.getX(), parent.getZ() - attacker.getZ(), parent);
        this.level.playSound(null, parent, SoundEvents.GOAT_RAM_IMPACT, parent.getSoundSource(), 0.8F, 1);
    }

    public static Animal inFrontOf(Animal child) {
        List<Animal> family = child.level().getEntitiesOfClass(Animal.class, child.getBoundingBox().inflate(12, 4, 12),
                a -> a != child && a.getClass() == child.getClass() && a.isAlive());
        Animal parent = null;
        for (Animal a : family) {
            if (a.getAge() >= 0 && (parent == null || a.distanceToSqr(child) < parent.distanceToSqr(child))) {
                parent = a;
            }
        }
        Animal ahead = null;
        int place = 0;
        for (Animal a : family) {
            if (a.getAge() < 0 && a.getId() < child.getId() && (parent == null || a.distanceToSqr(parent) < 14 * 14)) {
                place++;
                if (ahead == null || (parent == null ? a.distanceToSqr(child) < ahead.distanceToSqr(child) : a.getId() > ahead.getId())) {
                    ahead = a;
                }
            }
        }
        if (place >= 2 && child.level().getNearestPlayer(child, 12) instanceof ServerPlayer p) {
            Playbook.seen(p, PlayType.SINGLE_FILE);
        }
        return ahead;
    }

    private void dogs(ServerPlayer owner) {
        List<Wolf> pack = this.level.getEntitiesOfClass(Wolf.class, owner.getBoundingBox().inflate(24, 10, 24),
                w -> w.isAlive() && w.isTame() && !w.isOrderedToSit() && w.getTarget() != null && w.getTarget().isAlive() && w.getOwner() == owner);
        if (pack.isEmpty()) {
            return;
        }
        for (Wolf w : new ArrayList<>(pack)) {
            if (w.getHealth() < w.getMaxHealth() * 0.4F && !this.errands.containsKey(w)) {
                pack.remove(w);
                w.setTarget(null);
                Errand e = this.errand(w, 130, 1.35, 2.2);
                e.follow = owner;
                this.send(e);
                Voice.call(w);
                Playbook.seen(owner, PlayType.WOLF_PACK);
            } else if (this.errands.containsKey(w)) {
                pack.remove(w);
            }
        }
        Map<LivingEntity, List<Wolf>> hunts = new HashMap<>();
        for (Wolf w : pack) {
            hunts.computeIfAbsent(w.getTarget(), k -> new ArrayList<>()).add(w);
        }
        hunts.forEach((prey, wolves) -> {
            if (wolves.size() < 2) {
                return;
            }
            wolves.sort(Comparator.comparingInt(Wolf::getId));
            double first = Math.atan2(wolves.get(0).getZ() - prey.getZ(), wolves.get(0).getX() - prey.getX());
            for (int i = 1; i < wolves.size(); i++) {
                Wolf w = wolves.get(i);
                double wanted = first + Math.PI * 2 * i / wolves.size();
                double angle = Math.atan2(w.getZ() - prey.getZ(), w.getX() - prey.getX());
                double off = Math.abs(Math.atan2(Math.sin(wanted - angle), Math.cos(wanted - angle)));
                if (off > 0.8 && w.distanceToSqr(prey) > 2.4 * 2.4 && w.distanceToSqr(prey) < 14 * 14) {
                    double next = angle + Math.min(off, 1.2) * Math.signum(Math.sin(wanted - angle));
                    Errand e = this.errand(w, 9, 1.25, 0.8);
                    e.to = prey.position().add(Math.cos(next) * 2.8, 0, Math.sin(next) * 2.8);
                    this.send(e);
                }
            }
            Playbook.seen(owner, PlayType.WOLF_PACK);
        });
    }

    private void guardDogs(ServerPlayer owner) {
        long now = this.level.getGameTime();
        List<Wolf> dogs = this.level.getEntitiesOfClass(Wolf.class, owner.getBoundingBox().inflate(12, 6, 12),
                w -> w.isAlive() && w.isTame() && !w.isBaby() && w.getTarget() == null && w.getOwner() == owner && this.waiting.getOrDefault(w.getUUID(), 0L) <= now);
        if (dogs.isEmpty()) {
            return;
        }
        Vec3 look = owner.getViewVector(1);
        for (Monster danger : this.level.getEntitiesOfClass(Monster.class, owner.getBoundingBox().inflate(14, 6, 14), m -> m.isAlive() && m.getTarget() == owner)) {
            Vec3 way = danger.position().subtract(owner.position());
            if (look.dot(way.normalize()) > 0.35) {
                continue;
            }
            dogs.sort(Comparator.comparingDouble(w -> w.distanceToSqr(danger)));
            Wolf dog = dogs.get(0);
            this.waiting.put(dog.getUUID(), now + 160);
            for (int i = 0; i < 12; i++) {
                this.manager.after(1 + i * 3, () -> {
                    if (dog.isAlive() && danger.isAlive()) {
                        dog.getLookControl().setLookAt(danger, 60, 60);
                    }
                });
            }
            this.level.playSound(null, dog, Compat.sound("entity.wolf.growl"), dog.getSoundSource(), 1.3F, 1);
            Playbook.seen(owner, PlayType.GUARD_DOG);
            return;
        }
    }

    private void cats(ServerPlayer owner) {
        long now = this.level.getGameTime();
        for (Cat cat : this.level.getEntitiesOfClass(Cat.class, owner.getBoundingBox().inflate(12, 6, 12),
                c -> c.isAlive() && c.isTame() && !c.isBaby() && !c.isOrderedToSit() && !c.isPassenger() && c.getOwner() == owner
                        && !this.errands.containsKey(c) && this.waiting.getOrDefault(c.getUUID(), 0L) <= now)) {
            Creeper threat = null;
            for (Creeper c : this.level.getEntitiesOfClass(Creeper.class, owner.getBoundingBox().inflate(13, 5, 13), c -> c.isAlive() && c.getTarget() == owner && c.getSwellDir() <= 0)) {
                if (threat == null || c.distanceToSqr(owner) < threat.distanceToSqr(owner)) {
                    threat = c;
                }
            }
            if (threat == null) {
                return;
            }
            Creeper creeper = threat;
            this.waiting.put(cat.getUUID(), now + 240);
            Errand e = this.errand(cat, 90, 1.5, 3.4);
            e.follow = creeper;
            e.arrive = () -> this.level.playSound(null, cat, Compat.sound("entity.cat.hiss"), cat.getSoundSource(), 1.2F, 1);
            this.send(e);
            this.level.playSound(null, cat, Compat.sound("entity.cat.hiss"), cat.getSoundSource(), 1, 1.1F);
            Playbook.seen(owner, PlayType.CAT_GUARD);
            return;
        }
    }

    private void huddle(ServerPlayer player) {
        List<Animal> all = this.level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(28, 8, 28), a -> this.mayHuddle(a, player));
        if (all.size() < 4 || all.size() > 60) {
            return;
        }
        List<Animal> herd = List.of();
        for (Animal heart : all) {
            List<Animal> around = new ArrayList<>();
            for (Animal a : all) {
                if (a.getClass() == heart.getClass() && a.distanceToSqr(heart) < 15 * 15) {
                    around.add(a);
                }
            }
            if (around.size() > herd.size() && around.size() <= 14) {
                herd = around;
            }
        }
        if (herd.size() >= 4 && this.gather(herd) && player.distanceToSqr(herd.get(0)) < 20 * 20) {
            Playbook.seen(player, PlayType.HUDDLE);
        }
    }

    private boolean mayHuddle(Animal a, ServerPlayer player) {
        return a.isAlive() && !a.isNoAi() && a.onGround() && this.minds.rested(a, PlayType.LOOKOUT) && !(a instanceof NeutralMob) && !(a instanceof TamableAnimal) && !isPet(a) && !a.isPassenger() && !a.isVehicle()
                && !a.isLeashed() && !a.isInLove() && !this.errands.containsKey(a) && !a.isFood(player.getMainHandItem()) && !a.isFood(player.getOffhandItem());
    }

    public boolean gather(List<Animal> herd) {
        Vec3 middle = Vec3.ZERO;
        for (Animal a : herd) {
            middle = middle.add(a.position());
        }
        middle = middle.scale(1.0 / herd.size());
        List<Animal> old = new ArrayList<>();
        List<Animal> young = new ArrayList<>();
        for (Animal a : herd) {
            (a.isBaby() ? young : old).add(a);
        }
        if (old.size() > 12) {
            return false;
        }
        double wide = herd.get(0).getBbWidth();
        double radius = Math.max(young.isEmpty() ? 0.9 : 1.5, old.size() * (wide + 0.35) / (Math.PI * 2));
        Vec3 heart = middle;
        old.sort(Comparator.comparingDouble(a -> Math.atan2(a.getZ() - heart.z, a.getX() - heart.x)));
        for (int i = 0; i < old.size(); i++) {
            double a = Math.PI * 2 * i / old.size() - Math.PI;
            this.rest(old.get(i), middle.add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
        for (Animal a : young) {
            this.rest(a, middle);
        }
        return true;
    }

    private void rest(Animal a, Vec3 at) {
        Errand e = this.errand(a, 420 + this.level.getRandom().nextInt(60), 0.9, 0.8);
        e.to = at;
        e.idle = true;
        this.send(e);
    }

    private boolean canHelp(Villager v) {
        return v.isAlive() && !v.isBaby() && !v.isSleeping() && !v.isTrading() && !v.isNoAi() && !this.errands.containsKey(v)
                && !v.getBrain().hasMemoryValue(MemoryModuleType.IS_PANICKING);
    }

    private void repair(ServerPlayer player) {
        long now = this.level.getGameTime();
        for (IronGolem golem : this.level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(32, 12, 32),
                g -> g.isAlive() && g.getTarget() == null && g.getHealth() < g.getMaxHealth() * 0.75F && this.waiting.getOrDefault(g.getUUID(), 0L) <= now)) {
            if (!this.level.getEntitiesOfClass(Monster.class, golem.getBoundingBox().inflate(14, 6, 14), Mob::isAlive).isEmpty()) {
                continue;
            }
            Villager smith = null;
            for (Villager v : this.level.getEntitiesOfClass(Villager.class, golem.getBoundingBox().inflate(20, 6, 20), this::canHelp)) {
                if (smith == null || v.distanceToSqr(golem) < smith.distanceToSqr(golem)) {
                    smith = v;
                }
            }
            if (smith == null) {
                continue;
            }
            Villager v = smith;
            this.waiting.put(golem.getUUID(), now + 700);
            Errand e = this.errand(v, 260, 0.75, 2.3);
            e.follow = golem;
            e.arrive = () -> {
                Compat.swing(v);
                golem.heal(20);
                this.level.playSound(null, golem, SoundEvents.IRON_GOLEM_REPAIR, golem.getSoundSource(), 1, 1);
                this.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, golem.getX(), golem.getY(0.7), golem.getZ(), 10, 0.6, 0.6, 0.6, 0);
                Voice.call(v);
                if (player.distanceToSqr(golem) < 28 * 28) {
                    Playbook.seen(player, PlayType.GOLEM_CREW);
                }
            };
            e.over = () -> this.showInHand(v, v.getMainHandItem());
            this.send(e);
            this.showInHand(v, new ItemStack(Items.IRON_INGOT));
            Errand wait = this.errand(golem, 220, 0, 100);
            wait.follow = v;
            this.send(wait);
            return;
        }
    }

    private void showInHand(Villager v, ItemStack stack) {
        Compat.pretendToWear(this.level, v, EquipmentSlot.MAINHAND, stack);
    }

    private void watch(ServerPlayer player) {
        for (Villager v : this.level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(32, 10, 32), v -> v.isAlive() && !v.isBaby() && !v.isSleeping())) {
            LivingEntity hostile = v.getBrain().getMemory(MemoryModuleType.NEAREST_HOSTILE).orElse(null);
            if (!(hostile instanceof Mob mob) || !mob.isAlive() || isKept(mob) || this.level.getRaidAt(v.blockPosition()) != null) {
                continue;
            }
            long now = this.level.getGameTime();
            if (mob.getUUID().equals(this.alarmAbout) && now - this.alarmAt < 3600) {
                continue;
            }
            this.alarmAbout = mob.getUUID();
            this.alarmAt = now;
            this.nextAlarm = now + 500;
            Voice.call(v);
            int helpers = 0;
            for (IronGolem g : this.level.getEntitiesOfClass(IronGolem.class, hostile.getBoundingBox().inflate(40, 12, 40),
                    g -> g.isAlive() && (g.getTarget() == null || g.getTarget() == hostile))) {
                if (helpers++ < 2 && g.getTarget() == null && g.canAttack(hostile)) {
                    Errand busy = this.errands.remove(g);
                    if (busy != null) {
                        busy.finish();
                    }
                    g.setTarget(hostile);
                }
            }
            boolean bell = this.ringBell(v, hostile, player);
            if (helpers > 0 || bell) {
                Playbook.seen(player, PlayType.VILLAGE_WATCH);
            }
            return;
        }
    }

    private static boolean isKept(Mob mob) {
        return mob.isPassenger() || mob.isLeashed() || mob.hasCustomName() || mob.isPersistenceRequired();
    }

    private boolean ringBell(Villager caller, LivingEntity hostile, ServerPlayer player) {
        BlockPos bell = this.level.getPoiManager().findClosest(p -> p.is(PoiTypes.MEETING), caller.blockPosition(), 40, PoiManager.Occupancy.ANY).orElse(null);
        if (bell == null || hostile.distanceToSqr(Vec3.atCenterOf(bell)) < 5 * 5) {
            return false;
        }
        Villager runner = null;
        for (Villager v : this.level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(28, 8, 28),
                v -> v.isAlive() && !v.isBaby() && !v.isTrading() && !v.isSleeping() && !v.isNoAi() && v.distanceToSqr(hostile) > 5 * 5)) {
            if (runner == null || v.distanceToSqr(Vec3.atCenterOf(bell)) < runner.distanceToSqr(Vec3.atCenterOf(bell))) {
                runner = v;
            }
        }
        if (runner == null) {
            return false;
        }
        Villager v = runner;
        Errand e = this.errand(v, 240, 0.9, 1.9);
        e.to = Vec3.atBottomCenterOf(bell);
        e.arrive = () -> {
            BlockState s = this.level.getBlockState(bell);
            if (s.getBlock() instanceof BellBlock block) {
                Compat.swing(v);
                block.attemptToRing(v, this.level, bell, null);
                for (int i = 1; i < 4; i++) {
                    this.manager.after(i * 12, () -> {
                        if (this.level.getBlockState(bell).getBlock() instanceof BellBlock b) {
                            b.attemptToRing(this.level, bell, null);
                        }
                    });
                }
            }
        };
        this.send(e);
        return true;
    }
}
