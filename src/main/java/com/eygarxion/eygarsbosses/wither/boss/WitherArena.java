package com.eygarxion.eygarsbosses.wither.boss;

import com.eygarxion.eygarsbosses.wither.WitherConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class WitherArena {
    public static final int BUILD_TICKS = 170;
    private final ServerLevel lv;
    private final BlockPos c;
    private final int floorY;
    private final int radius;
    private final Set<BlockPos> protect = new HashSet<>();
    private final List<int[]> cols = new ArrayList<>();
    private final boolean grief;
    private int idx;

    public WitherArena(ServerLevel lv, BlockPos center, List<BlockPos> statue) {
        this.lv = lv;
        this.c = center;
        this.floorY = center.getY() - 1;
        this.radius = WitherConfig.i(WitherConfig.ARENA_RADIUS, 26);
        this.grief = lv.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        for (BlockPos p : statue) protect.add(p.immutable());
        int R = radius + 4;
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                int d100 = (int) Math.round(Math.sqrt(dx * dx + dz * dz) * 100);
                if (d100 <= R * 100) cols.add(new int[] {dx, dz, d100});
            }

        cols.sort(
                (a, b) -> {
                    int ta = tileDist(a), tb = tileDist(b);
                    if (ta != tb) return Integer.compare(ta, tb);
                    int ka = (Math.floorDiv(a[0], 8) << 16) ^ (Math.floorDiv(a[1], 8) & 0xFFFF),
                            kb = (Math.floorDiv(b[0], 8) << 16) ^ (Math.floorDiv(b[1], 8) & 0xFFFF);
                    return Integer.compare(ka, kb);
                });
        for (int[] c : cols) c[2] = tileDist(c);
    }

    private static int tileDist(int[] c) {
        int tx = Math.floorDiv(c[0], 8) * 8 + 4, tz = Math.floorDiv(c[1], 8) * 8 + 4;
        return (int) Math.round(Math.sqrt(tx * tx + tz * tz) * 100);
    }

    static double hash(int x, int z) {
        long h = x * 374761393L + z * 668265263L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }

    static double noise(double x, double z) {
        int xi = Mth.floor(x), zi = Mth.floor(z);
        double fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(xi, zi),
                b = hash(xi + 1, zi),
                cc = hash(xi, zi + 1),
                d = hash(xi + 1, zi + 1);
        return Mth.lerp(fz, Mth.lerp(fx, a, b), Mth.lerp(fx, cc, d));
    }

    public void tick(int t) {
        if (!grief || idx >= cols.size()) return;
        if (t % 4 != 0) return;
        double k = Mth.clamp(t / (double) BUILD_TICKS, 0, 1);
        double rr = (radius + 10) * k;
        int tiles = 0, last = -1;
        while (idx < cols.size() && cols.get(idx)[2] <= rr * 100) {
            int[] col = cols.get(idx);
            int tk = (Math.floorDiv(col[0], 8) << 16) ^ (Math.floorDiv(col[1], 8) & 0xFFFF);
            if (tk != last) {
                if (++tiles > 3) break;
                last = tk;
            }
            idx++;
            column(col[0], col[1], Math.sqrt(col[0] * col[0] + col[1] * col[1]));
        }
    }

    private static boolean terrain(BlockState bs) {
        return bs.is(BlockTags.DIRT)
                || bs.is(BlockTags.SAND)
                || bs.is(BlockTags.BASE_STONE_OVERWORLD)
                || bs.is(BlockTags.TERRACOTTA)
                || bs.is(Blocks.GRAVEL)
                || bs.is(Blocks.CLAY)
                || bs.is(Blocks.SNOW_BLOCK)
                || bs.is(Blocks.SANDSTONE)
                || bs.is(Blocks.RED_SANDSTONE);
    }

    private boolean free(BlockPos p) {
        return !protect.contains(p) && lv.getBlockEntity(p) == null;
    }

    private void set(BlockPos p, BlockState s) {
        if (!free(p)) return;
        lv.setBlock(p, s, 2 | 16);
    }

    private void column(int dx, int dz, double r) {
        double edge = radius + (noise(dx * 0.18, dz * 0.18) - 0.5) * 6.0;
        if (r > edge + 2.5) return;
        boolean core = r <= edge;
        if (!core && hash(c.getX() + dx, c.getZ() + dz + 5) < 0.5) return;
        int x = c.getX() + dx, z = c.getZ() + dz;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        BlockPos plant = null;
        BlockState plantState = null;

        for (int y = floorY + 14; y >= floorY - 14; y--) {
            mp.set(x, y, z);
            BlockState bs = lv.getBlockState(mp);
            if (bs.isAir()) continue;
            if (!bs.getFluidState().isEmpty()) return;
            if (bs.is(BlockTags.LEAVES) || bs.is(BlockTags.LOGS)) {
                plant = null;
                continue;
            }
            if (terrain(bs)) {
                if (!free(mp)) return;
                convert(mp.immutable(), bs, r, x, z);
                if (plant != null) wither(plant, plantState, x, z);
                return;
            }
            boolean soft = bs.canBeReplaced() || bs.is(BlockTags.FLOWERS) || bs.is(Blocks.SNOW);
            if (soft && free(mp) && !(bs.getBlock() instanceof EntityBlock)) {
                plant = mp.immutable();
                plantState = bs;
                continue;
            }
            return;
        }
    }

    private void convert(BlockPos p, BlockState old, double r, int x, int z) {
        double n = noise(x * 0.21, z * 0.21) * 0.7 + hash(x, z) * 0.3;
        BlockState floor;
        boolean ring = r > radius - 3.0 && r < radius - 1.0;
        if (ring)
            floor =
                    hash(x + 3, z) < 0.3
                            ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                            : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        else if (n < 0.42) floor = Blocks.SOUL_SOIL.defaultBlockState();
        else if (n < 0.6) floor = Blocks.SOUL_SAND.defaultBlockState();
        else if (n < 0.76) floor = Blocks.BLACKSTONE.defaultBlockState();
        else if (n < 0.88)
            floor =
                    Blocks.BASALT
                            .defaultBlockState()
                            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        else floor = Blocks.SMOOTH_BASALT.defaultBlockState();
        set(p, floor);
        BlockPos below = p.below();
        BlockState bb = lv.getBlockState(below);
        if (terrain(bb) && free(below))
            set(
                    below,
                    (bb.is(BlockTags.BASE_STONE_OVERWORLD) ? Blocks.BLACKSTONE : Blocks.SOUL_SOIL)
                            .defaultBlockState());
        lastFloor = floor;
    }

    private BlockState lastFloor;

    private void wither(BlockPos p, BlockState bs, int x, int z) {
        BlockState under = lastFloor;
        boolean soul = under != null && (under.is(Blocks.SOUL_SOIL) || under.is(Blocks.SOUL_SAND));
        BlockState to = Blocks.AIR.defaultBlockState();
        if (bs.is(BlockTags.FLOWERS) && soul) to = Blocks.WITHER_ROSE.defaultBlockState();
        else if (soul && hash(x * 7, z * 3) > 0.985) to = Blocks.SOUL_FIRE.defaultBlockState();
        if (bs.getBlock() instanceof DoublePlantBlock) {
            boolean upper = bs.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
            BlockPos other = upper ? p.below() : p.above();
            if (lv.getBlockState(other).is(bs.getBlock()))
                set(other, Blocks.AIR.defaultBlockState());
            if (upper) {
                set(p, Blocks.AIR.defaultBlockState());
                return;
            }
        }
        set(p, to);
    }

    public static boolean enoughSpace(ServerLevel lv, BlockPos base, Set<BlockPos> statue) {
        if (!WitherConfig.b(WitherConfig.REQUIRE_SPACE, true)) return true;
        int R = 13;
        int solid = 0, total = 0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx += 1)
            for (int dz = -R; dz <= R; dz += 1) {
                if (dx * dx + dz * dz > R * R) continue;
                for (int dy = 1; dy <= 9; dy += 2) {
                    mp.set(base.getX() + dx, base.getY() - 1 + dy, base.getZ() + dz);
                    if (statue.contains(mp)) continue;
                    total++;
                    BlockState bs = lv.getBlockState(mp);
                    if (!bs.isAir() && !bs.canBeReplaced() && !bs.is(BlockTags.LEAVES)) solid++;
                    if (!bs.isAir() && !WitherBoss.canDestroy(bs)) return false;
                }
            }

        for (int dy = 3; dy <= 12; dy++) {
            mp.set(base.getX(), base.getY() + dy, base.getZ());
            BlockState bs = lv.getBlockState(mp);
            if (!bs.isAir() && !bs.canBeReplaced() && !bs.is(BlockTags.LEAVES)) return false;
        }
        return solid <= total * 0.12;
    }
}
