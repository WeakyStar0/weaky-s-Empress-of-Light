package com.weakystar.theempress.entity;

public enum Tier {
    CLASSIC,
    EXPERT,
    MASTER;

    /** Expert and Master fire more projectiles and wait less between attacks. */
    public boolean expertBehavior() {
        return this != CLASSIC;
    }
}
