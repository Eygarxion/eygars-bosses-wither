package com.eygarxion.eygarsbosses.wither;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class WitherConfig {
    private WitherConfig() {}

    public static final ModConfigSpec COMMON_SPEC;
    public static final ModConfigSpec CLIENT_SPEC;

    public static final ModConfigSpec.BooleanValue ANIMATED_HITBOXES;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue MAX_HEALTH;
    public static final ModConfigSpec.BooleanValue ARENA;
    public static final ModConfigSpec.IntValue ARENA_RADIUS;
    public static final ModConfigSpec.BooleanValue REQUIRE_SPACE;
    public static final ModConfigSpec.DoubleValue SPEED;
    public static final ModConfigSpec.DoubleValue CLAW_DAMAGE;
    public static final ModConfigSpec.DoubleValue SLAM_DAMAGE;
    public static final ModConfigSpec.DoubleValue SLAM_RADIUS;
    public static final ModConfigSpec.DoubleValue GRAB_CHANCE;
    public static final ModConfigSpec.BooleanValue LASER;
    public static final ModConfigSpec.DoubleValue LASER_TURN;
    public static final ModConfigSpec.DoubleValue LASER_DAMAGE;
    public static final ModConfigSpec.IntValue LASER_INTERVAL;
    public static final ModConfigSpec.DoubleValue LASER_RAMP;
    public static final ModConfigSpec.DoubleValue GRAB_DAMAGE;
    public static final ModConfigSpec.DoubleValue THROW_STRENGTH;
    public static final ModConfigSpec.DoubleValue VOMIT_RADIUS;
    public static final ModConfigSpec.IntValue VOMIT_TICKS;
    public static final ModConfigSpec.DoubleValue VOMIT_DAMAGE;
    public static final ModConfigSpec.DoubleValue DASH_DAMAGE;
    public static final ModConfigSpec.DoubleValue DASH_RADIUS;
    public static final ModConfigSpec.IntValue SKULL_INTERVAL;
    public static final ModConfigSpec.DoubleValue ROSE_CHANCE;
    public static final ModConfigSpec.BooleanValue GHOULS;
    public static final ModConfigSpec.DoubleValue GHOUL_HEALTH;
    public static final ModConfigSpec.DoubleValue GHOUL_DAMAGE;
    public static final ModConfigSpec.IntValue GHOUL_COOLDOWN;
    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE;
    public static final ModConfigSpec.IntValue PARTICLE_AMOUNT;

    static {
        ModConfigSpec.Builder common = new ModConfigSpec.Builder();
        common.translation(key("general")).push("general");
        ANIMATED_HITBOXES =
                common.translation(key("general.animatedHitboxes"))
                        .comment(
                                "Hitboxes follow the animated model (heads, ribcage, arms, hands,"
                                        + " spine). Press F3+B to see them")
                        .define("animatedHitboxes", true);
        common.pop();
        common.translation(key("wither")).push("wither");
        ENABLED =
                common.translation(key("wither.enabled"))
                        .comment("Replace the vanilla Wither")
                        .define("enabled", true);
        MAX_HEALTH =
                common.translation(key("wither.maxHealth"))
                        .comment("Maximum health of the Wither (vanilla 300)")
                        .defineInRange("maxHealth", 768.0, 1.0, 100000.0);
        ARENA =
                common.translation(key("wither.arena"))
                        .comment(
                                "The ground around the Wither slowly rots from its birth on (needs"
                                        + " mobGriefing)")
                        .define("arena", true);
        ARENA_RADIUS =
                common.translation(key("wither.arenaRadius"))
                        .comment("How far the rot spreads, in blocks")
                        .defineInRange("arenaRadius", 26, 10, 48);
        REQUIRE_SPACE =
                common.translation(key("wither.requireSpace"))
                        .comment("Summoning needs a wide open space around the statue")
                        .define("requireSpace", true);
        SPEED =
                common.translation(key("wither.crawlSpeed"))
                        .comment("Crawl speed multiplier")
                        .defineInRange("crawlSpeed", 1.0, 0.1, 4.0);
        CLAW_DAMAGE =
                common.translation(key("wither.clawDamage"))
                        .comment("Damage of a claw strike")
                        .defineInRange("clawDamage", 24.0, 0.0, 500.0);
        SLAM_DAMAGE =
                common.translation(key("wither.slamDamage"))
                        .comment("Fist slam shock wave (falls off with distance)")
                        .defineInRange("slamDamage", 22.0, 0.0, 500.0);
        SLAM_RADIUS =
                common.translation(key("wither.slamRadius"))
                        .comment("Radius of the slam shock wave, in blocks")
                        .defineInRange("slamRadius", 8.0, 1.0, 30.0);
        GRAB_CHANCE =
                common.translation(key("wither.grabAfterClawChance"))
                        .comment(
                                "Chance that a claw which hits closes on its victim (rolled once"
                                        + " per successful claw attack, ground phases)")
                        .defineInRange("grabAfterClawChance", 0.20, 0.0, 1.0);
        LASER =
                common.translation(key("wither.deathLaser"))
                        .comment("One head left, 15% health: the death laser (once per fight)")
                        .define("deathLaser", true);
        LASER_TURN =
                common.translation(key("wither.deathLaserTurnRate"))
                        .comment(
                                "How fast the firing death laser can follow its target (degrees per"
                                        + " tick). Low = easy to run out of")
                        .defineInRange("deathLaserTurnRate", 0.8, 0.0, 10.0);
        LASER_DAMAGE =
                common.translation(key("wither.deathLaserHitDamage"))
                        .comment(
                                "Death laser: damage of the first hit when you are caught in the"
                                    + " beam (magic damage: armour does not help, Protection does)")
                        .defineInRange("deathLaserHitDamage", 6.0, 0.0, 200.0);
        LASER_INTERVAL =
                common.translation(key("wither.deathLaserHitInterval"))
                        .comment(
                                "Death laser: ticks between hits while you stay in the beam (20 = 1"
                                        + " second)")
                        .defineInRange("deathLaserHitInterval", 6, 1, 40);
        LASER_RAMP =
                common.translation(key("wither.deathLaserRamp"))
                        .comment(
                                "Death laser: every further hit without getting out does this much"
                                        + " more (0.35 = +35% of the first hit)")
                        .defineInRange("deathLaserRamp", 0.35, 0.0, 5.0);
        GRAB_DAMAGE =
                common.translation(key("wither.grabDamage"))
                        .comment("Damage when the grabbed victim is slammed into the ground")
                        .defineInRange("grabDamage", 26.0, 0.0, 500.0);
        THROW_STRENGTH =
                common.translation(key("wither.throwStrength"))
                        .comment("How far a grabbed victim is thrown")
                        .defineInRange("throwStrength", 2.4, 0.0, 10.0);
        VOMIT_RADIUS =
                common.translation(key("wither.vomitRadius"))
                        .comment("Radius of the wither poison pool")
                        .defineInRange("vomitRadius", 16.0, 2.0, 40.0);
        VOMIT_TICKS =
                common.translation(key("wither.vomitTicks"))
                        .comment("How long the poison pool stays, in ticks")
                        .defineInRange("vomitTicks", 240, 20, 2400);
        VOMIT_DAMAGE =
                common.translation(key("wither.vomitDamage"))
                        .comment("Damage every 5 ticks inside the stream itself")
                        .defineInRange("vomitDamage", 6.0, 0.0, 500.0);
        DASH_DAMAGE =
                common.translation(key("wither.dashDamage"))
                        .comment("Landing damage of the leap (falls off with distance)")
                        .defineInRange("dashDamage", 26.0, 0.0, 500.0);
        DASH_RADIUS =
                common.translation(key("wither.dashRadius"))
                        .comment("Radius of the leap landing, in blocks")
                        .defineInRange("dashRadius", 7.0, 1.0, 30.0);
        SKULL_INTERVAL =
                common.translation(key("wither.skullInterval"))
                        .comment("Base ticks between skulls per head")
                        .defineInRange("skullInterval", 90, 10, 2000);
        ROSE_CHANCE =
                common.translation(key("wither.roseChance"))
                        .comment("Chance that a skull leaves a wither rose where it lands")
                        .defineInRange("roseChance", 0.05, 0.0, 1.0);
        GHOULS =
                common.translation(key("wither.ghouls"))
                        .comment(
                                "On the ground with two heads left the Wither pulls three ghouls"
                                        + " out of the soul sand")
                        .define("ghouls", true);
        GHOUL_HEALTH =
                common.translation(key("wither.ghoulHealth"))
                        .comment("Health of a ghoul")
                        .defineInRange("ghoulHealth", 40.0, 1.0, 10000.0);
        GHOUL_DAMAGE =
                common.translation(key("wither.ghoulDamage"))
                        .comment("Damage of a ghoul's claws")
                        .defineInRange("ghoulDamage", 8.0, 0.0, 500.0);
        GHOUL_COOLDOWN =
                common.translation(key("wither.ghoulCooldown"))
                        .comment(
                                "Ticks before it calls again. It never does while one of its"
                                        + " ghouls is still up")
                        .defineInRange("ghoulCooldown", 600, 100, 12000);
        common.pop();
        COMMON_SPEC = common.build();
        ModConfigSpec.Builder client = new ModConfigSpec.Builder();
        CAMERA_SHAKE =
                client.translation(key("cameraShake"))
                        .comment("Camera shake strength (0 disables)")
                        .defineInRange("cameraShake", 1.0, 0.0, 3.0);
        PARTICLE_AMOUNT =
                client.translation(key("particleAmount"))
                        .comment("0 = minimal, 1 = normal, 2 = lots")
                        .defineInRange("particleAmount", 1, 0, 2);
        CLIENT_SPEC = client.build();
    }

    private static String key(String path) {
        return EygarsWither.MODID + ".configuration." + path;
    }

    public static double d(ModConfigSpec.DoubleValue v, double def) {
        // The config is not loaded yet during the first ticks of a world, use the default until
        // then.
        return COMMON_SPEC.isLoaded() ? v.get() : def;
    }

    public static int i(ModConfigSpec.IntValue v, int def) {
        return COMMON_SPEC.isLoaded() ? v.get() : def;
    }

    public static boolean b(ModConfigSpec.BooleanValue v, boolean def) {
        return COMMON_SPEC.isLoaded() ? v.get() : def;
    }

    public static double cd(ModConfigSpec.DoubleValue v, double def) {
        return CLIENT_SPEC.isLoaded() ? v.get() : def;
    }

    public static boolean cb(ModConfigSpec.BooleanValue v, boolean def) {
        return CLIENT_SPEC.isLoaded() ? v.get() : def;
    }

    public static int ci(ModConfigSpec.IntValue v, int def) {
        return CLIENT_SPEC.isLoaded() ? v.get() : def;
    }
}
