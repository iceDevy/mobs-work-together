package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.Play;
import com.nicvxz.mobsworktogether.play.PlayDead;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.play.Show;
import com.nicvxz.mobsworktogether.play.WebTrap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class Team {
    private static final double FORGET_DISTANCE = 56;

    public final TeamManager manager;
    public final ServerLevel level;
    public final UUID playerId;
    public ServerPlayer player;
    private final Map<Mob, Member> members = new LinkedHashMap<>();
    private final List<Play> plays = new ArrayList<>();
    private final Map<PlayType, Long> readyAt = new EnumMap<>(PlayType.class);
    private final Map<PlayType, Integer> timesRun = new EnumMap<>(PlayType.class);
    private final int offset;
    private final long startedAt;
    private long emptySince;
    private long nextPlayAt;
    private long nextCallAt;
    private Vec3 lastSeen;
    private long lastSeenAt;
    private boolean searching;
    private long blockedSince = -1;
    private boolean fenced;
    private long shockedUntil;
    private int peak;
    private long flagAgainAt;
    private long rushUntil;
    private long nextDodgeAt;
    private long nextTrickAt;
    long surroundedAt = -1000;
    FlagSquad flag;
    private boolean flagless;
    final Formation formation = new Formation(this);

    Team(TeamManager manager, ServerPlayer player) {
        this.manager = manager;
        this.level = manager.level;
        this.player = player;
        this.playerId = player.getUUID();
        this.offset = player.getId() & 1023;
        this.startedAt = this.now();
        this.emptySince = this.startedAt;
        this.lastSeen = player.position();
        this.lastSeenAt = this.startedAt;
        this.nextPlayAt = this.startedAt + 50;
        this.flagless = this.level.getRandom().nextFloat() < 0.25F;
    }

    public long now() {
        return this.level.getGameTime();
    }

    public Collection<Member> members() {
        return this.members.values();
    }

    public List<Play> plays() {
        return this.plays;
    }

    public int size() {
        return this.members.size();
    }

    public Member join(Mob mob, Role role, boolean spotted) {
        Member old = this.members.get(mob);
        if (old != null) {
            return old;
        }
        if (this.members.size() >= Config.teamSize) {
            return null;
        }
        Member before = Member.of(mob);
        if (before != null) {
            before.team.remove(before);
        }
        Member m = new Member(this, mob, role);
        this.members.put(mob, m);
        this.peak = Math.max(this.peak, this.members.size());
        if (spotted) {
            this.callFriends(m);
        }
        return m;
    }

    private void remove(Member m) {
        this.members.remove(m.mob);
        m.leave();
    }

    void disband() {
        for (Play p : new ArrayList<>(this.plays)) {
            p.end();
        }
        this.plays.clear();
        for (Member m : new ArrayList<>(this.members.values())) {
            this.remove(m);
        }
        if (this.flag != null) {
            this.flag.end(null);
            this.flag = null;
        }
    }

    boolean tick() {
        long now = this.now();
        ServerPlayer current = this.level.getServer().getPlayerList().getPlayer(this.playerId);
        if (current == null || current.level() != this.level || !TeamManager.huntable(current)) {
            return false;
        }
        this.player = current;
        long t = now + this.offset;
        if (t % 5 == 0) {
            this.checkMembers();
            this.look();
        }
        if (!this.plays.isEmpty()) {
            for (Play p : new ArrayList<>(this.plays)) {
                if (!p.run()) {
                    this.plays.remove(p);
                }
            }
        }
        if (this.members.isEmpty()) {
            return now - this.emptySince < 200;
        }
        this.emptySince = now;
        if (t % 30 == 0) {
            this.checkBlocked();
        }
        if (now >= this.shockedUntil) {
            if (t % 8 == 0) {
                this.formation.update();
            } else if (t % 2 == 0) {
                this.formation.scatter();
            }
            if (t % 10 == 0 && now >= this.nextPlayAt) {
                this.pickPlay();
            }
        }
        if (t % 20 == 0 && Config.flags) {
            if (this.flag == null) {
                this.flag = FlagSquad.form(this);
            } else if (this.members.containsKey(this.flag.leader.mob)) {
                this.flag.update();
            } else {
                this.flag.end(null);
                this.flag = null;
            }
        }
        if (t % 4 == 0 && Config.on(PlayType.DODGE) && now >= this.nextDodgeAt && Habits.knows(this.player, Habits.Style.BOW)) {
            this.dodge();
        }
        for (Member m : this.members.values()) {
            m.tickOrder();
        }
        return true;
    }

    private void checkMembers() {
        long now = this.now();
        for (Member m : new ArrayList<>(this.members.values())) {
            Mob mob = m.mob;
            if (!mob.isAlive() || mob.isRemoved() || mob.level() != this.level || mob.isNoAi() || mob.distanceToSqr(this.player) > FORGET_DISTANCE * FORGET_DISTANCE) {
                if (m.play == null || !mob.isAlive() || mob.isRemoved()) {
                    this.remove(m);
                    continue;
                }
            }
            if ((now + mob.getId()) % 20 < 5) {
                Role role = Role.of(mob);
                if (role == null) {
                    this.remove(m);
                    continue;
                }
                m.role = role;
                if (m.farSighted && mob.distanceToSqr(this.player) < 14 * 14) {
                    m.farSighted = false;
                    Compat.knowsTheWay(mob, false);
                }
            }
            if (m.play != null) {
                continue;
            }
            LivingEntity target = Instinct.target(mob);
            if (target == this.player) {
                continue;
            }
            if (target != null || !obeys(mob)) {
                this.remove(m);
            } else if (this.isVisible() && mob.distanceToSqr(this.player) < 32 * 32) {
                mob.setTarget(this.player);
            } else if (now - this.lastSeenAt > this.memory()) {
                this.remove(m);
            }
        }
    }

    public static boolean obeys(Mob mob) {
        return mob instanceof Monster && !(mob instanceof NeutralMob) && Compat.hasNoBrain(mob)
                && !(mob instanceof Spider && mob.getLightLevelDependentMagicValue() >= 0.5F && !Show.isCast(mob));
    }

    private int memory() {
        Difficulty d = this.level.getDifficulty();
        return d == Difficulty.HARD ? 300 : d == Difficulty.NORMAL ? 200 : 120;
    }

    private void look() {
        long now = this.now();
        Member who = null;
        int checked = 0;
        for (Member m : this.byDistance(m -> true)) {
            if (++checked > 8) {
                break;
            }
            if (m.sees(this.player)) {
                who = m;
                break;
            }
        }
        if (who != null) {
            if (this.searching) {
                this.searching = false;
                if (now - this.lastSeenAt > 40) {
                    Voice.call(who.mob);
                }
                for (Member m : this.members.values()) {
                    if (m.play == null) {
                        m.clearOrder();
                    }
                }
            }
            this.lastSeen = this.player.position();
            this.lastSeenAt = now;
            return;
        }
        if (this.isVisible() || !Config.on(PlayType.SEARCH_PARTY)) {
            return;
        }
        List<Member> free = this.free(m -> m.mob.getTarget() == null && !m.hasOrders() && obeys(m.mob));
        if (free.isEmpty()) {
            return;
        }
        if (now - this.lastSeenAt > this.memory() - 10) {
            this.searching = false;
            return;
        }
        if (!this.searching) {
            this.searching = true;
            Voice.mutter(free.get(0).mob);
        }
        if (this.byDistance(m -> m.mob.getTarget() == null && m.play == null).size() >= 2) {
            Playbook.seen(this.player, PlayType.SEARCH_PARTY);
        }
        double spread = Math.min(9, 2 + (now - this.lastSeenAt) / 25.0);
        for (Member m : free) {
            double a = this.level.getRandom().nextDouble() * Math.PI * 2;
            m.orderSearch(this.lastSeen.add(Math.cos(a) * spread, 0, Math.sin(a) * spread), 1.0, 40 + this.level.getRandom().nextInt(30));
        }
    }

    void heard(Vec3 at, double range, boolean lure) {
        if (this.isVisible() || this.members.isEmpty() || this.unseenFor() > this.memory()) {
            return;
        }
        for (Member m : this.byDistance(m -> m.mob.getTarget() == null && m.play == null)) {
            if (this.manager.ears.canHear(m.mob, at, range)) {
                this.lastSeen = at;
                this.lastSeenAt = Math.max(this.lastSeenAt, this.now() - 60);
                for (Member other : this.members.values()) {
                    if (other.play == null) {
                        other.clearOrder();
                    }
                }
                if (lure && at.distanceToSqr(this.player.position()) > 6 * 6) {
                    Playbook.beaten(this.player, PlayType.HEARING);
                } else {
                    Playbook.seen(this.player, PlayType.HEARING);
                }
                return;
            }
        }
    }

    public boolean isVisible() {
        return this.now() - this.lastSeenAt <= 25;
    }

    public Vec3 targetPos() {
        return this.isVisible() ? this.player.position() : this.lastSeen;
    }

    public long unseenFor() {
        return this.now() - this.lastSeenAt;
    }

    private void checkBlocked() {
        List<Member> ground = this.byDistance(m -> m.role == Role.FRONT && !m.mob.isPassenger() && m.mob.onGround() && obeys(m.mob));
        if (ground.isEmpty()) {
            this.blockedSince = -1;
            this.fenced = false;
            return;
        }
        Member m = ground.get(0);
        if (m.mob.distanceToSqr(this.player) > 24 * 24) {
            return;
        }
        boolean hits = m.mob.isWithinMeleeAttackRange(this.player) && m.sees(this.player);
        Path path = this.manager.findPath(m.mob, BlockPos.containing(this.targetPos()), hits ? 0 : 1);
        boolean noWay = path == null || !path.canReach();
        this.fenced = hits && noWay;
        if (noWay && !hits) {
            if (this.player.getY() - m.mob.getY() > 1.8 && this.isVisible()) {
                Habits.note(this.player, Habits.Style.HEIGHT, 0.5);
            } else if (!this.isVisible() && this.targetPos().distanceToSqr(this.player.position()) < 6 * 6) {
                Habits.note(this.player, Habits.Style.SHELTER, 0.5);
            }
        }
        if (hits || !noWay) {
            this.blockedSince = -1;
        } else if (this.blockedSince < 0) {
            this.blockedSince = this.now();
        }
    }

    public void storm(Vec3 where) {
        this.lastSeen = this.player.position();
        this.lastSeenAt = this.now();
        for (Member m : this.byDistance(m -> m.play == null && obeys(m.mob) && m.mob.position().distanceToSqr(where) < 16 * 16)) {
            m.clearOrder();
            m.mob.setTarget(this.player);
        }
    }

    public long blockedFor() {
        return this.blockedSince < 0 ? 0 : this.now() - this.blockedSince;
    }

    boolean isPenned() {
        return this.fenced || this.blockedFor() > 0;
    }

    public void pretendBlocked(boolean blocked) {
        if (blocked) {
            this.blockedSince = this.now() - 200;
        }
    }

    public void holdPlays(int ticks) {
        this.nextPlayAt = Math.max(this.nextPlayAt, this.now() + ticks);
    }

    private void callFriends(Member caller) {
        long now = this.now();
        if (now < this.nextCallAt || !obeys(caller.mob)) {
            return;
        }
        double crowd = TeamManager.crowd(this.level.getDifficulty());
        double range = Math.min(28, 16 * crowd);
        int left = Math.max(2, (int) Math.round(5 * crowd));
        List<Mob> friends = this.idleFriends(caller.mob, range);
        if (friends.isEmpty()) {
            return;
        }
        this.nextCallAt = now + 160;
        Voice.call(caller.mob);
        Compat.swing(caller.mob);
        caller.mob.playAmbientSound();
        for (Mob f : friends) {
            if (left-- <= 0) {
                break;
            }
            this.recruit(f, 8 + (int) f.distanceTo(caller.mob) + this.level.getRandom().nextInt(12));
        }
    }

    public List<Mob> idleFriends(Mob caller, double range) {
        List<Mob> out = this.level.getEntitiesOfClass(Mob.class, caller.getBoundingBox().inflate(range, 8, range),
                f -> f != caller && f.isAlive() && !f.isNoAi() && f.getTarget() == null && Member.of(f) == null && obeys(f) && Role.of(f) != null
                        && sameSide(caller, f) && f.canAttack(this.player) && (f.distanceToSqr(caller) < 64 || f.getSensing().hasLineOfSight(caller)));
        out.sort(Comparator.comparingDouble(f -> f.distanceToSqr(caller)));
        return out;
    }

    public List<Mob> friendsFarAway(Mob runner, double range) {
        List<Mob> out = this.level.getEntitiesOfClass(Mob.class, runner.getBoundingBox().inflate(range, 10, range),
                f -> f != runner && f.isAlive() && !f.isNoAi() && f.getTarget() == null && Member.of(f) == null && obeys(f) && Role.of(f) != null && sameSide(runner, f));
        out.sort(Comparator.comparingDouble(f -> f.distanceToSqr(runner)));
        return out;
    }

    public void rush(int ticks) {
        this.rushUntil = this.now() + ticks;
    }

    boolean isRushing() {
        return this.now() < this.rushUntil;
    }

    private static boolean sameSide(Mob a, Mob b) {
        return a instanceof Raider == b instanceof Raider || a.getType() == b.getType();
    }

    public void recruit(Mob f, int delay) {
        this.manager.after(delay, () -> {
            Role role = Role.of(f);
            if (role == null || !f.isAlive() || f.isRemoved() || f.getTarget() != null || Member.of(f) != null || this.player == null
                    || !TeamManager.huntable(this.player) || !f.canAttack(this.player)) {
                return;
            }
            f.setTarget(this.player);
            Member m = this.join(f, role, false);
            if (m != null && f.distanceToSqr(this.player) > 20 * 20) {
                m.farSighted = true;
                Compat.knowsTheWay(f, true);
            }
        });
    }

    private void dodge() {
        if (!this.player.isUsingItem() || !(this.player.getUseItem().getItem() instanceof BowItem) || this.player.getTicksUsingItem() < 12) {
            return;
        }
        Vec3 look = this.player.getViewVector(1);
        for (Member m : this.free(f -> f.role == Role.FRONT && obeys(f.mob) && f.mob.onGround() && f.distanceTo(this.player) > 7 && f.distanceTo(this.player) < 30)) {
            Vec3 way = m.mob.getEyePosition().subtract(this.player.getEyePosition());
            if (look.dot(way.normalize()) < 0.985 || !m.sees(this.player)) {
                continue;
            }
            double side = this.level.getRandom().nextBoolean() ? 2.6 : -2.6;
            Vec3 flat = way.multiply(1, 0, 1).normalize();
            m.order(m.mob.position().add(-flat.z * side - flat.x, 0, flat.x * side - flat.z), 1.5, 0.6, 16);
            this.nextDodgeAt = this.now() + 50;
            Playbook.seen(this.player, PlayType.DODGE);
            return;
        }
    }

    private void pickPlay() {
        boolean bigRuns = false;
        boolean tricked = this.now() < this.nextTrickAt;
        int small = 0;
        for (Play p : this.plays) {
            bigRuns |= p.type.big;
            tricked |= p.type.isTrick();
            small += p.type.big ? 0 : 1;
        }
        long now = this.now();
        List<PlayType> options = new ArrayList<>();
        for (PlayType t : PlayType.values()) {
            if (t.isPlanned() && t.weight > 0 && Config.on(t) && this.readyAt.getOrDefault(t, 0L) <= now && !(tricked && t.isTrick()) && !(t.big ? bigRuns : small >= 2)) {
                options.add(t);
            }
        }
        Map<PlayType, Double> luck = new EnumMap<>(PlayType.class);
        for (PlayType t : options) {
            double w = t.weight * Habits.luck(this.player, t) * (Playbook.hasSeen(this.player, t) ? 1 : 2.5) / (1 + this.timesRun.getOrDefault(t, 0));
            luck.put(t, -Math.log(1 - this.level.getRandom().nextDouble()) / w);
        }
        options.sort(Comparator.comparingDouble(luck::get));
        for (PlayType t : options) {
            Play p = t.plan(this);
            if (p != null) {
                this.start(p);
                return;
            }
        }
        this.nextPlayAt = now + 20;
    }

    public void start(Play p) {
        this.plays.add(p);
        int times = this.timesRun.merge(p.type, 1, Integer::sum);
        this.readyAt.put(p.type, this.now() + (long) (p.type.cooldown * Config.intensity.breaks * Math.min(3, 0.6 + 0.4 * times)));
        if (p.type.big) {
            this.nextPlayAt = this.now() + 60;
        }
    }

    public void playEnded(Play p) {
        if (p.type.isTrick()) {
            this.nextTrickAt = this.now() + (long) ((140 + this.level.getRandom().nextInt(120)) * Config.intensity.breaks);
        }
        if (p.type.big) {
            Difficulty d = this.level.getDifficulty();
            double rest = d == Difficulty.HARD ? 80 : d == Difficulty.NORMAL ? 140 : 240;
            if (p.wasBeaten()) {
                rest *= 1.4;
            }
            this.nextPlayAt = this.now() + (long) (rest * Config.intensity.breaks);
        }
    }

    public void playSeen(Play p) {
        for (ServerPlayer other : this.level.players()) {
            if (other == this.player || other.distanceToSqr(this.player) < 24 * 24 && !other.isSpectator()) {
                Playbook.seen(other, p.type);
            }
        }
    }

    void memberHurt(Member m, DamageSource source, float amount) {
        if (source.getEntity() == this.player) {
            m.hurtAt = this.now();
            Habits.note(this.player, source.getDirectEntity() == this.player ? Habits.Style.SWORD : Habits.Style.BOW, 1);
        }
        if (m.play != null) {
            m.play.hurt(m, source, amount);
        } else if (source.getEntity() == this.player && m.mob.isAlive()) {
            this.playDead(m);
        }
    }

    private void playDead(Member m) {
        PlayType type = PlayType.PLAY_DEAD;
        if (!Config.on(type) || this.readyAt.getOrDefault(type, 0L) > this.now() || this.plays.stream().anyMatch(p -> p.type == type)
                || this.level.getRandom().nextFloat() > 0.22F * Habits.luck(this.player, type) * (Playbook.hasSeen(this.player, type) ? 1 : 1.6F)) {
            return;
        }
        Play p = PlayDead.of(m);
        if (p != null) {
            this.start(p);
        }
    }

    void memberDied(Member m, DamageSource source) {
        boolean byPlayer = source.getEntity() instanceof ServerPlayer;
        if (this.flag != null && this.flag.leader == m) {
            FlagSquad f = this.flag;
            this.flag = null;
            f.end(byPlayer ? (ServerPlayer) source.getEntity() : null);
            this.flagAgainAt = this.now() + 1200;
            this.shock();
        }
        if (m.play != null) {
            m.play.died(m, source);
        }
        this.remove(m);
        if (!byPlayer || this.peak < 3 || this.members.size() > 2 || this.members.isEmpty()) {
            return;
        }
        if (Config.on(PlayType.GET_HELP) && this.readyAt.getOrDefault(PlayType.GET_HELP, 0L) <= this.now() && this.level.getRandom().nextFloat() < 0.65F) {
            Play p = PlayType.GET_HELP.plan(this);
            if (p != null) {
                this.start(p);
            }
        }
    }

    private void shock() {
        long now = this.now();
        this.shockedUntil = now + 70;
        this.nextPlayAt = now + 260;
        for (Play p : new ArrayList<>(this.plays)) {
            p.end();
        }
        int said = 0;
        for (Member m : this.byDistance(m -> true)) {
            Vec3 away = m.mob.position().subtract(this.player.position()).multiply(1, 0, 1).normalize().scale(3);
            m.order(m.mob.position().add(away), 1.0, 1, 50 + this.level.getRandom().nextInt(25));
            if (said++ < 2) {
                Voice.mutter(m.mob);
            }
        }
    }

    void playerHurt(DamageSource source, float amount) {
        for (Play p : new ArrayList<>(this.plays)) {
            p.playerHurt(source, amount);
        }
        Member m = Member.of(source.getEntity());
        if (m != null && m.team == this && m.role == Role.SPIDER && source.getDirectEntity() == m.mob && Config.on(PlayType.WEB_TRAP)
                && this.readyAt.getOrDefault(PlayType.WEB_TRAP, 0L) <= this.now() && WebTrap.spring(this, m)) {
            this.readyAt.put(PlayType.WEB_TRAP, this.now() + (long) (300 * Config.intensity.breaks * Math.min(4, 0.5 + 0.5 * this.timesRun.get(PlayType.WEB_TRAP))));
        }
    }

    void playerBlocked(DamageSource source) {
        Habits.note(this.player, Habits.Style.SHIELD, 1);
        for (Play p : new ArrayList<>(this.plays)) {
            p.blocked(source);
        }
    }

    void playerDied() {
        int n = 0;
        for (Member m : this.byDistance(m -> !m.mob.isPassenger() && m.mob.distanceToSqr(this.player) < 20 * 20)) {
            if (n >= 5) {
                break;
            }
            Mob mob = m.mob;
            int wait = 6 + n * 5;
            if (n++ < 2) {
                this.manager.after(wait, () -> Voice.call(mob));
            }
            for (int hop = 0; hop < 3; hop++) {
                this.manager.after(wait + hop * 13, () -> {
                    if (mob.isAlive() && mob.onGround()) {
                        Play.push(mob, new Vec3(0, 0.36, 0));
                        Compat.swing(mob);
                    }
                });
            }
        }
    }

    public Mob leader() {
        return this.flag == null ? null : this.flag.leader.mob;
    }

    public void wantFlag() {
        this.flagless = false;
    }

    public String flagName() {
        return this.flag == null ? "" : this.flag.title(this.player).getString();
    }

    boolean flagless() {
        return this.flagless || this.now() < this.flagAgainAt;
    }

    public List<Member> free(Predicate<Member> which) {
        return this.byDistance(m -> m.isFree() && which.test(m));
    }

    public List<Member> byDistance(Predicate<Member> which) {
        List<Member> out = new ArrayList<>();
        for (Member m : this.members.values()) {
            if (which.test(m)) {
                out.add(m);
            }
        }
        out.sort(Comparator.comparingDouble(m -> m.mob.distanceToSqr(this.player)));
        return out;
    }

    public static boolean isLit(Entity e) {
        return e instanceof Creeper c && (c.getSwellDir() > 0 || c.isIgnited());
    }
}
