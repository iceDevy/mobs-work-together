package com.nicvxz.mobsworktogether;

import com.nicvxz.mobsworktogether.play.Grudge;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.team.Habits;
import com.nicvxz.mobsworktogether.team.Lang;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.wild.Wild;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MobsWorkTogether {
    public static final String ID = "mobs_work_together";
    public static final Logger LOG = LoggerFactory.getLogger("Mobs Work Together");

    private MobsWorkTogether() {}

    public static void serverStarting() {
        Config.load(Platform.configDir());
    }

    public static void worldOpens(MinecraftServer server) {
        Habits.open(server);
        warmUp();
    }

    private static void warmUp() {
        Lang.find("en_us", "mwt.squad.name");
        for (String name : new String[] {"team.Team", "team.Member", "team.Walker", "team.Formation", "team.FlagSquad", "team.Fuse", "team.Voice", "team.TeamGoal", "wild.Errand",
                "play.Airlift", "play.BabyToss", "play.BoatFlip", "play.Bodyguard", "play.BombEscort", "play.Breach", "play.Crossfire", "play.DeadLadder", "play.DiveBomb",
                "play.DoorKnock", "play.FiringLine", "play.GetHelp", "play.GuardBreak", "play.HighGround", "play.PlayDead", "play.Ram", "play.SlimeMerge",
                "play.SpecialDelivery", "play.SpiderCavalry", "play.Undertow", "play.Volley", "play.WebTrap", "play.WitchDoctor"}) {
            try {
                Class.forName(MobsWorkTogether.class.getPackageName() + "." + name);
            } catch (ClassNotFoundException e) {
                LOG.debug("Not there: {}", name);
            }
        }
    }

    public static Identifier id(String path) {
        //#if MC >= 12101
        return Identifier.fromNamespaceAndPath(ID, path);
        //#else
        //$$ return new ResourceLocation(ID, path);
        //#endif
    }

    public static void levelTick(ServerLevel level) {
        if (Config.enabled && !Compat.isFrozen(level)) {
            TeamManager.of(level).tick();
            Wild.of(level).tick();
            if (level.getGameTime() % 6000 == 0) {
                Habits.save();
            }
        }
    }

    public static void hurt(LivingEntity victim, DamageSource source, float amount) {
        if (Config.enabled && victim.level() instanceof ServerLevel level) {
            TeamManager.of(level).hurt(victim, source, amount);
            Wild.of(level).hurt(victim, source);
        }
    }

    public static void noise(ServerLevel level, Object event, Vec3 at, Entity source, BlockState block) {
        if (Config.enabled && (source != null || event == GameEvent.EXPLODE) && Config.on(PlayType.HEARING)) {
            TeamManager.of(level).ears.gameEvent(event, at, source, block);
            if (event == GameEvent.EXPLODE) {
                Wild.of(level).bang(at);
            }
        }
    }

    public static void died(LivingEntity victim, DamageSource source) {
        if (Config.enabled && victim.level() instanceof ServerLevel level) {
            TeamManager.of(level).died(victim, source);
            Wild.of(level).minds.died(victim, source.getEntity());
        }
    }

    public static void fed(Animal animal, Player player) {
        if (Config.enabled && animal.level() instanceof ServerLevel level) {
            Wild.of(level).minds.fed(animal, player);
        }
    }

    public static void blocked(ServerPlayer player, DamageSource source) {
        if (Config.enabled) {
            TeamManager.of(Compat.level(player)).blocked(player, source);
        }
    }

    public static void playerDied(ServerPlayer player, DamageSource source) {
        if (Config.enabled) {
            TeamManager.of(Compat.level(player)).playerDied(player);
            Grudge.won(player, source);
        }
    }

    public static void letEverybodyGo() {
        TeamManager.closeAll();
        Wild.closeAll();
    }

    public static void serverStopping() {
        letEverybodyGo();
        Habits.close();
        Playbook.forget();
    }
}
