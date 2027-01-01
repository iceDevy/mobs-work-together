package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatterns;

final class FlagSquad {
    private static final int MEMBERS = 5;
    private static final List<ResourceKey<BannerPattern>> SHAPES = List.of(BannerPatterns.STRIPE_CENTER, BannerPatterns.STRIPE_MIDDLE,
            BannerPatterns.STRIPE_DOWNRIGHT, BannerPatterns.STRIPE_SMALL, BannerPatterns.TRIANGLES_BOTTOM, BannerPatterns.TRIANGLES_TOP,
            BannerPatterns.HALF_HORIZONTAL, BannerPatterns.HALF_VERTICAL, BannerPatterns.GRADIENT, BannerPatterns.GRADIENT_UP,
            BannerPatterns.DIAGONAL_LEFT, BannerPatterns.CROSS, BannerPatterns.STRAIGHT_CROSS);
    private static final List<ResourceKey<BannerPattern>> SIGNS = List.of(BannerPatterns.SKULL, BannerPatterns.CREEPER, BannerPatterns.RHOMBUS_MIDDLE,
            BannerPatterns.CIRCLE_MIDDLE, BannerPatterns.FLOWER,
            //#if MC >= 12101
            BannerPatterns.FLOW);
            //#else
            //$$ BannerPatterns.GLOBE);
            //#endif
    private static final List<ResourceKey<BannerPattern>> EDGES = List.of(BannerPatterns.BORDER, BannerPatterns.CURLY_BORDER, BannerPatterns.TRIANGLE_TOP,
            BannerPatterns.STRIPE_TOP);

    private static final List<String> BOSSES = List.of("Mordrak", "Gravok", "Vharos", "Skarn", "Ozgul", "Draxen", "Morvane", "Krul", "Tharnok", "Zevrak", "Malgrin", "Urgoth",
            "Varkas", "Hexar", "Brakkus", "Nezroth", "Cragmaw", "Dreval", "Korvash", "Ruinok", "Sablok", "Velkar", "Grimvok", "Ashmar", "Yorgath", "Kazmir", "Obrax", "Torgal",
            "Vexmor", "Duskar", "Rathgor", "Ulmaz");

    final Member leader;
    private final Team team;
    private final int clan;
    private final String kind;
    private final String boss;
    private final DyeColor color;
    private final ItemStack banner;
    private final ServerBossEvent bar;
    private int most;

    private FlagSquad(Team team, Member leader) {
        this.team = team;
        this.leader = leader;
        RandomSource random = team.level.getRandom();
        this.clan = Lang.roll(random);
        this.kind = kind(leader.mob);
        this.boss = BOSSES.get(random.nextInt(BOSSES.size()));
        DyeColor[] colors = {DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.GREEN, DyeColor.CYAN, DyeColor.LIGHT_BLUE,
                DyeColor.BLUE, DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK, DyeColor.BLACK};
        this.color = colors[random.nextInt(colors.length)];
        DyeColor second = random.nextBoolean() || this.color == DyeColor.BLACK ? DyeColor.WHITE : DyeColor.BLACK;
        this.banner = Compat.banner(team.level, this.color,
                List.of(SHAPES.get(random.nextInt(SHAPES.size())), EDGES.get(random.nextInt(EDGES.size())), SIGNS.get(random.nextInt(SIGNS.size()))),
                List.of(DyeColor.values()[random.nextInt(DyeColor.values().length)], DyeColor.BLACK, second));
        this.bar = Compat.bossBar(Component.literal("\u2691 ").append(this.title(team.player)), barColor(this.color));
        this.bar.addPlayer(team.player);
        this.update();
    }

    static FlagSquad form(Team team) {
        if (team.flagless() || team.members().size() < MEMBERS) {
            return null;
        }
        List<Member> can = team.free(m -> (m.mob instanceof Zombie || m.mob instanceof AbstractSkeleton) && !m.mob.isBaby() && Team.obeys(m.mob)
                && !m.mob.isInWater());
        if (can.isEmpty()) {
            return null;
        }
        FlagSquad squad = new FlagSquad(team, can.get(Math.min(can.size() - 1, 1 + team.level.getRandom().nextInt(3))));
        Mob mob = squad.leader.mob;
        Voice.call(mob);
        Compat.swing(mob);
        Playbook.seen(team.player, PlayType.FLAG_SQUAD);
        return squad;
    }

    private String clan(ServerPlayer reader) {
        return Lang.variant(Lang.of(reader), "mwt.clan." + this.kind, this.clan);
    }

    Component title(ServerPlayer reader) {
        return Component.literal(Lang.get(Lang.of(reader), "mwt.squad.name", this.boss, this.clan(reader)));
    }

    private static String kind(Mob mob) {
        if (mob.getType() == EntityTypes.HUSK) {
            return "sand";
        }
        if (mob.getType() == EntityTypes.DROWNED) {
            return "sea";
        }
        if (mob.getType() == EntityTypes.STRAY) {
            return "ice";
        }
        return mob instanceof Zombie ? "grave" : "bone";
    }

    void update() {
        this.most = Math.max(this.most, this.team.members().size());
        this.bar.setProgress(Math.max(0, Math.min(1, this.team.members().size() / (float) this.most)));
        this.show(this.banner);
        if (!this.bar.getPlayers().contains(this.team.player)) {
            this.bar.removeAllPlayers();
            this.bar.addPlayer(this.team.player);
        }
    }

    private void show(ItemStack head) {
        Compat.pretendToWear(this.team.level, this.leader.mob, EquipmentSlot.HEAD, head);
    }

    void end(ServerPlayer captor) {
        this.bar.removeAllPlayers();
        Mob mob = this.leader.mob;
        this.show(mob.getItemBySlot(EquipmentSlot.HEAD));
        if (captor == null) {
            return;
        }
        Playbook.beaten(captor, PlayType.FLAG_SQUAD);
        if (Compat.mobsDropLoot(this.team.level)) {
            ItemStack trophy = this.banner.copy();
            String l = Lang.of(captor);
            long day = this.team.level.getOverworldClockTime() / 24000 + 1;
            Compat.label(trophy, Lang.get(l, "mwt.trophy", this.clan(captor)), Lang.get(l, "mwt.trophy.lore", captor.getScoreboardName(), day, this.boss));
            Compat.drop(this.team.level, mob, trophy);
        }
    }

    private static BossEvent.BossBarColor barColor(DyeColor c) {
        return switch (c) {
            case RED, ORANGE -> BossEvent.BossBarColor.RED;
            case YELLOW -> BossEvent.BossBarColor.YELLOW;
            case LIME, GREEN -> BossEvent.BossBarColor.GREEN;
            case CYAN, LIGHT_BLUE, BLUE -> BossEvent.BossBarColor.BLUE;
            case PURPLE -> BossEvent.BossBarColor.PURPLE;
            case MAGENTA, PINK -> BossEvent.BossBarColor.PINK;
            default -> BossEvent.BossBarColor.WHITE;
        };
    }
}
