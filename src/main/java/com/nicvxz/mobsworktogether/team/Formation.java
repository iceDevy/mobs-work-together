package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Formation {
    private static final double CLOSE = 2.7;
    private static final double FAR = 18;
    private static final double GOOD_ENOUGH = Math.toRadians(28);
    private static final double STEP = Math.toRadians(50);
    private static final double RING = 4.6;
    private static final double LANE = Math.toRadians(26);

    private final Team team;
    private double turn;
    private long pincerSince = -1;
    private Vec3 surroundedIn = Vec3.ZERO;
    private Member bomb;
    private long bombUntil;

    Formation(Team team) {
        this.team = team;
    }

    void update() {
        this.scatter();
        this.checkEscape();
        ServerPlayer player = this.team.player;
        if (!this.team.isVisible()) {
            return;
        }
        long now = this.team.now();
        List<Member> fighters = this.team.free(m -> m.role == Role.FRONT && Team.obeys(m.mob) && m.mob.getTarget() == player && now >= m.fleesUntil
                && Math.abs(m.mob.getY() - player.getY()) < 5 && m.mob.distanceToSqr(player) < FAR * FAR);
        List<Member> archers = this.team.free(m -> m.role == Role.ARCHER && m.mob.getTarget() == player);
        this.archers(archers, !fighters.isEmpty());
        boolean turns = this.takeTurns();
        this.bombers(fighters.size(), turns);
        if (this.team.isPenned()) {
            for (Member m : fighters) {
                m.clearOrder();
                m.attacker = true;
            }
            return;
        }
        this.chooseAttackers(fighters);
        if (this.team.isRushing()) {
            fighters.forEach(Member::clearOrder);
        } else if (Config.on(PlayType.PINCER)) {
            this.spread(fighters, archers);
        }
    }

    private void chooseAttackers(List<Member> fighters) {
        Difficulty d = this.team.level.getDifficulty();
        int places = d == Difficulty.HARD ? 5 : d == Difficulty.NORMAL ? 3 : 2;
        if (Config.intensity == Config.Intensity.BRUTAL) {
            places += 2;
        }
        long now = this.team.now();
        if (fighters.size() <= places || this.team.isRushing()) {
            for (Member m : fighters) {
                m.attacker = true;
            }
            return;
        }
        List<Member> order = new ArrayList<>(fighters);
        order.sort(Comparator.comparingDouble(m -> {
            double score = m.distanceTo(this.team.player);
            score -= m.attacker ? 1.5 : 0;
            if (Config.on(PlayType.TAG_TEAM)) {
                score += now - m.hurtAt < 50 ? 5 : 0;
                score += m.mob.getHealth() < m.mob.getMaxHealth() * 0.4F ? 6 : 0;
            }
            return score;
        }));
        Member out = null;
        Member in = null;
        for (int i = 0; i < order.size(); i++) {
            Member m = order.get(i);
            boolean attacks = i < places;
            if (m.attacker && !attacks && now - m.hurtAt < 50) {
                out = m;
            } else if (!m.attacker && attacks) {
                in = m;
                m.clearOrder();
            }
            m.attacker = attacks;
        }
        if (out != null && in != null) {
            Compat.swing(out.mob);
            Playbook.seen(this.team.player, PlayType.TAG_TEAM);
        }
    }

    private void spread(List<Member> fighters, List<Member> archers) {
        ServerPlayer player = this.team.player;
        int n = fighters.size();
        if (n < 2) {
            fighters.forEach(Member::clearOrder);
            this.pincerSince = -1;
            return;
        }
        List<Member> circle = new ArrayList<>(fighters);
        circle.sort(Comparator.comparingDouble(m -> angle(player, m.mob)));
        double[] angles = new double[n];
        int first = 0;
        double widest = 0;
        for (int i = 0; i < n; i++) {
            double before = angle(player, circle.get((i + n - 1) % n).mob);
            double gap = angle(player, circle.get(i).mob) - before + (i == 0 ? Math.PI * 2 : 0);
            if (gap > widest) {
                widest = gap;
                first = i;
            }
        }
        for (int i = 0; i < n; i++) {
            Member m = circle.get((first + i) % n);
            angles[i] = angle(player, m.mob) + (first + i >= n ? Math.PI * 2 : 0);
        }
        double apart = n == 2 ? Math.toRadians(105) : n == 3 ? Math.toRadians(112) : Math.PI * 2 / n;
        double middle = 0;
        for (int i = 0; i < n; i++) {
            middle += (angles[i] - i * apart) / n;
        }
        this.turn += Math.toRadians(50);
        for (int i = 0; i < n; i++) {
            Member m = circle.get((first + i) % n);
            double wanted = middle + i * apart;
            boolean inTheWay = false;
            for (Member archer : archers) {
                if (archer.distanceTo(player) > 22 || archer.distanceTo(player) < m.distanceTo(player)) {
                    continue;
                }
                double line = angle(player, archer.mob);
                double off = turn(line, wanted);
                if (Math.abs(off) < LANE) {
                    wanted += (off < 0 ? -1 : 1) * (LANE - Math.abs(off));
                }
                inTheWay |= Math.abs(turn(line, angles[i])) < LANE * 0.6;
            }
            this.place(m, angles[i], wanted, player, inTheWay);
        }
        this.notePincer(fighters, widest);
    }

    private void place(Member m, double angle, double wanted, ServerPlayer player, boolean inTheWay) {
        double distance = Math.sqrt(m.mob.distanceToSqr(player));
        double off = wanted - angle;
        if (m.failedPaths() >= 3) {
            m.clearOrder();
            if (m.team.level.getRandom().nextInt(6) == 0) {
                m.walker.failedPaths = 0;
            }
            return;
        }
        Vec3 centre = player.position().add(Compat.movement(player).multiply(12, 0, 12));
        boolean far = Math.abs(off) > (inTheWay ? GOOD_ENOUGH / 4 : GOOD_ENOUGH);
        if (!m.attacker) {
            boolean feint = !far && m.team.level.getRandom().nextInt(9) == 0;
            double radius = feint ? 2.9 : RING;
            double sway = this.turn + m.mob.getId() * 1.7;
            double a = far ? angle + Math.max(-STEP, Math.min(STEP, off)) : wanted + Math.sin(sway) * 0.38;
            m.order(spot(centre, a, radius + (feint ? 0 : Math.cos(sway * 0.7) * 0.6)), far || distance > 8 ? 1.25 : feint ? 1.2 : 0.95, 0.5, 24);
            return;
        }
        if (!far || distance < CLOSE && Math.abs(off) < STEP && !inTheWay) {
            m.clearOrder();
            return;
        }
        double next = angle + Math.max(-STEP, Math.min(STEP, off));
        m.order(spot(centre, next, Math.max(3.4, Math.min(9, distance * 0.85))), 1.25, 1.2, 14);
    }

    private void notePincer(List<Member> fighters, double widest) {
        int near = 0;
        for (Member m : fighters) {
            near += m.distanceTo(this.team.player) < 6.5 ? 1 : 0;
        }
        long now = this.team.now();
        if (near >= 3 && widest < Math.toRadians(175)) {
            if (this.pincerSince < 0) {
                this.pincerSince = now;
            } else if (now - this.pincerSince > 15) {
                Playbook.seen(this.team.player, PlayType.PINCER);
                this.team.surroundedAt = now;
                this.surroundedIn = this.team.player.position();
            }
        } else {
            this.pincerSince = -1;
        }
    }

    private void checkEscape() {
        long since = this.team.now() - this.team.surroundedAt;
        if (since < 12 || since > 160) {
            return;
        }
        ServerPlayer player = this.team.player;
        List<Member> near = this.team.byDistance(m -> m.role == Role.FRONT && Team.obeys(m.mob) && m.distanceTo(player) < 20);
        boolean ranAway = player.position().distanceToSqr(this.surroundedIn) > 5 * 5;
        if (near.isEmpty() || near.get(0).distanceTo(player) > 5.5 || !this.team.isVisible() || ranAway && widestGap(player, near) > Math.toRadians(200)) {
            this.team.surroundedAt = -1000;
            Playbook.beaten(player, PlayType.PINCER);
        }
    }

    private static double widestGap(ServerPlayer player, List<Member> around) {
        double[] a = around.stream().mapToDouble(m -> angle(player, m.mob)).sorted().toArray();
        double widest = a[0] + Math.PI * 2 - a[a.length - 1];
        for (int i = 1; i < a.length; i++) {
            widest = Math.max(widest, a[i] - a[i - 1]);
        }
        return widest;
    }

    private void archers(List<Member> archers, boolean covered) {
        ServerPlayer player = this.team.player;
        long now = this.team.now();
        for (Member m : archers) {
            if (m.hasOrders() || m.mob.isUsingItem() && m.blockedShots == 0 || !Team.obeys(m.mob)) {
                continue;
            }
            double distance = m.distanceTo(player);
            if (m.blockedShots > 0) {
                m.blockedShots = 0;
                Vec3 spot = clearSpot(m, distance);
                if (spot != null) {
                    m.order(spot, 1.25, 1.0, 26);
                }
            } else if (covered && distance < 6.5 && now >= m.nextStepBack) {
                Vec3 away = m.mob.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(6);
                m.order(m.mob.position().add(away), 1.25, 1.2, 34);
                m.nextStepBack = now + 90;
            }
        }
    }

    public static Vec3 clearSpot(Member m, double distance) {
        ServerPlayer player = m.team.player;
        double a = angle(player, m.mob);
        double r = Math.max(7, Math.min(12, distance));
        int side = m.team.level.getRandom().nextBoolean() ? 1 : -1;
        for (int degrees : new int[] {25, -25, 45, -45, 70, -70}) {
            Vec3 spot = spot(player.position(), a + Math.toRadians(degrees * side), r);
            if (!friendInTheWay(m.mob, spot.add(0, m.mob.getEyeHeight(), 0), player, 0.45)) {
                return spot;
            }
        }
        return null;
    }

    public static boolean friendInTheWay(Mob shooter, Vec3 from, LivingEntity target, double margin) {
        Vec3 to = target.getEyePosition().subtract(0, 0.3, 0);
        return !shooter.level().getEntitiesOfClass(Mob.class, new AABB(from, to).inflate(1.2),
                f -> f != shooter && f != target && f.isAlive() && Member.of(f) != null && f.getVehicle() != shooter && shooter.getVehicle() != f
                        && f.getBoundingBox().inflate(margin).clip(from, to).isPresent()).isEmpty();
    }

    public static boolean holdsFire(Mob shooter, LivingEntity target) {
        Member m = Member.of(shooter);
        if (m == null || target != m.team.player || !Config.on(PlayType.OPEN_LANE)) {
            return false;
        }
        if (!friendInTheWay(shooter, shooter.getEyePosition(), target, 0.42) || ++m.shotsHeld > 3) {
            m.shotsHeld = 0;
            return false;
        }
        m.blockedShots++;
        Playbook.seen(m.team.player, PlayType.OPEN_LANE);
        return true;
    }

    private boolean takeTurns() {
        List<Member> all = Config.on(PlayType.ONE_BY_ONE) && !this.team.isPenned() ? this.team.byDistance(m -> m.mob instanceof Creeper && Team.obeys(m.mob)) : List.of();
        if (all.size() < 2) {
            this.bomb = null;
            return false;
        }
        ServerPlayer player = this.team.player;
        long now = this.team.now();
        Member old = this.bomb;
        if (old == null || !all.contains(old) || now >= this.bombUntil && !Team.isLit(old.mob)) {
            if (old != null) {
                old.passUntil = now + 200;
            }
            this.bomb = all.stream().filter(m -> m.play != null || Team.isLit(m.mob)).findFirst()
                    .orElseGet(() -> all.stream().filter(m -> now >= m.passUntil).findFirst().orElse(all.get(0)));
            this.bombUntil = now + 320;
        } else if (!Team.isLit(old.mob) && old.play == null && old.distanceTo(player) > 6 && all.get(0) != old && all.get(0).distanceTo(player) < 4) {
            this.bomb = all.get(0);
            this.bombUntil = now + 320;
        }
        double base = angle(player, this.bomb.mob);
        boolean[] taken = new boolean[6];
        boolean held = false;
        for (Member m : this.team.free(m -> m != this.bomb && m.mob instanceof Creeper && !Team.isLit(m.mob) && Team.obeys(m.mob))) {
            double distance = m.distanceTo(player);
            if (distance > 17 || now < m.fleesUntil) {
                continue;
            }
            int best = -1;
            double least = 9;
            for (int i = 0; i < taken.length; i++) {
                double off = Math.abs(turn(angle(player, m.mob), base + Math.toRadians(51.4) * (i + 1)));
                if (!taken[i] && off < least) {
                    least = off;
                    best = i;
                }
            }
            if (best < 0) {
                break;
            }
            taken[best] = true;
            held = true;
            m.waitsUntil = 0;
            m.order(spot(player.position(), base + Math.toRadians(51.4) * (best + 1), 11), distance < 8 ? 1.35 : 1, 1, 16);
        }
        if (held && this.bomb.distanceTo(player) < 14) {
            Playbook.seen(player, PlayType.ONE_BY_ONE);
        }
        return true;
    }

    private void bombers(int fighters, boolean turns) {
        if (!Config.on(PlayType.BOMB_ESCORT) || this.team.isPenned()) {
            return;
        }
        ServerPlayer player = this.team.player;
        long now = this.team.now();
        for (Member m : this.team.free(m -> m.mob instanceof Creeper && !Team.isLit(m.mob) && Team.obeys(m.mob) && (!turns || m == this.bomb))) {
            double distance = m.distanceTo(player);
            if (distance > 16 || distance < 5 || fighters < 2) {
                continue;
            }
            if (m.waitsUntil == 0) {
                m.waitsUntil = now + 220;
            }
            if (now < m.waitsUntil) {
                double sway = Math.sin(this.turn * 0.4 + m.mob.getId()) * 0.3;
                m.order(spot(player.position(), angle(player, m.mob) + sway * 0.4, 10.5), distance < 8 ? 1.2 : 0.85, 0.8, 16);
            }
        }
    }

    void scatter() {
        if (Config.on(PlayType.ONE_BY_ONE)) {
            for (Member c : this.team.byDistance(m -> m.mob instanceof Creeper && Team.isLit(m.mob))) {
                double wide = Fuse.blast((Creeper) c.mob) + 1;
                for (Member m : this.team.free(m -> m != c && m.mob instanceof Creeper && !Team.isLit(m.mob) && m.mob.distanceToSqr(c.mob) < wide * wide)) {
                    Fuse.sendAway(m, (Creeper) c.mob);
                }
            }
        }
        if (!Config.on(PlayType.SCATTER)) {
            return;
        }
        for (Member c : this.team.byDistance(m -> m.mob instanceof Creeper && Team.isLit(m.mob))) {
            boolean said = false;
            for (Member m : this.team.free(m -> m != c && m.mob.distanceToSqr(c.mob) < 30 && m.mob.onGround() && !(m.mob instanceof Creeper))) {
                if (this.team.now() < m.fleesUntil) {
                    continue;
                }
                Vec3 away = m.mob.position().subtract(c.mob.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
                m.fleesUntil = this.team.now() + 30;
                m.order(c.mob.position().add(away.scale(8)), 1.5, 1, 30);
                if (!said) {
                    said = true;
                    Voice.mutter(m.mob);
                    Playbook.seen(this.team.player, PlayType.SCATTER);
                }
            }
        }
    }

    private static double turn(double from, double to) {
        return Math.atan2(Math.sin(to - from), Math.cos(to - from));
    }

    static double angle(LivingEntity centre, LivingEntity e) {
        return Math.atan2(e.getZ() - centre.getZ(), e.getX() - centre.getX());
    }

    static Vec3 spot(Vec3 centre, double angle, double radius) {
        return new Vec3(centre.x + Math.cos(angle) * radius, centre.y, centre.z + Math.sin(angle) * radius);
    }
}
