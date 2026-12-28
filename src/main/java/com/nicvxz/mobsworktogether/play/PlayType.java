package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Team;
import java.util.function.Function;

public enum PlayType {
    PINCER("pincer", "basics", "compass", true),
    TAG_TEAM("tag_team", "basics", "leather_helmet", false),
    OPEN_LANE("open_lane", "basics", "bow", false),
    SEARCH_PARTY("search_party", "basics", "spyglass", false),
    HEARING("hearing", "basics", "sculk_sensor", true),
    SCATTER("scatter", "basics", "rabbit_foot", false),
    FLAG_SQUAD("flag_squad", "undead", "white_banner", true),
    DEAD_LADDER("dead_ladder", "undead", "ladder", 10, 300, true, DeadLadder::plan),
    BABY_TOSS("baby_toss", "undead", "snowball", 9, 300, true, BabyToss::plan),
    BOMB_ESCORT("bomb_escort", "boom", "gunpowder", 9, 400, true, BombEscort::plan),
    BREACH("breach", "boom", "tnt", 8, 500, true, Breach::plan),
    VOLLEY("volley", "undead", "arrow", 6, 440, true, Volley::plan),
    SPIDER_CAVALRY("spider_cavalry", "odd", "saddle", 8, 400, false, SpiderCavalry::plan),
    AIRLIFT("airlift", "boom", "spider_eye", 9, 500, true, Airlift::plan),
    SPECIAL_DELIVERY("special_delivery", "odd", "ender_pearl", 12, 500, true, SpecialDelivery::plan),
    WEB_TRAP("web_trap", "odd", "cobweb", true),
    WITCH_DOCTOR("witch_doctor", "odd", "brewing_stand", 6, 420, false, WitchDoctor::plan),
    GET_HELP("get_help", "basics", "goat_horn", 0, 1200, false, GetHelp::plan),
    BOAT_FLIP("boat_flip", "undead", "oak_boat", 12, 300, true, BoatFlip::plan),
    SLIME_MERGE("slime_merge", "odd", "slime_ball", 5, 200, false, SlimeMerge::plan),
    DIVE_BOMB("dive_bomb", "odd", "phantom_membrane", 9, 300, true, DiveBomb::plan),
    CROSSFIRE("crossfire", "odd", "blaze_rod", 8, 240, true, Crossfire::plan),
    HERD_RUN("herd_run", "friends", "wheat", false),
    ANGRY_PARENTS("angry_parents", "friends", "milk_bucket", false),
    SINGLE_FILE("single_file", "friends", "egg", false),
    WOLF_PACK("wolf_pack", "friends", "bone", false),
    GOLEM_CREW("golem_crew", "friends", "iron_ingot", false),
    VILLAGE_WATCH("village_watch", "friends", "bell", false);

    public final String id;
    public final String group;
    public final String icon;
    public final int weight;
    public final int cooldown;
    public final boolean big;
    public final boolean beatable;
    private final Function<Team, Play> plan;

    PlayType(String id, String group, String icon, boolean beatable) {
        this.id = id;
        this.group = group;
        this.icon = icon;
        this.weight = 0;
        this.cooldown = 0;
        this.big = false;
        this.beatable = beatable;
        this.plan = null;
    }

    PlayType(String id, String group, String icon, int weight, int cooldown, boolean big, Function<Team, Play> plan) {
        this.id = id;
        this.group = group;
        this.icon = icon;
        this.weight = weight;
        this.cooldown = cooldown;
        this.big = big;
        this.beatable = true;
        this.plan = plan;
    }

    public Play plan(Team team) {
        return this.plan == null ? null : this.plan.apply(team);
    }

    public boolean isPlanned() {
        return this.plan != null;
    }

    public boolean isWild() {
        return this.ordinal() >= HERD_RUN.ordinal();
    }
}
