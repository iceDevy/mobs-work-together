package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class DoorKnock extends Play {
    private final Member knocker;
    private final List<Member> hiding;
    private final BlockPos door;
    private final Direction out;
    private final Vec3 step;
    private int there;
    private int rounds;

    private DoorKnock(Team team, Member knocker, List<Member> hiding, BlockPos door, Direction out) {
        super(PlayType.DOOR_KNOCK, team);
        this.knocker = knocker;
        this.hiding = hiding;
        this.door = door;
        this.out = out;
        this.step = Vec3.atBottomCenterOf(door.relative(out));
        this.maxAge = 900;
        this.enlist(knocker);
        hiding.forEach(this::enlist);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (team.unseenFor() < 30) {
            return null;
        }
        List<Member> crew = team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && !m.mob.isBaby() && Team.obeys(m.mob) && m.distanceTo(player) < 30);
        if (crew.size() < 2) {
            return null;
        }
        BlockPos door = null;
        Direction out = null;
        for (BlockPos p : BlockPos.betweenClosed(player.blockPosition().offset(-8, -3, -8), player.blockPosition().offset(8, 3, 8))) {
            BlockState s = team.level.getBlockState(p);
            if (!isShut(s) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                continue;
            }
            Direction facing = s.getValue(DoorBlock.FACING);
            Direction side = player.position().distanceToSqr(Vec3.atCenterOf(p.relative(facing))) > player.position().distanceToSqr(Vec3.atCenterOf(p.relative(facing.getOpposite())))
                    ? facing : facing.getOpposite();
            if (isFree(team.level, p.relative(side)) && (door == null || p.distSqr(player.blockPosition()) < door.distSqr(player.blockPosition()))) {
                door = p.immutable();
                out = side;
            }
        }
        if (door == null) {
            return null;
        }
        Member first = crew.get(0);
        Path path = team.manager.findPath(first.mob, door.relative(out), 0);
        if (path == null || !path.canReach()) {
            return null;
        }
        return new DoorKnock(team, first, new ArrayList<>(crew.subList(1, Math.min(5, crew.size()))), door, out);
    }

    private static boolean isShut(BlockState s) {
        return s.getBlock() instanceof DoorBlock && !s.getValue(DoorBlock.OPEN);
    }

    private static boolean isFree(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    private Vec3 corner(int i) {
        Direction side = i % 2 == 0 ? this.out.getClockWise() : this.out.getCounterClockWise();
        return Vec3.atBottomCenterOf(this.door.relative(this.out).relative(side, 2 + i / 2));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (!isShut(this.level.getBlockState(this.door))) {
            this.storm();
            return;
        }
        if (player.position().distanceToSqr(this.step) > 15 * 15) {
            if (this.rounds > 0) {
                this.beatenBy(player);
            }
            this.end();
            return;
        }
        for (int i = 0; i < this.hiding.size(); i++) {
            this.hiding.get(i).walk(this.corner(i), 1.0, 0.8);
        }
        if (this.there == 0) {
            if (this.knocker.walk(this.step, 1.0, 0.7)) {
                this.there = 1;
            } else if (this.age > 260) {
                this.end();
            }
            return;
        }
        this.there++;
        int t = this.there % 130;
        if (t == 12) {
            if (this.rounds == 3) {
                this.beatenBy(player);
                this.end();
                return;
            }
            this.rounds++;
            for (int i = 0; i < 3; i++) {
                this.team.manager.after(1 + i * 7, () -> {
                    if (!this.isOver()) {
                        this.level.playSound(null, this.step.x, this.step.y + 1, this.step.z, Compat.sound("entity.zombie.attack_wooden_door"), SoundSource.HOSTILE, 0.9F, 1.5F);
                        Compat.swing(this.knocker.mob);
                    }
                });
            }
            this.nowVisible();
        }
        if (t > 40 && t < 105) {
            this.knocker.walk(this.corner(1).add(this.out.getStepX(), 0, this.out.getStepZ()), 0.9, 0.8);
        } else {
            this.knocker.walk(this.step, 0.9, 0.7);
            this.knocker.mob.getLookControl().setLookAt(this.door.getX() + 0.5, this.door.getY() + 1.4, this.door.getZ() + 0.5, 30, 30);
        }
    }

    private void storm() {
        if (this.rounds > 0) {
            Voice.call(this.knocker.mob);
            this.team.storm(this.step);
            this.team.rush(80);
            for (Member m : new ArrayList<>(this.cast)) {
                m.mob.setTarget(this.player());
            }
        }
        this.end();
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.hiding.remove(m);
        if (killer != null && this.rounds > 0) {
            this.beatenBy(killer);
        }
        if (m == this.knocker || this.hiding.isEmpty()) {
            this.end();
        }
    }
}
