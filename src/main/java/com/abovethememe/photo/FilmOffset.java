package com.abovethememe.photo;

/** The public texture matrix translation is applied after vertex submission. */
public interface FilmOffset {
    int above$photoOffset();
    static int unit(float value) {
        return Math.floorMod(Math.round((value%1f)*FilmUv.UNIT)+FilmUv.UNIT/2,FilmUv.UNIT)-FilmUv.UNIT/2;
    }
}
