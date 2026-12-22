package com.abovethememe.photo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PhotoWeatherGridTest {
    @Test void eachWeatherColumnHasItsOwnHeightAndLight() {
        for (int r=3;r<=10;r++) {
            var grid=new PhotoSky.WeatherGrid(r);
            int width=2*r+1;
            assertEquals(width*width,grid.surfaces.length);
            assertEquals(grid.surfaces.length,grid.lights.length);
            for (int tile=0;tile<grid.surfaces.length;tile++) {
                int x=grid.x(tile,131082)-131082;
                int z=grid.z(tile,-17)+17;
                assertTrue(Math.abs(x)<=r && Math.abs(z)<=r);
                assertEquals(tile,(z+r)*width+(x+r));
                grid.surfaces[tile]=x;
                grid.lights[tile]=z;
            }
            // Center of the tenth row south was index 370 in a 361-cell cache.
            int edge=(width-1)*width+r;
            assertEquals(0,grid.surfaces[edge]);
            assertEquals(r,grid.lights[edge]);
        }
    }

    @Test void changingDistanceOrWeatherWhilePausedRefreshesBothBuffers() {
        var grid=new PhotoSky.WeatherGrid(10);
        int[] rain={0,0,1},snow={0,0,2};
        assertTrue(grid.refresh(12,4,5,6,rain));
        assertFalse(grid.refresh(12,4,5,6,rain.clone()));
        assertTrue(grid.refresh(12,4,5,6,snow));
        assertTrue(grid.refresh(12,4,6,6,snow));
        assertTrue(grid.refresh(13,4,6,6,snow));
        assertTrue(new PhotoSky.WeatherGrid(3).refresh(13,4,6,6,snow));
    }
}
