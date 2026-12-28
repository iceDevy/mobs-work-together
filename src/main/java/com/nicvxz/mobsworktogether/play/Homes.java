package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class Homes {
    private static final TagKey<Block> MARKS = TagKey.create(Registries.BLOCK, MobsWorkTogether.id("marks_a_home"));

    private Homes() {}

    static boolean isPartOfOne(BlockState state) {
        return Config.spareHomes && state.is(MARKS);
    }

    static boolean near(ServerLevel level, BlockPos p) {
        if (!Config.spareHomes) {
            return false;
        }
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-5, -4, -5), p.offset(5, 4, 5))) {
            if (level.getBlockState(q).is(MARKS)) {
                return true;
            }
        }
        return false;
    }
}
