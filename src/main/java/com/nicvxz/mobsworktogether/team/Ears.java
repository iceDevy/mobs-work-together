package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.EntityPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Ears {
    private record Kind(double loud, double alarm, boolean silentWhenSneaking) {}

    private static final Map<Object, Kind> KINDS = new IdentityHashMap<>();
    private static final Kind STEP = new Kind(7, 0.2, true);
    private static final Kind RUN = new Kind(13, 0.34, true);
    private static final Kind FIGHT = new Kind(16, 1, false);
    private static final Kind LANDING = new Kind(15, 1.1, false);
    private static final Kind BANG = new Kind(44, 1.4, false);
    private static final Kind BELL = new Kind(32, 1.2, false);
    private static final Kind SHOW = new Kind(28, 1.2, false);

    static {
        KINDS.put(GameEvent.STEP, STEP);
        KINDS.put(GameEvent.SWIM, STEP);
        KINDS.put(GameEvent.HIT_GROUND, new Kind(9, 0.35, true));
        KINDS.put(GameEvent.SPLASH, new Kind(12, 0.5, false));
        KINDS.put(GameEvent.BLOCK_DESTROY, new Kind(15, 0.6, false));
        KINDS.put(GameEvent.BLOCK_PLACE, new Kind(11, 0.5, false));
        KINDS.put(GameEvent.BLOCK_OPEN, new Kind(11, 0.6, false));
        KINDS.put(GameEvent.BLOCK_CLOSE, new Kind(10, 0.5, false));
        KINDS.put(GameEvent.BLOCK_ACTIVATE, new Kind(8, 0.4, false));
        KINDS.put(GameEvent.CONTAINER_OPEN, new Kind(11, 0.6, false));
        KINDS.put(GameEvent.CONTAINER_CLOSE, new Kind(8, 0.3, false));
        KINDS.put(GameEvent.EAT, new Kind(7, 0.4, false));
        KINDS.put(GameEvent.DRINK, new Kind(7, 0.4, false));
        KINDS.put(GameEvent.SHEAR, new Kind(7, 0.3, false));
        KINDS.put(GameEvent.PROJECTILE_SHOOT, new Kind(9, 0.4, true));
        KINDS.put(GameEvent.PROJECTILE_LAND, LANDING);
        KINDS.put(GameEvent.NOTE_BLOCK_PLAY, new Kind(24, 1, false));
        KINDS.put(GameEvent.INSTRUMENT_PLAY, BANG);
        KINDS.put(GameEvent.BLOCK_CHANGE, BELL);
    }

    private enum Stage {
        CALM,
        WAITS, LOOKS, GOES, SEARCHES
    }

    private final TeamManager manager;
    private final ServerLevel level;
    private final Map<Mob, Ear> ears = new LinkedHashMap<>();
    private final Map<UUID, long[]> next = new HashMap<>();
    private long nextBang;

    Ears(TeamManager manager) {
        this.manager = manager;
        this.level = manager.level;
    }

    public void gameEvent(Object event, Vec3 at, Entity source, BlockState block) {
        if (event == GameEvent.EXPLODE) {
            long now = this.level.getGameTime();
            if (now >= this.nextBang) {
                this.nextBang = now + 10;
                this.noise(this.outside(at, source), BANG, null, false);
            }
            return;
        }
        ServerPlayer by = whoMade(source);
        if (by == null || !TeamManager.huntable(by) || block != null && block.is(BlockTags.DAMPENS_VIBRATIONS)) {
            return;
        }
        Kind kind = KINDS.get(event);
        if (kind == null || kind == BELL && !this.level.getBlockState(BlockPos.containing(at)).is(Blocks.BELL)) {
            return;
        }
        if (kind == STEP && (by.isSprinting() || by.isPassenger())) {
            kind = RUN;
        }
        if (kind.silentWhenSneaking && by.isSteppingCarefully()) {
            return;
        }
        long now = this.level.getGameTime();
        long[] wait = this.next.computeIfAbsent(by.getUUID(), u -> new long[2]);
        int soft = kind == STEP || kind == RUN ? 0 : 1;
        if (now < wait[soft]) {
            return;
        }
        wait[soft] = now + (soft == 0 ? 8 : 3);
        this.noise(kind == STEP || kind == RUN ? at.add(0, 0.9, 0) : this.outside(at, source), kind, by, source instanceof Projectile);
    }

    private Vec3 outside(Vec3 at, Entity near) {
        BlockPos p = BlockPos.containing(at);
        if (!this.level.getBlockState(p).canOcclude()) {
            return at;
        }
        Vec3 best = null;
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (this.level.isLoaded(n) && !this.level.getBlockState(n).canOcclude()) {
                Vec3 v = Vec3.atCenterOf(n);
                if (best == null || (near == null ? d == Direction.UP : near.getEyePosition().distanceToSqr(v) < near.getEyePosition().distanceToSqr(best))) {
                    best = v;
                }
            }
        }
        return best == null ? at : best;
    }

    private static ServerPlayer whoMade(Entity e) {
        if (e instanceof ServerPlayer p) {
            return p;
        }
        if (e instanceof Projectile shot) {
            return shot.getOwner() instanceof ServerPlayer p ? p : null;
        }
        return e != null && e.getFirstPassenger() instanceof ServerPlayer p ? p : null;
    }

    void fight(LivingEntity victim, DamageSource source) {
        ServerPlayer by = source.getEntity() instanceof ServerPlayer p ? p : victim instanceof ServerPlayer p && source.getEntity() != null ? p : null;
        if (by == null || !TeamManager.huntable(by)) {
            return;
        }
        long now = this.level.getGameTime();
        long[] wait = this.next.computeIfAbsent(by.getUUID(), u -> new long[2]);
        if (now >= wait[1]) {
            wait[1] = now + 6;
            this.noise(victim.getEyePosition(), FIGHT, by, false);
        }
    }

    private double range(Kind kind, ServerPlayer by) {
        Difficulty d = this.level.getDifficulty();
        double r = kind.loud * Config.hearing / 100.0 * (d == Difficulty.HARD ? 1.2 : d == Difficulty.NORMAL ? 1 : 0.8)
                * (Config.intensity == Config.Intensity.BRUTAL ? 1.25 : Config.intensity == Config.Intensity.CHILL ? 0.75 : 1);
        return by != null && by.isSteppingCarefully() ? r * 0.5 : r;
    }

    private void noise(Vec3 at, Kind kind, ServerPlayer by, boolean lure) {
        double range = this.range(kind, lure ? null : by);
        if (by != null) {
            Team hunters = this.manager.team(by.getUUID());
            if (hunters != null) {
                hunters.heard(at, range, lure);
            }
        }
        List<Mob> near = this.level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(range, Math.min(range, 16), range), this::listens);
        near.sort(Comparator.comparingDouble(m -> m.distanceToSqr(at)));
        int waves = 3;
        for (Mob m : near) {
            if (!this.canHear(m, at, range)) {
                continue;
            }
            Ear ear = this.ears.get(m);
            if (ear == null) {
                if (this.ears.size() >= 64) {
                    return;
                }
                this.ears.put(m, ear = new Ear(m));
            }
            if (ear.hear(at, kind, by, lure) && waves-- > 0) {
                ear.showWave(at);
            }
        }
    }

    boolean canHear(Mob mob, Vec3 at, double range) {
        Vec3 way = mob.getEyePosition().subtract(at);
        double left = range - way.length();
        int steps = (int) Math.ceil(way.length());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        long last = BlockPos.containing(at).asLong();
        for (int i = 1; i < steps && left >= 0; i++) {
            double f = i / (double) steps;
            p.set(at.x + way.x * f, at.y + way.y * f, at.z + way.z * f);
            if (p.asLong() == last || !this.level.isLoaded(p)) {
                continue;
            }
            last = p.asLong();
            BlockState s = this.level.getBlockState(p);
            left -= s.is(BlockTags.DAMPENS_VIBRATIONS) ? 8 : s.canOcclude() ? 2 : 0;
        }
        return left >= 0;
    }

    private boolean listens(Mob mob) {
        Role role = Role.of(mob);
        return role != null && role != Role.PORTER && role != Role.FLYER && role != Role.EXTRA && mob.isAlive() && !mob.isNoAi() && mob.getTarget() == null
                && Member.of(mob) == null && !mob.isPassenger() && !mob.isVehicle() && !mob.isInWater() && Team.obeys(mob)
                && !(mob instanceof Raider r && r.hasActiveRaid());
    }

    void tick() {
        if (this.ears.isEmpty()) {
            return;
        }
        long now = this.level.getGameTime();
        if (!Config.on(PlayType.HEARING)) {
            this.close();
            return;
        }
        for (Ear e : new ArrayList<>(this.ears.values())) {
            if (!e.tick(now)) {
                this.ears.remove(e.mob);
                e.letGo();
            }
        }
        if (now % 1200 == 0) {
            this.next.keySet().removeIf(u -> this.level.getPlayerByUUID(u) == null);
        }
    }

    void close() {
        for (Ear e : this.ears.values()) {
            e.letGo();
        }
        this.ears.clear();
        this.next.clear();
    }

    public int alert() {
        int n = 0;
        for (Ear e : this.ears.values()) {
            n += e.stage == Stage.CALM ? 0 : 1;
        }
        return n;
    }

    private int goers(Vec3 place) {
        int n = 0;
        for (Ear e : this.ears.values()) {
            if ((e.stage == Stage.GOES || e.stage == Stage.SEARCHES) && e.place.distanceToSqr(place) < 12 * 12) {
                n++;
            }
        }
        return n;
    }

    public void demo(ServerPlayer player, List<Mob> cast) {
        for (Mob m : cast) {
            Ear e = new Ear(m);
            e.unaware = this.level.getGameTime() + 260;
            e.heardAt = e.unaware;
            this.ears.put(m, e);
        }
        this.manager.after(30, () -> {
            if (!player.isRemoved()) {
                this.level.playSound(null, player.blockPosition(), Compat.sound("block.stone.break"), SoundSource.PLAYERS, 1, 0.8F);
                this.noise(player.position().add(0, 0.9, 0), SHOW, player, false);
            }
        });
    }

    private final class Ear extends Goal {
        final Mob mob;
        private final Walker walker;
        Stage stage = Stage.CALM;
        Vec3 place;
        private ServerPlayer by;
        private boolean lure;
        private double alarm;
        private double loudest;
        long heardAt;
        private long until;
        private long nextLook;
        private Vec3 lookAt;
        private Vec3 outOfReach;
        private long outOfReachUntil;
        private boolean active;
        long unaware;

        Ear(Mob mob) {
            this.mob = mob;
            this.walker = new Walker(mob, Ears.this.manager);
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return this.active;
        }

        boolean hear(Vec3 at, Kind kind, ServerPlayer by, boolean lure) {
            long now = Ears.this.level.getGameTime();
            if (now < this.outOfReachUntil && at.distanceToSqr(this.outOfReach) < 9 * 9) {
                return false;
            }
            this.alarm = Math.min(2.4, Math.max(0, this.alarm - Math.max(0, now - this.heardAt) / 140.0) + kind.alarm);
            if (this.stage == Stage.CALM || kind.alarm >= this.loudest * 0.5 || now - this.heardAt > 60) {
                this.place = at;
                this.by = by;
                this.lure = lure;
                this.loudest = kind.alarm;
            }
            this.heardAt = now;
            switch (this.stage) {
                case CALM -> {
                    this.stage = Stage.WAITS;
                    this.until = now + this.travel(at);
                    return true;
                }
                case LOOKS -> {
                    if (this.alarm >= 1) {
                        this.until = Math.min(this.until, now + 7);
                    }
                }
                case GOES -> this.until = now + 320;
                case SEARCHES -> {
                    if (this.alarm >= 1) {
                        this.stage = Stage.LOOKS;
                        this.until = now + 6;
                    }
                }
                default -> {}
            }
            return false;
        }

        private int travel(Vec3 at) {
            return Math.max(3, Math.min(30, (int) (Math.sqrt(this.mob.distanceToSqr(at)) * 0.9)));
        }

        void showWave(Vec3 from) {
            if (Config.waves) {
                Ears.this.level.sendParticles(new VibrationParticleOption(new EntityPositionSource(this.mob, this.mob.getEyeHeight()), this.travel(from)),
                        from.x, from.y, from.z, 1, 0, 0, 0, 0);
            }
        }

        boolean tick(long now) {
            if (!this.mob.isAlive() || this.mob.isRemoved() || this.mob.level() != Ears.this.level || this.mob.isNoAi()) {
                return false;
            }
            if (now < this.unaware) {
                if (this.mob.getTarget() != null && this.mob.distanceToSqr(this.mob.getTarget()) > 4.5 * 4.5) {
                    this.mob.setTarget(null);
                }
                if (this.stage == Stage.CALM) {
                    this.mob.getNavigation().stop();
                    return true;
                }
            }
            if (this.mob.getTarget() != null || Member.of(this.mob) != null || this.mob.isPassenger()) {
                return false;
            }
            switch (this.stage) {
                case CALM -> {
                    return now < this.heardAt + 140 || now < this.outOfReachUntil;
                }
                case WAITS -> {
                    if (now >= this.until) {
                        this.stage = Stage.LOOKS;
                        this.until = now + 16 + this.mob.getRandom().nextInt(14);
                        this.active = true;
                        Compat.goals(this.mob).addGoal(-1, this);
                        this.mob.getNavigation().stop();
                        this.mob.setAggressive(false);
                    }
                }
                case LOOKS -> {
                    this.lookTo(this.place);
                    if (now >= this.until) {
                        this.decide(now);
                    }
                }
                case GOES -> {
                    this.lookTo(this.place);
                    if (this.walker.walk(this.place, 1.0, 2.2)) {
                        this.stage = Stage.SEARCHES;
                        this.until = now + 60 + this.mob.getRandom().nextInt(50);
                    } else if (now >= this.until || this.walker.failedPaths > 2) {
                        this.calmDown();
                    }
                }
                case SEARCHES -> {
                    if (now >= this.nextLook) {
                        this.nextLook = now + 12 + this.mob.getRandom().nextInt(14);
                        double a = this.mob.getRandom().nextDouble() * Math.PI * 2;
                        this.lookAt = this.mob.getEyePosition().add(Math.cos(a) * 6, this.mob.getRandom().nextDouble() * 2 - 1, Math.sin(a) * 6);
                    }
                    this.lookTo(this.lookAt);
                    if (now >= this.until) {
                        this.alarm = 0;
                        this.calmDown();
                    }
                }
            }
            return true;
        }

        private void lookTo(Vec3 p) {
            this.mob.getLookControl().setLookAt(p.x, p.y, p.z, 30, 40);
        }

        private void decide(long now) {
            TeamManager m = Ears.this.manager;
            int others = Ears.this.goers(this.place);
            if (this.alarm < 1 || others >= Math.max(2, (int) Math.round(4 * TeamManager.crowd(Ears.this.level.getDifficulty()))) || this.wouldBurn()) {
                this.calmDown();
                return;
            }
            if (!m.mayPlanPath()) {
                return;
            }
            Compat.knowsTheWay(this.mob, true);
            Path path = m.findPath(this.mob, BlockPos.containing(this.place), 2);
            if (path == null || !path.canReach() || !this.isOpen(path)) {
                this.outOfReach = this.place;
                this.outOfReachUntil = now + 400;
                this.calmDown();
                return;
            }
            this.stage = Stage.GOES;
            this.until = now + 400;
            this.walker.failedPaths = 0;
            if (others == 0) {
                Voice.mutter(this.mob);
            }
            if (this.by == null || this.by.isRemoved()) {
                return;
            }
            if (this.lure && this.by.distanceToSqr(this.place) > 6 * 6) {
                Playbook.beaten(this.by, PlayType.HEARING);
            } else if (this.mob.distanceToSqr(this.by) < 32 * 32) {
                Playbook.seen(this.by, PlayType.HEARING);
            }
        }

        private boolean isOpen(Path path) {
            Node end = path.getEndNode();
            if (end == null) {
                return false;
            }
            Vec3 eyes = new Vec3(end.x + 0.5, end.y + this.mob.getEyeHeight(), end.z + 0.5);
            BlockHitResult hit = Ears.this.level.clip(new ClipContext(eyes, this.place, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.mob));
            return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(this.place) < 1.1 * 1.1;
        }

        private boolean wouldBurn() {
            return Ears.this.level.isBrightOutside() && Compat.burnsInDaylight(this.mob) && Ears.this.level.canSeeSky(BlockPos.containing(this.place));
        }

        private void calmDown() {
            this.stage = Stage.CALM;
            this.letGo();
        }

        void letGo() {
            if (this.active) {
                this.active = false;
                Compat.goals(this.mob).removeGoal(this);
                if (this.mob.isAlive() && this.mob.getTarget() == null) {
                    this.mob.getNavigation().stop();
                }
            }
            if (Member.of(this.mob) == null) {
                Compat.knowsTheWay(this.mob, false);
            }
        }
    }
}
