package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class Breach extends Play {
    private static final TagKey<Block> OPENABLE = TagKey.create(Registries.BLOCK, MobsWorkTogether.id("breach_can_open"));

    private final Member bomb;
    private final BlockPos outside;
    private final Vec3 spot;
    private int waiting = -1;
    private boolean lit;

    private Breach(Team team, Member bomb, BlockPos outside) {
        super(PlayType.BREACH, team);
        this.bomb = bomb;
        this.outside = outside;
        this.spot = Vec3.atBottomCenterOf(outside);
        this.maxAge = 320;
        this.enlist(bomb);
    }

    static Play plan(Team team) {
        if (team.unseenFor() < 50 || !Compat.mobsMayBreakBlocks(team.level) || flatSqr(team.targetPos(), team.player.position()) > 6 * 6) {
            return null;
        }
        List<Member> bombs = team.free(m -> m.mob instanceof Creeper c && !Team.isLit(c) && Team.obeys(c) && m.distanceTo(team.player) < 26);
        if (bombs.isEmpty() || team.size() < 2) {
            return null;
        }
        List<BlockPos> spots = weakSpots(team.level, team.player.blockPosition());
        Member bomb = bombs.get(0);
        spots.sort(Comparator.comparingDouble(p -> p.distToCenterSqr(bomb.mob.position())));
        for (BlockPos p : spots.subList(0, Math.min(3, spots.size()))) {
            Path path = team.manager.findPath(bomb.mob, p, 0);
            if (path != null && path.canReach()) {
                return new Breach(team, bomb, p);
            }
        }
        return null;
    }

    static List<BlockPos> weakSpots(ServerLevel level, BlockPos player) {
        Set<BlockPos> inside = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        inside.add(player);
        open.add(player);
        Set<BlockPos> walls = new HashSet<>();
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (inside.contains(n) || walls.contains(n)) {
                    continue;
                }
                BlockState s = level.getBlockState(n);
                if (Homes.isPartOfOne(s)) {
                    return new ArrayList<>();
                }
                if (s.getCollisionShape(level, n).isEmpty()) {
                    if (inside.size() >= 40) {
                        return new ArrayList<>();
                    }
                    inside.add(n);
                    open.add(n);
                } else {
                    walls.add(n);
                }
            }
        }
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos in : inside) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos wall = in.relative(d);
                if (!walls.contains(wall) || !canOpen(level, wall)) {
                    continue;
                }
                BlockPos out = wall.relative(d);
                if (!inside.contains(out) && !isFree(level, out) && canOpen(level, out)) {
                    out = out.relative(d);
                }
                if (!inside.contains(out) && isFree(level, out) && isFree(level, out.above()) && !level.getBlockState(out.below()).getCollisionShape(level, out.below()).isEmpty()
                        && !spots.contains(out) && !Homes.near(level, out)) {
                    spots.add(out);
                }
            }
        }
        return spots;
    }

    private static boolean canOpen(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.is(OPENABLE) || !Config.spareHomes && s.getBlock().getExplosionResistance() < 7 && !s.hasBlockEntity();
    }

    private static boolean isFree(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    @Override
    public String toString() {
        return "outside " + this.outside + " creeper " + this.bomb.mob.position() + " waiting " + this.waiting + " lit " + this.lit + " age " + this.age + " failed " + this.bomb.failedPaths() + " nav done " + this.bomb.mob.getNavigation().isDone();
    }

    @Override
    protected void tick() {
        Creeper creeper = (Creeper) this.bomb.mob;
        ServerPlayer player = this.player();
        if (player.position().distanceToSqr(this.spot) > 9 * 9 || !this.lit && this.team.isVisible()) {
            creeper.setSwellDir(-1);
            this.end();
            return;
        }
        if (this.age == 1) {
            Member boss = this.team.byDistance(m -> m != this.bomb).stream().findFirst().orElse(this.bomb);
            Voice.call(boss.mob);
            for (int i = 0; i < 3; i++) {
                this.team.manager.after(1 + i * 9, () -> {
                    if (!this.isOver()) {
                        this.level.playSound(null, this.spot.x, this.spot.y + 1, this.spot.z, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.6F, 0.6F);
                    }
                });
            }
            this.nowVisible();
        }
        if (this.age % 10 == 0) {
            for (Member m : this.team.free(m -> m != this.bomb && Team.obeys(m.mob) && m.mob.position().distanceToSqr(this.spot) < 7 * 7)) {
                Vec3 away = flatDirection(this.spot, m.mob.position());
                m.order(this.spot.add(away.scale(8)), 1.2, 1.4, 24);
            }
        }
        if (this.waiting < 0) {
            if (this.bomb.walk(this.spot, 1.1, 0.7)) {
                this.waiting = 0;
            } else if (this.age > 200) {
                this.end();
            }
            return;
        }
        this.bomb.stopWalking();
        this.bomb.mob.getLookControl().setLookAt(player.getX(), this.spot.y + 1, player.getZ(), 30, 30);
        if (++this.waiting > 24) {
            this.lit = true;
            creeper.setSwellDir(1);
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null) {
            this.beatenBy(killer);
        } else if (this.lit) {
            Team t = this.team;
            t.manager.after(8, () -> t.free(f -> f.mob.position().distanceToSqr(this.spot) < 14 * 14).stream().findFirst().ifPresent(f -> {
                Voice.call(f.mob);
                Compat.swing(f.mob);
            }));
            t.storm(this.spot);
        }
        this.end();
    }
}
