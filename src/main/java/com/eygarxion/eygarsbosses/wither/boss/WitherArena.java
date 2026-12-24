package com.eygarxion.eygarsbosses.wither.boss;

import com.eygarxion.eygarsbosses.wither.WitherConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * The ground falls ill around the Wither. Veins creep ahead, the land between them follows, and
 * every spot gets worse in steps: it dries out, turns to soul soil, and here and there to stone.
 */
public class WitherArena {
    // Neighbouring spots change together, so clients don't rebuild the same chunk every tick.
    private static final int BATCH = 6;
    private static final int[][] STEPS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private record Spot(int due, int x, int y, int z, int stage, boolean fast) {}

    private record Cell(float cost, int x, int z) {}

    private final ServerLevel lv;
    private final RandomSource rnd;
    private final PriorityQueue<Spot> spots =
            new PriorityQueue<>(Comparator.comparingInt(Spot::due));
    private final Set<BlockPos> protect = new HashSet<>();
    private int time;

    public WitherArena(ServerLevel lv, Collection<BlockPos> protect) {
        this.lv = lv;
        this.rnd = lv.random;
        for (BlockPos p : protect) this.protect.add(p.immutable());
    }

    /**
     * Lets it spread from the floor below at, about radius blocks far within that many ticks.
     *
     * @param fast every spot goes through its steps at once instead of within half a minute
     */
    public void grow(BlockPos at, int radius, int ticks, boolean fast) {
        if (!lv.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        int r = radius + 5, n = 2 * r + 1;
        float[] cost = new float[n * n];
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<Cell> open = new PriorityQueue<>((a, b) -> Float.compare(a.cost, b.cost));
        open.add(new Cell(0, 0, 0));
        cost[r * n + r] = 0;
        while (!open.isEmpty()) {
            Cell c = open.remove();
            if (c.cost > cost[(c.x + r) * n + c.z + r]) continue;
            for (int[] s : STEPS) {
                int x = c.x + s[0], z = c.z + s[1];
                if (x * x + z * z > r * r) continue;
                float step = s[0] != 0 && s[1] != 0 ? 1.414f : 1;
                float next = c.cost + step * resistance(at.getX() + x, at.getZ() + z);
                int i = (x + r) * n + z + r;
                if (next >= cost[i]) continue;
                cost[i] = next;
                open.add(new Cell(next, x, z));
            }
        }
        // how long it takes to get out to the radius on average
        double rim = 0;
        for (int k = 0; k < 64; k++) {
            double a = k * Math.PI / 32;
            int x = Mth.floor(Math.cos(a) * radius + 0.5),
                    z = Mth.floor(Math.sin(a) * radius + 0.5);
            rim += cost[(x + r) * n + z + r] / 64;
        }
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                double f = cost[(x + r) * n + z + r] / rim;
                if (f > 1) continue;
                // quick at first, slower the further it gets
                int due = time + (int) (ticks * Math.pow(f, 1.6)) + rnd.nextInt(6);
                spots.add(new Spot(due, at.getX() + x, at.getY() - 1, at.getZ() + z, 1, fast));
            }
    }

    /** Low along winding lines, those become the veins. */
    private static float resistance(int x, int z) {
        double line = Math.abs(noise(x * 0.11, z * 0.11) - 0.5) * 2;
        double fork = Math.abs(noise(x * 0.27 + 40, z * 0.27) - 0.5) * 2;
        double off = Math.min(0.75, Math.min(line, fork * 1.4));
        return (float) (0.12 + 3.4 * Math.pow(off, 1.15) + 0.35 * hash(x, z));
    }

    public void tick() {
        if (++time % BATCH != 0 || spots.isEmpty()) return;
        int changed = 0;
        BlockPos last = null;
        while (!spots.isEmpty() && spots.peek().due <= time) {
            Spot s = spots.remove();
            BlockPos p = advance(s);
            if (p == null) continue;
            last = p;
            if (++changed % 12 == 0) soul(p);
        }
        if (last == null) return;
        soul(last);
        if (rnd.nextInt(3) == 0)
            lv.playSound(
                    null, last, SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.HOSTILE, 1.2f, 0.6f);
    }

