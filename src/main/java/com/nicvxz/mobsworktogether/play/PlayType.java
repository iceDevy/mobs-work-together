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
    LEARNING("learning", "basics", "writable_book", false),
    DODGE("dodge", "basics", "feather", false),
    GUARD_BREAK("guard_break", "basics", "shield", 8, 360, false, GuardBreak::plan),
    HIGH_GROUND("high_ground", "basics", "scaffolding", 5, 500, false, HighGround::plan),
    GRUDGE("grudge", "undead", "player_head", true),
    PLAY_DEAD("play_dead", "tricks", "bone", 0, 360, false, PlayDead::plan),
    DOOR_KNOCK("door_knock", "undead", "oak_door", 9, 900, true, DoorKnock::plan),
    FLAG_SQUAD("flag_squad", "undead", "white_banner", true),
    DEAD_LADDER("dead_ladder", "undead", "ladder", 10, 300, true, DeadLadder::plan),
    BABY_TOSS("baby_toss", "undead", "snowball", 9, 300, true, BabyToss::plan),
    BOMB_ESCORT("bomb_escort", "boom", "gunpowder", 9, 400, true, BombEscort::plan),
    ONE_BY_ONE("one_by_one", "boom", "creeper_spawn_egg", false),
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
    UNDERTOW("undertow", "odd", "nautilus_shell", 10, 400, false, Undertow::plan),
    DIVE_BOMB("dive_bomb", "odd", "phantom_membrane", 9, 300, true, DiveBomb::plan),
    CROSSFIRE("crossfire", "odd", "blaze_rod", 8, 240, true, Crossfire::plan),
    FEINT("feint", "tricks", "wooden_sword", 8, 300, false, Feint::plan),
    ANKLE_BREAKER("ankle_breaker", "tricks", "leather_boots", 8, 320, false, AnkleBreaker::plan),
    CRISS_CROSS("criss_cross", "tricks", "lead", 7, 360, false, CrissCross::plan),
    FAKE_RETREAT("fake_retreat", "tricks", "carrot_on_a_stick", 7, 700, true, FakeRetreat::plan),
    GIVE_UP("give_up", "tricks", "white_dye", 5, 700, true, GiveUp::plan),
    FAKE_FUSE("fake_fuse", "tricks", "flint_and_steel", 8, 400, false, FakeFuse::plan),
    FAKE_SHOT("fake_shot", "tricks", "arrow", 7, 320, false, FakeShot::plan),
    FAKE_STEPS("fake_steps", "tricks", "echo_shard", 6, 600, false, FakeSteps::plan),
    OVERHEAD("overhead", "tricks", "string", 8, 320, false, Overhead::plan),
    PEEKABOO("peekaboo", "tricks", "oak_leaves", 6, 460, false, Peekaboo::plan),
    RAM("ram", "raid", "goat_horn", 10, 260, true, Ram::plan),
    BODYGUARD("bodyguard", "raid", "iron_axe", 8, 400, false, Bodyguard::plan),
    FIRING_LINE("firing_line", "raid", "crossbow", 9, 360, true, FiringLine::plan),
    HOG_CHARGE("hog_charge", "nether", "crimson_fungus", 11, 260, true, HogCharge::plan),
    HOG_RIDER("hog_rider", "nether", "crossbow", 9, 500, false, HogRider::plan),
    AIR_STRIKE("air_strike", "nether", "ghast_tear", 10, 420, true, AirStrike::plan),
    MAGMA_WAVE("magma_wave", "nether", "magma_cream", 9, 320, true, MagmaWave::plan),
    SMOKE_SCREEN("smoke_screen", "nether", "campfire", 8, 440, false, SmokeScreen::plan),
    HERD_RUN("herd_run", "friends", "wheat", false),
    ANGRY_PARENTS("angry_parents", "friends", "milk_bucket", false),
    SINGLE_FILE("single_file", "friends", "egg", false),
    WOLF_PACK("wolf_pack", "friends", "bone", false),
    GOLEM_CREW("golem_crew", "friends", "iron_ingot", false),
    VILLAGE_WATCH("village_watch", "friends", "bell", false),
    HUDDLE("huddle", "friends", "white_wool", false),
    GUARD_DOG("guard_dog", "friends", "wolf_spawn_egg", false),
    CAT_GUARD("cat_guard", "friends", "string", false),
    GET_AWAY("get_away", "friends", "leather", false),
    WARY("wary", "friends", "carrot", false),
    FUSE_EARS("fuse_ears", "friends", "gunpowder", false),
    LOOKOUT("lookout", "animals", "spyglass", false),
    TRUST("trust", "animals", "golden_carrot", false),
    COME_TO_YOU("come_to_you", "animals", "shield", false),
    CURIOUS("curious", "animals", "feather", false),
    LOST_CHILD("lost_child", "animals", "lead", false),
    PLAYTIME("playtime", "animals", "slime_ball", false),
    SHELTER("shelter", "animals", "oak_leaves", false),
    WATERHOLE("waterhole", "animals", "water_bucket", false),
    GOODBYE("goodbye", "animals", "dandelion", false),
    GOOD_NOSE("good_nose", "animals", "bone", false);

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

    public boolean isTrick() {
        return this.group.equals("tricks");
    }

    public boolean isWild() {
        return this.ordinal() >= HERD_RUN.ordinal();
    }
}
