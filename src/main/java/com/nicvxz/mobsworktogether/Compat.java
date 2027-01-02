package com.nicvxz.mobsworktogether;

import com.mojang.datafixers.util.Pair;
import com.nicvxz.mobsworktogether.mixin.EndermanInvoker;
import com.nicvxz.mobsworktogether.mixin.MobInvoker;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
//#if MC >= 260300
import net.minecraft.world.item.component.SwingAnimation;
//#endif
//#if MC >= 12101
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.pathfinder.PathType;
//#else
//$$ import net.minecraft.ChatFormatting;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.ListTag;
//$$ import net.minecraft.nbt.StringTag;
//$$ import net.minecraft.world.item.BlockItem;
//$$ import net.minecraft.world.item.alchemy.PotionUtils;
//$$ import net.minecraft.world.level.block.entity.BlockEntityType;
//$$ import net.minecraft.world.level.pathfinder.BlockPathTypes;
//#endif
//#if MC < 260102
//$$ import net.minecraft.world.level.block.BannerBlock;
//#endif

public final class Compat {
    private Compat() {}

    public static GoalSelector goals(Mob mob) {
        return ((MobInvoker) mob).mwt$goals();
    }

    public static boolean hasNoBrain(Mob mob) {
        //#if MC >= 12111
        return mob.getBrain().isBrainDead();
        //#else
        //$$ return mob.getBrain().getMemories().isEmpty();
        //#endif
    }

    public static void swing(Mob mob) {
        //#if MC >= 260300
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        //#else
        //$$ mob.swing(InteractionHand.MAIN_HAND);
        //#endif
    }

    public static void showAgain(ServerLevel level, Entity e) {
        if (!e.isRemoved() && level.isPositionEntityTicking(e.blockPosition())) {
            level.getChunkSource().removeEntity(e);
            level.getChunkSource().addEntity(e);
        }
    }

    public static void sendMotion(Entity e) {
        //#if MC >= 260300
        e.needsSync = true;
        e.syncVelocity = true;
        //#elif MC >= 12111
        //$$ e.needsSync = true;
        //$$ e.hurtMarked = true;
        //#else
        //$$ e.hasImpulse = true;
        //$$ e.hurtMarked = true;
        //#endif
    }

    public static boolean isIn(EntityType<?> type, TagKey<EntityType<?>> tag) {
        return type.builtInRegistryHolder().is(tag);
    }

    public static boolean burnsInDaylight(Mob mob) {
        //#if MC >= 12111
        return isIn(mob.getType(), EntityTypeTags.BURN_IN_DAYLIGHT);
        //#else
        //$$ return mob instanceof net.minecraft.world.entity.monster.Zombie && !(mob instanceof net.minecraft.world.entity.monster.Husk) || mob instanceof net.minecraft.world.entity.monster.AbstractSkeleton && !(mob instanceof net.minecraft.world.entity.monster.WitherSkeleton);
        //#endif
    }

    public static void knowsTheWay(Mob mob, boolean yes) {
        //#if MC >= 12111
        mob.getNavigation().setRequiredPathLength(yes ? 64 : 16);
        //#else
        //$$ ((com.nicvxz.mobsworktogether.team.FarSight) mob.getNavigation()).mobsworktogether$lookFar(yes);
        //$$ if (yes) {
        //$$     mob.getNavigation().setMaxVisitedNodesMultiplier(Math.max(1, 64 / (float) Math.max(1, mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE))));
        //$$ } else {
        //$$     mob.getNavigation().resetMaxVisitedNodesMultiplier();
        //$$ }
        //#endif
    }

    public static boolean isWalkable(Mob mob, BlockPos p) {
        //#if MC >= 12101
        return WalkNodeEvaluator.getPathTypeStatic(mob, p) == PathType.WALKABLE;
        //#else
        //$$ return WalkNodeEvaluator.getBlockPathTypeStatic(mob.level(), p.mutable()) == BlockPathTypes.WALKABLE;
        //#endif
    }

