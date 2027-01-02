package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;

public enum Role {
    FRONT("front"),
    ARCHER("archers"),
    BOMBER("bombers"),
    SPIDER("spiders"),
    HEALER("healers"),
    PORTER("porters"),
    FLYER("flyers"),
    EXTRA("extras");

    private static final TagKey<EntityType<?>> IGNORED = tag("ignored");
    private final TagKey<EntityType<?>> tag;

    Role(String tag) {
        this.tag = tag(tag);
    }

    private static TagKey<EntityType<?>> tag(String path) {
        return TagKey.create(Registries.ENTITY_TYPE, MobsWorkTogether.id(path));
    }

    private static boolean isKept(Mob mob) {
        return mob.hasCustomName() && mob.isPersistenceRequired() || mob.isLeashed() || mob instanceof ZombieVillager v && v.isConverting();
    }

    public static Role of(Mob mob) {
        EntityType<?> type = mob.getType();
        if (Compat.isIn(type, IGNORED) || isKept(mob)) {
            return null;
        }
        for (Role role : values()) {
            if (Compat.isIn(type, role.tag)) {
                return role;
            }
        }
        if (!(mob instanceof Enemy)) {
            return null;
        }
        if (mob instanceof Zombie || mob instanceof AbstractSkeleton || mob instanceof AbstractPiglin
                || mob instanceof Pillager || mob instanceof Vindicator) {
            return shoots(mob) ? ARCHER : FRONT;
        }
        if (mob instanceof HoglinBase) {
            return FRONT;
        }
        if (mob instanceof Creeper) {
            return BOMBER;
        }
        if (mob instanceof Spider) {
            return SPIDER;
        }
        if (mob instanceof Witch) {
            return HEALER;
        }
        if (mob instanceof Enderman) {
            return PORTER;
        }
        if (mob instanceof Phantom || mob instanceof Blaze || mob instanceof Ghast) {
            return FLYER;
        }
        if (mob instanceof AbstractCubeMob || mob instanceof Silverfish || mob instanceof Endermite || mob instanceof Ravager || mob instanceof Evoker) {
            return EXTRA;
        }
        return null;
    }

    public static boolean shoots(Mob mob) {
        return isShooter(mob.getMainHandItem()) || isShooter(mob.getOffhandItem());
    }

    private static boolean isShooter(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem || stack.getItem() instanceof TridentItem;
    }

    public static boolean isShoulders(Mob mob) {
        return mob instanceof Zombie && !mob.isBaby() && !(mob instanceof Drowned && mob.isInWater());
    }

    public static boolean isSmall(Mob mob) {
        return mob instanceof Zombie && mob.isBaby() || mob instanceof Silverfish || mob instanceof Endermite || mob instanceof CaveSpider
                || mob instanceof AbstractCubeMob cube && cube.isTiny();
    }
}
