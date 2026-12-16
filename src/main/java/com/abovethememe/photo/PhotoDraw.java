package com.abovethememe.photo;

/** A render-only pose for detached replay actors. Never invoke item use, fire, or release callbacks. */
public interface PhotoDraw {
    void above$photoDraw(boolean offhand,int ticks);
}
