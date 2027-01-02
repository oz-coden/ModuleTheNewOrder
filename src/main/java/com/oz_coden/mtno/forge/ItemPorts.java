package com.oz_coden.mtno.forge;

import net.minecraft.core.Direction;

/** Twelve bits for six machine-relative faces, one bit for active pushing.
 * The complete snapshot fits in a signed 16-bit menu data slot. */
final class ItemPorts {
    static final int CLOSED = 0, INPUT = 1, OUTPUT = 2, BOTH = INPUT | OUTPUT;
    static final int AUTO = 1 << 12;
    static final int MASK = (AUTO << 1) - 1;
    static final int DEFAULT = 0x555 ^ ((INPUT ^ OUTPUT) << (2 * Face.BOTTOM.ordinal()));

    // Stable order for saved data. Left and right are viewed from in front.
    enum Face {
        TOP, LEFT, FRONT, RIGHT, BOTTOM, BACK;

        Direction side(Direction front) {
            return switch (this) {
                case TOP -> Direction.UP;
                case LEFT -> front.getClockWise();
                case FRONT -> front;
                case RIGHT -> front.getCounterClockWise();
                case BOTTOM -> Direction.DOWN;
                case BACK -> front.getOpposite();
            };
        }

        static Face of(Direction front, Direction worldSide) {
            if (worldSide == Direction.UP) return TOP;
            if (worldSide == Direction.DOWN) return BOTTOM;
            if (worldSide == front) return FRONT;
            if (worldSide == front.getOpposite()) return BACK;
            return worldSide == front.getClockWise() ? LEFT : RIGHT;
        }
    }

    static final Face[] FACES = Face.values();
    static final int TOGGLE = 1, RESET = 2, NEXT = 3, PREVIOUS = NEXT + 6;

    static int mode(int ports, Face face) {
        return (ports >>> (2 * face.ordinal())) & BOTH;
    }

    static int update(int ports, int button) {
        if (button == TOGGLE) return ports ^ AUTO;
        if (button == RESET) return DEFAULT;
        if (button < NEXT || button >= PREVIOUS + FACES.length) return ports;
        boolean reverse = button >= PREVIOUS;
        int offset = button - (reverse ? PREVIOUS : NEXT);
        int shift = 2 * offset;
        int newMode = (mode(ports, FACES[offset]) + (reverse ? -1 : 1)) & BOTH;
        return (ports & ~(BOTH << shift)) | (newMode << shift);
    }

    private ItemPorts() {}
}