    private void soul(BlockPos p) {
        lv.sendParticles(
                ParticleTypes.SOUL,
                p.getX() + 0.5,
                p.getY() + 1.1,
                p.getZ() + 0.5,
                1,
                0.3,
                0.05,
                0.3,
                0.03);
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

    static boolean soul(BlockState bs) {
        return bs.is(Blocks.SOUL_SOIL) || bs.is(Blocks.SOUL_SAND);
    }

    private boolean free(BlockPos p) {
        return !protect.contains(p) && lv.getBlockEntity(p) == null;
    }

    private void set(BlockPos p, Block b) {
        // neighbours stay as they are, or every flower in reach would pop off at once
        if (free(p))
            lv.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** One step further for a column of land. Returns its floor, null if nothing is left to do. */
    private BlockPos advance(Spot s) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        BlockPos plant = null;
        for (int y = s.y + 14; y >= s.y - 14; y--) {
            mp.set(s.x, y, s.z);
            BlockState bs = lv.getBlockState(mp);
            if (bs.isAir()) continue;
            if (!bs.getFluidState().isEmpty()) return null;
            if (bs.is(BlockTags.LOGS)) continue;
            if (bs.is(BlockTags.LEAVES)) {
                if (s.stage > 1
                        && bs.hasProperty(LeavesBlock.PERSISTENT)
                        && !bs.getValue(LeavesBlock.PERSISTENT)
                        && rnd.nextFloat() < 0.4f) set(mp.immutable(), Blocks.AIR);
                continue;
            }
            boolean sick = terrain(bs);
            if (sick || soul(bs)) {
                BlockPos p = mp.immutable();
                if (protect.contains(p)) {
                    // the statue still stands here
                    spots.add(new Spot(time + 40, s.x, s.y, s.z, s.stage, s.fast));
                    return null;
                }
                if (!free(p)) return null;
                if (sick) spoil(p, bs, s.stage);
                if (plant != null) wilt(plant, s.stage);
                if (s.stage < 3) {
                    int wait = s.stage == 1 ? 25 + rnd.nextInt(70) : 120 + rnd.nextInt(260);
                    if (s.fast) wait = 4;
                    spots.add(new Spot(time + wait, s.x, s.y, s.z, s.stage + 1, s.fast));
                }
                return p;
            }
            boolean soft =
                    bs.canBeReplaced()
                            || bs.is(BlockTags.FLOWERS)
                            || bs.is(Blocks.SNOW)
                            || bs.is(Blocks.WITHER_ROSE);
            if (!soft || !free(mp) || bs.getBlock() instanceof EntityBlock) return null;
            plant = mp.immutable();
        }
        return null;
    }

    private void spoil(BlockPos p, BlockState bs, int stage) {
        boolean rock = bs.is(BlockTags.BASE_STONE_OVERWORLD) || bs.is(Blocks.SANDSTONE);
        if (stage == 1) {
            if (rock) set(p, Blocks.TUFF);
            else if (bs.is(BlockTags.DIRT))
                set(p, rnd.nextInt(5) == 0 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT);
            else if (bs.is(BlockTags.SAND)) set(p, Blocks.SOUL_SAND);
            return;
        }
        set(p, rotten(p, rock));
        // steps in the land show their sides
        for (int d = 1; d <= 4; d++) {
            BlockPos q = p.below(d);
            BlockState below = lv.getBlockState(q);
            if (!terrain(below)) return;
            if (d > 1 && !open(q)) return;
            set(q, rotten(q, below.is(BlockTags.BASE_STONE_OVERWORLD)));
        }
    }

    private static Block rotten(BlockPos p, boolean rock) {
        double n =
                noise(p.getX() * 0.17 + 9, p.getZ() * 0.17) * 0.75
                        + hash(p.getX(), p.getZ()) * 0.25;
        if (rock || n > 0.66)
            return n > 0.74 ? Blocks.SMOOTH_BASALT : n > 0.4 ? Blocks.BLACKSTONE : Blocks.BASALT;
        return n < 0.36 ? Blocks.SOUL_SAND : Blocks.SOUL_SOIL;
    }

    private boolean open(BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (lv.getBlockState(p.relative(d)).canBeReplaced()) return true;
        return false;
    }

    private void wilt(BlockPos p, int stage) {
        BlockState bs = lv.getBlockState(p);
        boolean flower = bs.is(BlockTags.FLOWERS), soil = soul(lv.getBlockState(p.below()));
        if (bs.getBlock() instanceof DoublePlantBlock) {
            BlockPos up = p.above();
            if (lv.getBlockState(up).is(bs.getBlock())) set(up, Blocks.AIR);
        }
        if (bs.is(Blocks.WITHER_ROSE)) return;
        if (stage == 1) {
            // flowers hold out a little longer
            if (flower && !soil) return;
            boolean dry = !soil && !bs.is(Blocks.SNOW) && rnd.nextInt(3) == 0;
            set(p, dry ? Blocks.DEAD_BUSH : Blocks.AIR);
        } else if (soil && flower) set(p, Blocks.WITHER_ROSE);
        else set(p, soil && rnd.nextInt(60) == 0 ? Blocks.SOUL_FIRE : Blocks.AIR);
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