    //#if MC >= 12101
    public static final double SHOULDERS = 1.3125;
    //#else
    //$$ public static final double SHOULDERS = 1.0125;
    //#endif

    public static boolean reaches(Mob mob, LivingEntity victim) {
        //#if MC >= 12101
        return mob.isWithinMeleeAttackRange(victim);
        //#else
        //$$ return mob.getBoundingBox().inflate(0.83, 0, 0.83).intersects(victim.getBoundingBox());
        //#endif
    }

    public static void knockBack(LivingEntity victim, double power, double dx, double dz, Mob by) {
        //#if MC >= 260200
        victim.knockback(power, dx, dz, victim.damageSources().mobAttack(by), 1);
        //#else
        //$$ victim.knockback(power, dx, dz);
        //#endif
        sendMotion(victim);
    }

    public static boolean hurt(ServerLevel level, LivingEntity victim, DamageSource source, float amount) {
        //#if MC >= 12111
        return victim.hurtServer(level, source, amount);
        //#else
        //$$ return victim.hurt(source, amount);
        //#endif
    }

    public static void hit(ServerLevel level, Mob mob, Entity target) {
        //#if MC >= 12111
        mob.doHurtTarget(level, target);
        //#else
        //$$ mob.doHurtTarget(target);
        //#endif
    }

    public static void stayAngry(Enderman e, int ticks) {
        e.setBeingStaredAt();
        //#if MC >= 12111
        e.setTimeToRemainAngry(ticks);
        //#else
        //$$ e.setRemainingPersistentAngerTime(ticks);
        //#endif
    }

    public static boolean teleport(Enderman e, double x, double y, double z) {
        return ((EndermanInvoker) e).mwt$teleport(x, y, z);
    }

    public static boolean ride(Entity rider, Entity vehicle) {
        //#if MC >= 12111
        return rider.startRiding(vehicle, true, false);
        //#else
        //$$ return rider.startRiding(vehicle, true);
        //#endif
    }

    public static Mob create(ServerLevel level, EntityType<? extends Mob> type) {
        //#if MC >= 12111
        return type.create(level, EntitySpawnReason.COMMAND);
        //#else
        //$$ return type.create(level);
        //#endif
    }

    public static void finishSpawn(ServerLevel level, Mob mob, BlockPos at) {
        //#if MC >= 12101
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
        //#else
        //$$ mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.COMMAND, null, null);
        //#endif
    }

    public static void pretendToWear(ServerLevel level, Entity who, EquipmentSlot slot, ItemStack stack) {
        ClientboundSetEquipmentPacket packet = new ClientboundSetEquipmentPacket(who.getId(), List.of(Pair.of(slot, stack.copy())));
        //#if MC >= 12111
        level.getChunkSource().sendToTrackingPlayers(who, packet);
        //#else
        //$$ level.getChunkSource().broadcast(who, packet);
        //#endif
    }

    public static void shake(AbstractBoat boat) {
        //#if MC >= 12111
        boat.onAboveBubbleColumn(true, boat.blockPosition());
        //#else
        //$$ boat.onAboveBubbleCol(true);
        //#endif
    }

    public static ServerLevel level(ServerPlayer player) {
        //#if MC >= 12111
        return player.level();
        //#else
        //$$ return player.serverLevel();
        //#endif
    }

    public static Vec3 movement(ServerPlayer player) {
        //#if MC >= 12101
        return player.getKnownMovement();
        //#else
        //$$ return ((com.nicvxz.mobsworktogether.team.Traveller) player).mobsworktogether$movement();
        //#endif
    }

    public static String language(ServerPlayer player) {
        //#if MC >= 12101
        return player.clientInformation().language();
        //#else
        //$$ return ((com.nicvxz.mobsworktogether.team.Traveller) player).mobsworktogether$language();
        //#endif
    }

    public static boolean isFrozen(ServerLevel level) {
        //#if MC >= 12101
        return !level.tickRateManager().runsNormally();
        //#else
        //$$ return false;
        //#endif
    }

