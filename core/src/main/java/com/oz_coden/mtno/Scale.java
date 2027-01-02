package com.oz_coden.mtno;

/** Numeric rules for grades and energy. No world, registry or clock access. */
public final class Scale {
    private Scale() {}
    private static final int[] COPIES={1,9,81,729,6561,59049,531441,4782969,43046721,387420489};

    public static int copies(int compression) {
        if (compression < 0 || compression >= COPIES.length) throw new IllegalArgumentException("compression");
        return COPIES[compression];
    }
    public static String prefix(int compression) {
        return compression == 0 ? "" : "c" + compression + "_";
    }
    public static long cellUnits(boolean shared, int tier, int compression) {
        if (tier < 1 || tier > 7) throw new IllegalArgumentException("tier");
        return ((shared ? 4096L : 1024L) << (tier - 1)) * copies(compression);
    }
    public static long rating(Kind kind, int tier, int compression) {
        long base = switch (kind) {
            case GENERATOR -> 4;
            case FIRE -> 40;
            case SOLAR -> 12;
            case WIND, BIO -> 32;
            case HYDRO -> 16;
            case THERMAL -> 64;
            case XP -> 128;
            default -> 0;
        };
        return base / 4 * copies(compression) * Tuning.quarters(tier);
    }
    public static long environment(Kind kind, long peak, int height, boolean sky,
                                   boolean day, boolean rain, boolean thunder) {
        if (!sky) return 0;
        if (kind == Kind.WIND) return peak * Math.max(4, Math.min(32, height / 8)) / 32;
        if (kind != Kind.SOLAR || !day) return 0;
        return thunder ? peak / 4 : rain ? peak / 2 : peak;
    }
    public static int fuelMultiplier(Kind kind, int tier) {
        return kind == Kind.HYDRO ? 10 : 10 + 2 * (tier - 1);
    }
    public static long fluidRate(Kind kind, int tier) {
        return switch (kind) {
            case FIRE -> 20L * fuelMultiplier(kind, tier);
            case XP -> 10;
            case HYDRO -> 16;
            default -> throw new IllegalArgumentException("Not a fluid generator");
        };
    }
}
