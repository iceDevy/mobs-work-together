package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DeadLadder extends Play {
    private static final double SHOULDERS = Compat.SHOULDERS;
    private static final double REACH = 1.95 + SHOULDERS - 0.1;

    record Site(Vec3 base, Vec3 top, double height, int zombies) {}

    private final Site site;
    private final List<Member> stack = new ArrayList<>();
    private int nextStep = 6;
    private int ready;
    private int climbed;
    private Member climber;
    private int climbing;
    private int hitCooldown;
    private int lastReach;
    private boolean announced;

    private DeadLadder(Team team, Site site, List<Member> zombies) {
        super(PlayType.DEAD_LADDER, team);
        this.site = site;
        this.maxAge = 360;
        zombies.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (team.unseenFor() > 160 || team.blockedFor() < 30) {
            return null;
        }
        List<Member> zombies = team.free(m -> Role.isShoulders(m.mob) && Team.obeys(m.mob) && m.mob.onGround() && !m.mob.isInWater()
                && m.distanceTo(team.player) < 26);
        if (zombies.size() < 2) {
            return null;
        }
        if (flatSqr(team.targetPos(), team.player.position()) > 5 * 5) {
            return null;
        }
        Site site = findSite(team.level, zombies.get(0).mob, team.player);
        if (site == null || site.zombies > zombies.size()) {
            return null;
        }
        zombies.sort(Comparator.comparingDouble(m -> m.mob.position().distanceToSqr(site.base)));
        return new DeadLadder(team, site, new ArrayList<>(zombies.subList(0, Math.min(zombies.size(), site.zombies + 2))));
    }

    static Site findSite(ServerLevel level, Mob mob, ServerPlayer player) {
        Path path = TeamManager.of(level).findPath(mob, player.blockPosition(), 0);
        if (path == null || path.canReach() || path.getEndNode() == null) {
            return null;
        }
        BlockPos end = path.getEndNode().asBlockPos();
        double floor = floorAt(level, end);
        if (Double.isNaN(floor)) {
            return null;
        }
        Vec3 base = new Vec3(end.getX() + 0.5, floor, end.getZ() + 0.5);
        if (flatSqr(base, player.position()) > 18 * 18) {
            return null;
        }
        Vec3 way = flatDirection(base, player.position());
        List<BlockPos> around = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    around.add(end.offset(x, 0, z));
                }
            }
        }
        around.sort(Comparator.comparingDouble(p -> -(way.x * (p.getX() - end.getX()) + way.z * (p.getZ() - end.getZ())) / Math.sqrt(p.distSqr(end))));
        int most = Config.ladderHeight;
        for (BlockPos p : around.subList(0, 5)) {
            double x = p.getX() + 0.5;
            double z = p.getZ() + 0.5;
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            if (dx * dx + dz * dz < 1.1 * 1.1 && player.getY() - floor > 1.9) {
                double height = player.getY() - floor;
                int n = 2 + (int) Math.max(0, Math.ceil((height - REACH) / SHOULDERS));
                return height <= most + 0.2 && hasRoom(level, base, n) ? new Site(base, null, height, n) : null;
            }
            double top = wallTop(level, p, floor, most);
            if (Double.isNaN(top) || !leadsToPlayer(level, new Vec3(x, top, z), player, mob)) {
                continue;
            }
            double height = top - floor;
            int n = 2 + (int) Math.max(0, Math.ceil((height - REACH) / SHOULDERS));
            if (hasRoom(level, base, n)) {
                return new Site(base, new Vec3(x, top, z), height, n);
            }
        }
        return null;
    }

    private static double floorAt(ServerLevel level, BlockPos pos) {
        VoxelShape here = level.getBlockState(pos).getCollisionShape(level, pos);
        if (!here.isEmpty()) {
            return pos.getY() + here.max(Direction.Axis.Y);
        }
        VoxelShape below = level.getBlockState(pos.below()).getCollisionShape(level, pos.below());
        return below.isEmpty() ? Double.NaN : pos.getY() - 1 + below.max(Direction.Axis.Y);
    }

    private static double wallTop(ServerLevel level, BlockPos column, double floor, int most) {
        for (int y = (int) Math.floor(floor) + 1; y <= floor + most + 1; y++) {
            BlockPos p = new BlockPos(column.getX(), y, column.getZ());
            double top = floorAt(level, p);
            if (Double.isNaN(top) || top - floor < 1.3 || top - floor > most + 0.01) {
                continue;
            }
            if (level.noCollision(new AABB(column.getX() + 0.2, top + 0.01, column.getZ() + 0.2, column.getX() + 0.8, top + 1.9, column.getZ() + 0.8))) {
                return top;
            }
        }
        return Double.NaN;
    }

    private static boolean leadsToPlayer(ServerLevel level, Vec3 top, ServerPlayer player, Mob mob) {
        return player.getY() < top.y + 1.3
                && level.clip(new ClipContext(top.add(0, 1.6, 0), player.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
    }

    private static boolean hasRoom(ServerLevel level, Vec3 base, int zombies) {
        return level.noCollision(new AABB(base.x - 0.3, base.y + 0.02, base.z - 0.3, base.x + 0.3, base.y + 1.95 + SHOULDERS * (zombies - 1), base.z + 0.3));
    }

    @Override
    protected void tick() {
        if (this.climber != null) {
            this.climb();
            return;
        }
        ServerPlayer player = this.player();
        boolean moved = this.site.top == null
                ? flatSqr(player.position(), this.site.base) > 2.6 * 2.6 || Math.abs(player.getY() - this.site.base.y - this.site.height) > 1.2
                : player.position().distanceToSqr(this.site.base) > 22 * 22;
        if (moved || this.stack.isEmpty() && this.age > 130) {
            this.end();
            return;
        }
        if (this.stack.isEmpty()) {
            for (Member m : this.cast) {
                if (m.walk(this.site.base, 1.15, 0.45)) {
                    this.stack.add(m);
                    break;
                }
            }
        } else {
            this.holdBottom();
        }
        this.waitInLine();
        if (this.stack.size() >= this.site.zombies) {
            if (++this.ready > (this.climbed > 0 ? 10 : 20)) {
                if (this.site.top == null) {
                    this.reachUp();
                } else {
                    this.sendUp();
                }
            }
        } else if (--this.nextStep <= 0) {
            this.addOne();
        }
    }

    private void holdBottom() {
        Member bottom = this.stack.get(0);
        if (flatSqr(bottom.mob.position(), this.site.base) > 0.2 * 0.2) {
            bottom.stopWalking();
            bottom.mob.getMoveControl().setWantedPosition(this.site.base.x, this.site.base.y, this.site.base.z, 0.7);
        } else {
            bottom.stopWalking();
        }
        bottom.lookAt(this.player());
    }

    private void waitInLine() {
        for (Member m : this.cast) {
            if (!this.stack.contains(m) && !this.stack.isEmpty()) {
                m.walk(this.site.base, 1.15, 1.7);
                m.lookAt(this.player());
            }
        }
        if (!this.stack.isEmpty() && this.cast.size() < this.site.zombies) {
            this.end();
        }
    }

    @Override
    public String toString() {
        return "stack " + this.stack.size() + "/" + this.site.zombies + " cast " + this.cast.size() + " age " + this.age + " climbed " + this.climbed + " climber " + (this.climber != null) + " site " + this.site;
    }

    private void addOne() {
        if (this.stack.isEmpty()) {
            return;
        }
        for (Member m : this.cast) {
            if (!this.stack.contains(m) && m.mob.onGround() && flatSqr(m.mob.position(), this.site.base) < 2.5 * 2.5) {
                if (!this.announced) {
                    this.announced = true;
                    Voice.call(m.mob);
                    this.nowVisible();
                }
                this.mount(m.mob, this.stack.get(this.stack.size() - 1).mob);
                this.stack.add(m);
                this.sound(m.mob, Compat.sound("block.ladder.step"), 1, 0.8F);
                this.ready = 0;
                break;
            }
        }
        this.nextStep = 11;
        if (this.stack.size() == 1 && this.age > 160) {
            this.end();
        }
    }

    private void reachUp() {
        Member top = this.stack.get(this.stack.size() - 1);
        top.lookAt(this.player());
        if (this.hitCooldown-- <= 0 && Compat.reaches(top.mob, this.player())) {
            this.hitCooldown = 20;
            Compat.swing(top.mob);
            Compat.hit(this.level, top.mob, this.player());
            this.lastReach = this.age;
        } else if (this.age - Math.max(this.lastReach, this.age - this.ready) > 90) {
            this.end();
        }
    }

    private void sendUp() {
        this.climber = this.stack.remove(this.stack.size() - 1);
        this.climbing = 0;
        this.ready = 0;
        dismount(this.climber.mob);
        double lift = this.site.top.y + 0.35 - this.climber.mob.getY();
        push(this.climber.mob, new Vec3(0, Math.max(0.42, Math.min(1.1, Math.sqrt(2 * 0.085 * Math.max(0.3, lift)) + 0.04)), 0));
        this.sound(this.climber.mob, Compat.sound("block.ladder.step"), 1, 1.1F);
        Compat.swing(this.stack.get(this.stack.size() - 1).mob);
    }

    private void climb() {
        Mob mob = this.climber.mob;
        this.climbing++;
        Vec3 to = this.site.top;
        if (mob.getY() > to.y - 0.08) {
            Vec3 way = flatDirection(mob.position(), to);
            double left = Math.sqrt(flatSqr(mob.position(), to));
            Vec3 v = mob.getDeltaMovement();
            push(mob, new Vec3(way.x * Math.min(0.24, left), v.y, way.z * Math.min(0.24, left)));
            mob.resetFallDistance();
            if (left < 0.35 || mob.verticalCollisionBelow && this.climbing > 4) {
                this.climbed++;
                if (this.climbed == 1) {
                    Voice.call(mob);
                }
                this.release(this.climber);
                this.climber = null;
                if (this.climbed >= 4 || this.cast.size() < this.site.zombies) {
                    this.end();
                }
                return;
            }
        }
        if (this.climbing > 24) {
            Member m = this.climber;
            this.climber = null;
            if (m.play == this && this.climbed == 0 && this.age > 240) {
                this.end();
            }
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null) {
            this.topple(this.stack.indexOf(m), by);
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (m == this.climber) {
            this.climber = null;
        }
        int i = this.stack.indexOf(m);
        if (i >= 0) {
            this.topple(i, killer);
            this.stack.remove(m);
        }
        if (!this.isOver() && this.cast.size() < 2) {
            this.end();
        }
    }

    private void topple(int hit, ServerPlayer by) {
        if (hit < 0 || this.stack.size() < 2) {
            return;
        }
        Mob highest = this.stack.get(this.stack.size() - 1).mob;
        for (int i = this.stack.size() - 1; i > hit; i--) {
            Mob mob = this.stack.remove(i).mob;
            dismount(mob);
            double a = this.random().nextDouble() * Math.PI * 2;
            push(mob, new Vec3(Math.cos(a) * 0.28, 0.22, Math.sin(a) * 0.28));
        }
        if (hit == 0) {
            Voice.call(highest);
            if (by != null) {
                this.beatenBy(by);
            }
            this.end();
        } else {
            Mob mob = this.stack.remove(hit).mob;
            dismount(mob);
            this.ready = 0;
            this.nextStep = 25;
        }
    }

    @Override
    protected void cleanUp() {
        for (int i = this.stack.size() - 1; i > 0; i--) {
            dismount(this.stack.get(i).mob);
        }
        this.stack.clear();
    }
}
