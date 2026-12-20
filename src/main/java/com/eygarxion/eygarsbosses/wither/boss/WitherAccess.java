package com.eygarxion.eygarsbosses.wither.boss;

/** Duck interface implemented on WitherBoss by WitherBossMixin. */
public interface WitherAccess {
    WitherBrain eygarsWither$brain();

    /** animated hitboxes (both sides); null while the parts are off */
    WitherHitboxes eygarsWither$hitboxes();

    WitherPart[] eygarsWither$parts();
}
