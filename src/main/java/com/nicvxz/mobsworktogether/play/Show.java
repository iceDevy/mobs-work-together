package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.team.Habits;
import com.nicvxz.mobsworktogether.team.Instinct;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.wild.Wild;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class Show {
    private static final String CAST = "mwt_show";
    private static final List<PlayType> ANYWHERE = List.of(PlayType.FLAG_SQUAD, PlayType.BABY_TOSS, PlayType.BOMB_ESCORT, PlayType.VOLLEY, PlayType.SPIDER_CAVALRY,
            PlayType.SPECIAL_DELIVERY, PlayType.WITCH_DOCTOR, PlayType.SLIME_MERGE, PlayType.DIVE_BOMB, PlayType.CROSSFIRE,
            PlayType.PLAY_DEAD, PlayType.FEINT, PlayType.ANKLE_BREAKER, PlayType.CRISS_CROSS, PlayType.FAKE_RETREAT, PlayType.GIVE_UP, PlayType.FAKE_FUSE, PlayType.FAKE_SHOT,
            PlayType.FAKE_STEPS, PlayType.OVERHEAD, PlayType.RAM, PlayType.BODYGUARD, PlayType.FIRING_LINE, PlayType.DODGE,
            PlayType.HOG_CHARGE, PlayType.HOG_RIDER, PlayType.AIR_STRIKE, PlayType.MAGMA_WAVE, PlayType.SMOKE_SCREEN);
    private static PlayType last;

    private Show() {}

    public static boolean isCast(Mob mob) {
        return mob.entityTags().contains(CAST);
    }

    public static List<PlayType> ideas(ServerPlayer player) {
        List<PlayType> ideas = new ArrayList<>(ANYWHERE);
        Collections.shuffle(ideas);
        if (ideas.remove(last)) {
            ideas.add(last);
        }
        if (player.getVehicle() instanceof AbstractBoat boat && boat.isInWater()) {
            ideas.add(0, PlayType.BOAT_FLIP);
        } else if (isHigh(player) && isOnEdge(player)) {
            boolean ladder = last != PlayType.DEAD_LADDER;
            ideas.add(0, ladder ? PlayType.AIRLIFT : PlayType.DEAD_LADDER);
            ideas.add(0, ladder ? PlayType.DEAD_LADDER : PlayType.AIRLIFT);
        } else if (!Breach.weakSpots(Compat.level(player), player.blockPosition()).isEmpty()) {
            ideas.add(0, PlayType.BREACH);
        }
        if (player.isInWater() && !player.isPassenger()) {
            ideas.add(0, PlayType.UNDERTOW);
        }
        ideas.removeIf(t -> !Config.on(t));
        return ideas;
    }

    public static String start(ServerPlayer player, PlayType type) {
        ServerLevel level = Compat.level(player);
        if (!type.isWild() && !TeamManager.huntable(player)) {
            return "Mobs only hunt players in survival. Use /gamemode survival first.";
        }
        if (!Config.on(type)) {
            return "This play is switched off. Use /mwt play " + type.id + " on";
        }
        List<Mob> cast = new ArrayList<>();
        switch (type) {
            case PINCER, TAG_TEAM -> add(cast, player, EntityTypes.ZOMBIE, 5, 9);
            case SCATTER -> {
                add(cast, player, EntityTypes.ZOMBIE, 3, 6);
                add(cast, player, EntityTypes.CREEPER, 1, 7);
            }
            case OPEN_LANE -> {
                add(cast, player, EntityTypes.ZOMBIE, 3, 7);
                add(cast, player, EntityTypes.SKELETON, 2, 12);
            }
            case SEARCH_PARTY -> add(cast, player, EntityTypes.ZOMBIE, 4, 10);
            case HEARING -> {
                add(cast, player, EntityTypes.ZOMBIE, 4, 13);
                add(cast, player, EntityTypes.SKELETON, 1, 15);
                for (Mob m : cast) {
                    m.snapTo(m.getX(), m.getY(), m.getZ(), player.getYRot() + (m.getRandom().nextFloat() - 0.5F) * 80, 0);
                    m.setYHeadRot(m.getYRot());
                    m.setYBodyRot(m.getYRot());
                }
                TeamManager.of(level).ears.demo(player, cast);
                return null;
            }
            case LEARNING -> {
                return "Just keep playing. /mwt learned shows what the mobs know about you.";
            }
            case DODGE -> {
                add(cast, player, EntityTypes.ZOMBIE, 2, 17);
                for (int i = 0; i < 9; i++) {
                    Habits.note(player, Habits.Style.BOW, 1);
                }
            }
            case GUARD_BREAK -> add(cast, player, EntityTypes.ZOMBIE, 1, 8);
            case HIGH_GROUND -> {
                if (!HighGround.hillNear(player)) {
                    return "Find a place with a small hill or a wall nearby first.";
                }
                add(cast, player, EntityTypes.SKELETON, 1, 11);
            }
            case GRUDGE -> {
                Mob rival = add(cast, player, EntityTypes.ZOMBIE, 1, 12);
                Grudge.take(player, rival);
            }
            case PLAY_DEAD -> {
                add(cast, player, EntityTypes.ZOMBIE, 1, 6).setHealth(8);
            }
            case FEINT, ANKLE_BREAKER, FAKE_STEPS -> add(cast, player, EntityTypes.ZOMBIE, 1, 8);
            case CRISS_CROSS -> add(cast, player, EntityTypes.ZOMBIE, 2, 9);
            case FAKE_RETREAT -> {
                add(cast, player, EntityTypes.ZOMBIE, 1, 4.5);
                add(cast, player, EntityTypes.ZOMBIE, 2, 9);
            }
            case GIVE_UP -> add(cast, player, EntityTypes.ZOMBIE, 2, 9);
            case FAKE_FUSE -> add(cast, player, EntityTypes.CREEPER, 1, 9);
            case FAKE_SHOT -> add(cast, player, EntityTypes.SKELETON, 1, 10);
            case OVERHEAD -> add(cast, player, EntityTypes.SPIDER, 1, 7);
            case PEEKABOO -> {
                add(cast, player, EntityTypes.ZOMBIE, 1, 8);
                Team now = TeamManager.of(level).teamFor(player);
                if (Peekaboo.hidingPlace(now, cast.get(0)) == null && Peekaboo.hidingPlace(now, cast.get(0)) == null) {
                    cast.get(0).discard();
                    return "Go somewhere with trees, walls or corners first.";
                }
            }
            case DOOR_KNOCK -> {
                if (level.canSeeSky(player.blockPosition().above())) {
                    return "Go into a room with a roof and shut the door first.";
                }
                add(cast, player, EntityTypes.ZOMBIE, 3, 11);
            }
            case UNDERTOW -> {
                if (!player.isInWater()) {
                    return "Swim in deep water first.";
                }
                add(cast, player, EntityTypes.DROWNED, 1, 7);
            }
            case RAM -> add(cast, player, EntityTypes.RAVAGER, 1, 14);
            case BODYGUARD -> {
                add(cast, player, EntityTypes.EVOKER, 1, 15);
                add(cast, player, EntityTypes.VINDICATOR, 2, 12);
            }
            case FIRING_LINE -> add(cast, player, EntityTypes.PILLAGER, 5, 12);
            case HUDDLE -> {
                add(cast, player, EntityTypes.SHEEP, 7, 8);
                add(cast, player, EntityTypes.SHEEP, 2, 6);
                List<Animal> herd = new ArrayList<>();
                cast.forEach(m -> herd.add((Animal) m));
                herd.get(7).setAge(-24000);
                herd.get(8).setAge(-24000);
                Wild.of(level).gather(herd);
                com.nicvxz.mobsworktogether.team.Playbook.seen(player, PlayType.HUDDLE);
                return null;
            }
            case GUARD_DOG -> {
                Mob dog = add(cast, player, EntityTypes.WOLF, 1, 3);
                ((TamableAnimal) dog).tame(player);
                ((TamableAnimal) dog).setOrderedToSit(true);
                spawn(player, EntityTypes.HUSK, 10, Math.PI).setTarget(player);
                return null;
            }
            case CAT_GUARD -> {
                Mob cat = add(cast, player, EntityTypes.CAT, 1, 3);
                ((TamableAnimal) cat).tame(player);
                spawn(player, EntityTypes.CREEPER, 11, Math.PI).setTarget(player);
                return null;
            }
            case FLAG_SQUAD -> {
                add(cast, player, EntityTypes.ZOMBIE, 5, 12);
                add(cast, player, EntityTypes.SKELETON, 2, 15);
            }
            case DEAD_LADDER -> {
                if (!isHigh(player)) {
                    return "Stand on a pillar or a wall 3 to " + Config.ladderHeight + " blocks high first.";
                }
                add(cast, player, EntityTypes.ZOMBIE, 5, 7);
            }
            case BABY_TOSS -> {
                add(cast, player, EntityTypes.ZOMBIE, 1, 9);
                Mob baby = add(cast, player, EntityTypes.ZOMBIE, 1, 11);
                ((Zombie) baby).setBaby(true);
            }
            case BOMB_ESCORT -> {
                add(cast, player, EntityTypes.ZOMBIE, 3, 12);
                add(cast, player, EntityTypes.CREEPER, 1, 15);
            }
            case BREACH -> {
                if (Breach.weakSpots(level, player.blockPosition()).isEmpty()) {
                    return "Close yourself in with dirt first: a small hole with walls and a roof, no door, no chest, no planks.";
                }
                add(cast, player, EntityTypes.CREEPER, 1, 10);
                add(cast, player, EntityTypes.ZOMBIE, 2, 10);
            }
            case VOLLEY -> add(cast, player, EntityTypes.SKELETON, 4, 11);
            case SPIDER_CAVALRY -> {
                add(cast, player, EntityTypes.SKELETON, 1, 13);
                add(cast, player, EntityTypes.SPIDER, 1, 13);
            }
            case AIRLIFT -> {
                if (!isHigh(player)) {
                    return "Stand on a pillar or a wall at least 3 blocks high first.";
                }
                add(cast, player, EntityTypes.SPIDER, 1, 9);
                add(cast, player, EntityTypes.CREEPER, 1, 9);
            }
            case SPECIAL_DELIVERY -> {
                add(cast, player, EntityTypes.ENDERMAN, 1, 12);
                add(cast, player, EntityTypes.ZOMBIE, 1, 12);
            }
            case WEB_TRAP -> {
                add(cast, player, EntityTypes.SPIDER, 1, 6);
                add(cast, player, EntityTypes.ZOMBIE, 3, 8);
            }
            case WITCH_DOCTOR -> {
                add(cast, player, EntityTypes.WITCH, 1, 13);
                Mob patient = add(cast, player, EntityTypes.ZOMBIE, 1, 9);
                patient.setHealth(6);
            }
            case GET_HELP -> {
                add(cast, player, EntityTypes.ZOMBIE, 1, 7);
                for (int i = 0; i < 3; i++) {
                    spawn(player, EntityTypes.ZOMBIE, 28, i * 0.1 - 0.1);
                }
            }
            case BOAT_FLIP -> {
                if (!(player.getVehicle() instanceof AbstractBoat boat) || !boat.isInWater()) {
                    return "Sit in a boat on deep water first.";
                }
                add(cast, player, EntityTypes.DROWNED, 2, 7);
            }
            case SLIME_MERGE -> {
                add(cast, player, EntityTypes.SLIME, 3, 9);
                cast.forEach(m -> ((AbstractCubeMob) m).setSize(2, true));
            }
            case DIVE_BOMB -> {
                add(cast, player, EntityTypes.CREEPER, 1, 12);
                Mob phantom = add(cast, player, EntityTypes.PHANTOM, 1, 14);
                phantom.setPos(phantom.getX(), phantom.getY() + 12, phantom.getZ());
            }
            case HOG_CHARGE -> add(cast, player, EntityTypes.HOGLIN, 1, 11);
            case HOG_RIDER -> {
                add(cast, player, EntityTypes.PIGLIN, 1, 11).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
                add(cast, player, EntityTypes.HOGLIN, 1, 14);
            }
            case AIR_STRIKE -> {
                add(cast, player, EntityTypes.WITHER_SKELETON, 1, 12);
                Mob ghast = add(cast, player, EntityTypes.GHAST, 1, 24);
                ghast.setPos(ghast.getX(), ghast.getY() + 14, ghast.getZ());
            }
            case MAGMA_WAVE -> {
                add(cast, player, EntityTypes.MAGMA_CUBE, 3, 8);
                cast.forEach(m -> ((AbstractCubeMob) m).setSize(2, true));
            }
            case SMOKE_SCREEN -> {
                add(cast, player, EntityTypes.BLAZE, 1, 13);
                add(cast, player, EntityTypes.WITHER_SKELETON, 2, 9);
            }
            case CROSSFIRE -> add(cast, player, EntityTypes.BLAZE, 3, 10);
            case ONE_BY_ONE -> add(cast, player, EntityTypes.CREEPER, 4, 13);
            case GET_AWAY -> add(cast, player, EntityTypes.COW, 1, 4);
            case WARY -> {
                add(cast, player, EntityTypes.PIG, 2, 11);
                cast.forEach(m -> Wild.of(level).fear((Animal) m, player));
            }
            case FUSE_EARS -> {
                add(cast, player, EntityTypes.SHEEP, 4, 10);
                ((net.minecraft.world.entity.monster.Creeper) spawn(player, EntityTypes.CREEPER, 13, 0)).ignite();
            }
            case LOOKOUT -> {
                add(cast, player, EntityTypes.SHEEP, 5, 9);
                spawn(player, EntityTypes.HUSK, 20, 0);
            }
            case TRUST -> {
                add(cast, player, EntityTypes.COW, 2, 12);
                Wild.of(level).minds.show(type, animals(cast), player);
            }
            case COME_TO_YOU -> {
                add(cast, player, EntityTypes.PIG, 1, 11);
                Wild.of(level).minds.show(type, animals(cast), player);
                Mob wolf = spawn(player, EntityTypes.HUSK, 14, 0);
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(30, () -> Compat.hurt(level, cast.get(0), level.damageSources().mobAttack(wolf), 1));
            }
            case CURIOUS -> {
                add(cast, player, EntityTypes.COW, 1, 9);
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.show(type, animals(cast), player));
            }
            case LOST_CHILD -> {
                add(cast, player, EntityTypes.SHEEP, 1, 15);
                ((net.minecraft.world.entity.AgeableMob) add(cast, player, EntityTypes.SHEEP, 1, 4)).setAge(-24000);
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.show(type, animals(cast), player));
            }
            case PLAYTIME -> {
                add(cast, player, EntityTypes.PIG, 2, 8);
                cast.forEach(m -> ((net.minecraft.world.entity.AgeableMob) m).setAge(-24000));
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.show(type, animals(cast), player));
            }
            case SHELTER -> {
                if (!level.isRaining()) {
                    return "Wait for rain first, and stand near trees or a roof.";
                }
                add(cast, player, EntityTypes.SHEEP, 4, 8);
            }
            case WATERHOLE -> {
                add(cast, player, EntityTypes.COW, 4, 7);
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.show(type, animals(cast), player));
                return null;
            }
            case GOODBYE -> {
                add(cast, player, EntityTypes.COW, 5, 15);
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.show(type, animals(cast), player));
            }
            case GOOD_NOSE -> {
                Mob dog = add(cast, player, EntityTypes.WOLF, 1, 3);
                ((TamableAnimal) dog).tame(player);
                net.minecraft.world.phys.Vec3 to = player.position().add(player.getViewVector(1).multiply(1, 0, 1).normalize().scale(40));
                com.nicvxz.mobsworktogether.team.TeamManager.of(level).after(20, () -> Wild.of(level).minds.showWay((net.minecraft.world.entity.animal.wolf.Wolf) dog, player, to));
            }
            case HERD_RUN -> add(cast, player, EntityTypes.COW, 6, 7);
            case ANGRY_PARENTS -> {
                add(cast, player, EntityTypes.COW, 2, 8);
                ((net.minecraft.world.entity.AgeableMob) add(cast, player, EntityTypes.COW, 1, 5)).setAge(-24000);
            }
            case SINGLE_FILE -> {
                add(cast, player, EntityTypes.CHICKEN, 1, 5);
                for (int i = 0; i < 5; i++) {
                    ((net.minecraft.world.entity.AgeableMob) add(cast, player, EntityTypes.CHICKEN, 1, 6)).setAge(-24000);
                }
            }
            case WOLF_PACK -> {
                add(cast, player, EntityTypes.WOLF, 4, 4);
                cast.forEach(m -> ((TamableAnimal) m).tame(player));
                cast.get(0).setHealth(6);
                Mob prey = spawn(player, EntityTypes.HUSK, 11, 0);
                cast.forEach(m -> m.setTarget(prey));
                return null;
            }
            case GOLEM_CREW -> {
                add(cast, player, EntityTypes.VILLAGER, 2, 9);
                add(cast, player, EntityTypes.IRON_GOLEM, 1, 5).setHealth(30);
                return null;
            }
            case VILLAGE_WATCH -> {
                add(cast, player, EntityTypes.VILLAGER, 3, 6);
                add(cast, player, EntityTypes.IRON_GOLEM, 1, 18);
                spawn(player, EntityTypes.HUSK, 13, 0);
                return null;
            }
        }
        last = type;
        if (type.isWild()) {
            return null;
        }
        TeamManager manager = TeamManager.of(level);
        Team team = manager.teamFor(player);
        for (Mob m : cast) {
            if (m instanceof Enderman e) {
                Compat.stayAngry(e, 600);
            }
            Instinct.hunt(m, player);
            Role role = Role.of(m);
            Member member = role == null ? null : team.join(m, role, false);
            if (member != null && type == PlayType.SCATTER) {
                member.goAhead();
            }
        }
        if (type == PlayType.FLAG_SQUAD) {
            team.wantFlag();
        }
        if (type.isPlanned()) {
            tryPlan(manager, team, type, cast, 0);
        } else {
            team.holdPlays(300);
        }
        return null;
    }

    private static void tryPlan(TeamManager manager, Team team, PlayType type, List<Mob> cast, int tries) {
        manager.after(5, () -> {
            if (team.player == null || !TeamManager.huntable(team.player) || tries > 60) {
                return;
            }
            team.holdPlays(20);
            for (Mob m : cast) {
                if (m.isAlive() && m.getTarget() == null) {
                    Instinct.hunt(m, team.player);
                }
            }
            team.pretendBlocked(type == PlayType.DEAD_LADDER || type == PlayType.AIRLIFT);
            Play p = type.plan(team);
            if (p != null) {
                team.start(p);
            } else {
                tryPlan(manager, team, type, cast, tries + 1);
            }
        });
    }

    private static List<Animal> animals(List<Mob> cast) {
        List<Animal> all = new ArrayList<>();
        cast.forEach(m -> all.add((Animal) m));
        return all;
    }

    private static boolean isHigh(ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        double look = Math.toRadians(player.getYRot() + 90);
        BlockPos ground = player.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(player.getX() + Math.cos(look) * 6, 0, player.getZ() + Math.sin(look) * 6));
        return feet.getY() - ground.getY() >= 2;
    }

    private static boolean isOnEdge(ServerPlayer player) {
        ServerLevel level = Compat.level(player);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = player.blockPosition().relative(side);
            int drop = 0;
            while (drop < 3 && level.getBlockState(at.below(drop + 1)).getCollisionShape(level, at.below(drop + 1)).isEmpty()) {
                drop++;
            }
            if (drop == 3) {
                return true;
            }
        }
        return false;
    }

    private static Mob add(List<Mob> cast, ServerPlayer player, EntityType<? extends Mob> type, int count, double distance) {
        Mob last = null;
        for (int i = 0; i < count; i++) {
            last = spawn(player, type, distance, count == 1 ? 0 : (i / (double) (count - 1) - 0.5) * Math.min(1.1, 0.28 * count));
            cast.add(last);
        }
        return last;
    }

    private static Mob spawn(ServerPlayer player, EntityType<? extends Mob> type, double distance, double turn) {
        ServerLevel level = Compat.level(player);
        double a = Math.toRadians(player.getYRot() + 90) + turn;
        double x = player.getX() + Math.cos(a) * distance;
        double z = player.getZ() + Math.sin(a) * distance;
        BlockPos at = BlockPos.containing(x, player.getY(), z);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) {
            at = at.above();
        }
        for (int i = 0; i < 24 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at.below()).isEmpty(); i++) {
            at = at.below();
        }
        Mob mob = Compat.create(level, type);
        mob.snapTo(x, at.getY(), z, player.getYRot() + 180, 0);
        Compat.finishSpawn(level, mob, at);
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(false);
        }
        if (mob instanceof AbstractPiglin piglin) {
            piglin.setImmuneToZombification(true);
            piglin.setBaby(false);
        } else if (mob instanceof Hoglin hoglin) {
            hoglin.setImmuneToZombification(true);
            hoglin.setBaby(false);
        }
        mob.stopRiding();
        mob.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
        mob.addTag(CAST);
        level.addFreshEntity(mob);
        return mob;
    }
}
