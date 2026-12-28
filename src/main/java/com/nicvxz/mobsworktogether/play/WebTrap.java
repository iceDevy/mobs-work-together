package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.AABB;

public final class WebTrap extends Play {
    private final BlockPos web;
    private boolean hurt;

    private WebTrap(Team team, BlockPos web) {
        super(PlayType.WEB_TRAP, team);
        this.web = web;
        this.maxAge = 70;
    }

    public static boolean spring(Team team, Member spider) {
        ServerPlayer player = team.player;
        if (team.byDistance(m -> m != spider && m.distanceTo(player) < 14).isEmpty()) {
            return false;
        }
        BlockPos at = player.blockPosition();
        if (!Compat.mobsMayBreakBlocks(team.level) || !team.manager.placeWeb(at, 60)) {
            player.addEffect(Compat.slowness(45, 2), spider.mob);
        }
        WebTrap trap = new WebTrap(team, at);
        trap.sound(player, Compat.sound("block.wool.place"), 1.2F, 0.8F);
        Voice.call(spider.mob);
        trap.nowVisible();
        team.rush(60);
        team.start(trap);
        return true;
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        if (this.age > 2 && source.getEntity() != null) {
            this.hurt = true;
        }
    }

    @Override
    protected void tick() {
        boolean out = !this.player().getBoundingBox().intersects(new AABB(this.web));
        if (this.hurt || this.age > 62) {
            if (!this.hurt) {
                this.beatenBy(this.player());
            }
            this.end();
        } else if (out && this.age > 8 && this.team.byDistance(m -> m.distanceTo(this.player()) < 3).isEmpty()) {
            this.beatenBy(this.player());
            this.end();
        }
    }
}
