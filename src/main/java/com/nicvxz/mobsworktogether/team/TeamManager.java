package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.Grudge;
import com.nicvxz.mobsworktogether.play.Play;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;

public final class TeamManager {
    public static final String RIDING = "mwt_riding";
    private static final Map<ServerLevel, TeamManager> ALL = new IdentityHashMap<>();

    public final ServerLevel level;
    private final Map<UUID, Team> teams = new HashMap<>();
    private final Map<BlockPos, Long> webs = new HashMap<>();
    private final List<Later> later = new ArrayList<>();
    private static final long PATH_TIME = 2_000_000;
    private int pathsLeft;
    private long pathTime;
    public final Ears ears;

    private record Later(long at, Runnable what) {}

    private TeamManager(ServerLevel level) {
        this.level = level;
        this.ears = new Ears(this);
    }

    public static TeamManager of(ServerLevel level) {
        return ALL.computeIfAbsent(level, TeamManager::new);
    }

    public static void closeAll() {
        for (TeamManager m : ALL.values()) {
            m.close();
        }
        ALL.clear();
    }

    private void close() {
        for (Team t : new ArrayList<>(this.teams.values())) {
            t.disband();
        }
        this.teams.clear();
        for (BlockPos p : new ArrayList<>(this.webs.keySet())) {
            this.removeWeb(p);
        }
        this.webs.clear();
        this.later.clear();
        this.ears.close();
    }

    public Team team(UUID player) {
        return this.teams.get(player);
    }

    public Iterable<Team> teams() {
        return this.teams.values();
    }

    public boolean mayPlanPath() {
        if (this.pathsLeft <= 0 || this.pathTime >= PATH_TIME) {
            return false;
        }
        this.pathsLeft--;
        return true;
    }

    public Path findPath(Mob mob, BlockPos to, int reach) {
        long start = System.nanoTime();
        Path path = mob.getNavigation().createPath(to, reach);
        this.pathTime += System.nanoTime() - start;
        return path;
    }

    Path findPath(Mob mob, BlockPos to, int reach, int longest) {
        long start = System.nanoTime();
        Path path = mob.getNavigation().createPath(to, reach, longest);
        this.pathTime += System.nanoTime() - start;
        return path;
    }

    public void after(int ticks, Runnable what) {
        this.later.add(new Later(this.level.getGameTime() + ticks, what));
    }

    public void tick() {
        this.pathsLeft = 4 + Math.min(16, 2 * this.teams.size());
        this.pathTime = 0;
        long now = this.level.getGameTime();
        if (!this.later.isEmpty()) {
            List<Later> due = new ArrayList<>();
            this.later.removeIf(l -> l.at <= now && due.add(l));
            due.forEach(l -> l.what.run());
        }
        if (!this.webs.isEmpty() && now % 5 == 0) {
            this.webs.entrySet().removeIf(e -> e.getValue() <= now && this.level.isLoaded(e.getKey()) && this.removeWeb(e.getKey()));
        }
        this.ears.tick();
        if (this.level.getDifficulty() != Difficulty.PEACEFUL) {
            for (ServerPlayer player : this.level.players()) {
                if ((now + player.getId()) % 10 == 0 && huntable(player)) {
                    Lang.prepare(player);
                    this.scan(player);
                    Grudge.look(player);
                }
            }
        }
        for (Iterator<Team> it = this.teams.values().iterator(); it.hasNext();) {
            Team t = it.next();
            if (!t.tick()) {
                t.disband();
                it.remove();
            }
        }
    }

    public static boolean huntable(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.isRemoved() && p.canBeSeenAsEnemy();
    }

    private void scan(ServerPlayer player) {
        Team team = this.teams.get(player.getUUID());
        for (Mob mob : this.level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48, 24, 48), Mob::isAlive)) {
            Member member = Member.of(mob);
            if (member == null && mob.isPassenger() && mob.entityTags().contains(RIDING)) {
                mob.removeTag(RIDING);
                mob.stopRiding();
            }
            if (member != null || mob.isNoAi() || Instinct.target(mob) != player) {
                continue;
            }
            Role role = Role.of(mob);
            if (role == null) {
                continue;
            }
            if (team == null) {
                team = new Team(this, player);
                this.teams.put(player.getUUID(), team);
            }
            team.join(mob, role, true);
        }
    }

    public Team teamFor(ServerPlayer player) {
        return this.teams.computeIfAbsent(player.getUUID(), u -> new Team(this, player));
    }

    public void hurt(LivingEntity victim, DamageSource source, float amount) {
        Member m = Member.of(victim);
        if (m != null) {
            m.team.memberHurt(m, source, amount);
        }
        if (victim instanceof ServerPlayer p) {
            Team t = this.teams.get(p.getUUID());
            if (t != null) {
                t.playerHurt(source, amount);
            }
        }
        if (Config.on(PlayType.HEARING)) {
            this.ears.fight(victim, source);
        }
    }

    public void died(LivingEntity victim, DamageSource source) {
        if (victim instanceof Mob mob) {
            Grudge.died(mob, source);
        }
        Member m = Member.of(victim);
        if (m != null) {
            m.team.memberDied(m, source);
        }
    }

    public void blocked(ServerPlayer player, DamageSource source) {
        Team t = this.teams.get(player.getUUID());
        if (t != null) {
            t.playerBlocked(source);
        }
    }

    public void playerDied(ServerPlayer player) {
        Team t = this.teams.get(player.getUUID());
        if (t != null) {
            t.playerDied();
        }
    }

    public boolean placeWeb(BlockPos pos, int ticks) {
        if (!this.level.getBlockState(pos).isAir()) {
            return false;
        }
        this.level.setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState());
        this.webs.put(pos.immutable(), this.level.getGameTime() + ticks);
        return true;
    }

    private boolean removeWeb(BlockPos pos) {
        if (this.level.getBlockState(pos).is(Blocks.COBWEB)) {
            this.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        return true;
    }

    public int webCount() {
        return this.webs.size();
    }

    public int memberCount() {
        int n = 0;
        for (Team t : this.teams.values()) {
            n += t.members().size();
        }
        return n;
    }

    public List<Play> running() {
        List<Play> out = new ArrayList<>();
        for (Team t : this.teams.values()) {
            out.addAll(t.plays());
        }
        return out;
    }

    public static double crowd(Difficulty d) {
        double base = d == Difficulty.HARD ? 1.4 : d == Difficulty.NORMAL ? 1.0 : 0.65;
        return base * Config.intensity.crowd;
    }
}