    public static boolean mobsMayBreakBlocks(ServerLevel level) {
        //#if MC >= 12111
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
        //#else
        //$$ return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        //#endif
    }

    public static boolean mobsDropLoot(ServerLevel level) {
        //#if MC >= 12111
        return level.getGameRules().get(GameRules.MOB_DROPS);
        //#else
        //$$ return level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
        //#endif
    }

    public static boolean announcesAdvancements(ServerLevel level) {
        //#if MC >= 12111
        return level.getGameRules().get(GameRules.SHOW_ADVANCEMENT_MESSAGES);
        //#else
        //$$ return level.getGameRules().getBoolean(GameRules.RULE_ANNOUNCE_ADVANCEMENTS);
        //#endif
    }

    public static void drop(ServerLevel level, Entity from, ItemStack stack) {
        //#if MC >= 12111
        from.spawnAtLocation(level, stack);
        //#else
        //$$ from.spawnAtLocation(stack);
        //#endif
    }

    public static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(minecraft(name));
    }

    private static Identifier minecraft(String path) {
        //#if MC >= 12101
        return Identifier.withDefaultNamespace(path);
        //#else
        //$$ return new ResourceLocation(path);
        //#endif
    }

    public static ItemStack potion(boolean hurts) {
        //#if MC >= 12101
        return PotionContents.createItemStack(Items.SPLASH_POTION, hurts ? Potions.HARMING : Potions.HEALING);
        //#else
        //$$ return PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), hurts ? Potions.HARMING : Potions.HEALING);
        //#endif
    }

    public static void throwPotion(ServerLevel level, LivingEntity by, ItemStack potion, double x, double y, double z, float power, float spread) {
        //#if MC >= 12111
        Projectile.spawnProjectileUsingShoot(ThrownSplashPotion::new, level, potion, by, x, y, z, power, spread);
        //#else
        //$$ net.minecraft.world.entity.projectile.ThrownPotion thrown = new net.minecraft.world.entity.projectile.ThrownPotion(level, by);
        //$$ thrown.setItem(potion);
        //$$ thrown.shoot(x, y, z, power, spread);
        //$$ level.addFreshEntity(thrown);
        //#endif
    }

    public static SmallFireball fireball(ServerLevel level, Mob by, Vec3 way) {
        //#if MC >= 12101
        return new SmallFireball(level, by, way.normalize());
        //#else
        //$$ return new SmallFireball(level, by, way.x, way.y, way.z);
        //#endif
    }

    public static LargeFireball bigFireball(ServerLevel level, Mob by, Vec3 way, int power) {
        //#if MC >= 12101
        return new LargeFireball(level, by, way.normalize(), power);
        //#else
        //$$ return new LargeFireball(level, by, way.x, way.y, way.z, power);
        //#endif
    }

    public static void lowerShield(ServerPlayer player, int ticks) {
        ItemStack shield = player.getUseItem();
        if (shield.isEmpty()) {
            return;
        }
        //#if MC >= 12111
        player.getCooldowns().addCooldown(shield, ticks);
        //#else
        //$$ player.getCooldowns().addCooldown(shield.getItem(), ticks);
        //#endif
        player.stopUsingItem();
    }

    public static ItemStack head(ServerPlayer player) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        //#if MC >= 12111
        head.set(DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(player.getGameProfile()));
        //#elif MC >= 12101
        //$$ head.set(DataComponents.PROFILE, new net.minecraft.world.item.component.ResolvableProfile(player.getGameProfile()));
        //#else
        //$$ head.getOrCreateTag().put("SkullOwner", net.minecraft.nbt.NbtUtils.writeGameProfile(new CompoundTag(), player.getGameProfile()));
        //#endif
        return head;
    }

    public static void load(ItemStack crossbow) {
        //#if MC >= 260102
        crossbow.set(DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        //#elif MC >= 12101
        //$$ crossbow.set(DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.of(new ItemStack(Items.ARROW)));
        //#else
        //$$ net.minecraft.world.item.CrossbowItem.setCharged(crossbow, true);
        //$$ ListTag arrows = new ListTag();
        //$$ arrows.add(new ItemStack(Items.ARROW).save(new CompoundTag()));
        //$$ crossbow.getOrCreateTag().put("ChargedProjectiles", arrows);
        //#endif
    }

    public static MobEffectInstance slowness(int ticks, int level) {
        //#if MC >= 12111
        return new MobEffectInstance(MobEffects.SLOWNESS, ticks, level);
        //#else
        //$$ return new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, level);
        //#endif
    }

    public static ItemStack banner(ServerLevel level, DyeColor base, List<ResourceKey<BannerPattern>> patterns, List<DyeColor> colors) {
        //#if MC >= 260200
        ItemStack stack = new ItemStack(Items.BANNER.pick(base));
        //#elif MC >= 260102
        //$$ ItemStack stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(minecraft(base.getName() + "_banner")));
        //#else
        //$$ ItemStack stack = new ItemStack(BannerBlock.byColor(base));
        //#endif
        //#if MC >= 12101
        BannerPatternLayers.Builder layers = new BannerPatternLayers.Builder();
        for (int i = 0; i < patterns.size(); i++) {
            layers.addIfRegistered(level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN), patterns.get(i), colors.get(i));
        }
        stack.set(DataComponents.BANNER_PATTERNS, layers.build());
        //#else
        //$$ BannerPattern.Builder layers = new BannerPattern.Builder();
        //$$ for (int i = 0; i < patterns.size(); i++) {
        //$$     layers.addPattern(patterns.get(i), colors.get(i));
        //$$ }
        //$$ CompoundTag tag = new CompoundTag();
        //$$ tag.put("Patterns", layers.toListTag());
        //$$ BlockItem.setBlockEntityData(stack, BlockEntityType.BANNER, tag);
        //#endif
        return stack;
    }

    public static void label(ItemStack stack, String name, String line) {
        Component title = Component.literal(name).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD));
        Component text = Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY));
        //#if MC >= 12101
        stack.set(DataComponents.ITEM_NAME, title);
        stack.set(DataComponents.LORE, new ItemLore(List.of(text)));
        //#else
        //$$ stack.setHoverName(title);
        //$$ ListTag lore = new ListTag();
        //$$ lore.add(StringTag.valueOf(Component.Serializer.toJson(text)));
        //$$ stack.getOrCreateTagElement("display").put("Lore", lore);
        //#endif
    }

    public static ServerBossEvent bossBar(Component name, BossEvent.BossBarColor color) {
        //#if MC >= 260102
        return new ServerBossEvent(UUID.randomUUID(), name, color, BossEvent.BossBarOverlay.PROGRESS);
        //#else
        //$$ return new ServerBossEvent(name, color, BossEvent.BossBarOverlay.PROGRESS);
        //#endif
    }

    public static ClickEvent run(String command) {
        //#if MC >= 12111
        return new ClickEvent.RunCommand(command);
        //#else
        //$$ return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
        //#endif
    }

    public static HoverEvent tip(Component text) {
        //#if MC >= 12111
        return new HoverEvent.ShowText(text);
        //#else
        //$$ return new HoverEvent(HoverEvent.Action.SHOW_TEXT, text);
        //#endif
    }

    public static java.util.function.Predicate<CommandSourceStack> operators() {
        //#if MC >= 12111
        return net.minecraft.commands.Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER));
        //#else
        //$$ return source -> source.hasPermission(2);
        //#endif
    }

    public static boolean ownsWorld(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null || source.getServer() == null) {
            return false;
        }
        com.mojang.authlib.GameProfile owner = source.getServer().getSingleplayerProfile();
        //#if MC >= 12111
        return owner != null && owner.name().equalsIgnoreCase(player.getGameProfile().name());
        //#else
        //$$ return owner != null && owner.getName().equalsIgnoreCase(player.getGameProfile().getName());
        //#endif
    }
}
