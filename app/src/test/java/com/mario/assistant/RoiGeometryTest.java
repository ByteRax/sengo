package com.mario.assistant;

import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.RoiGeometry;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoiGeometryTest {
    @Test public void ratiosClampToScreenAndRoundPixels() {
        Bounds roi = RoiGeometry.fromRatios(101, 200, -0.5, 0.125, 1.2, 0.755);
        assertEquals(0, roi.left);
        assertEquals(25, roi.top);
        assertEquals(101, roi.right);
        assertEquals(151, roi.bottom);
    }

    @Test public void invalidDimensionsOrRatiosYieldEmptyBounds() {
        assertTrue(RoiGeometry.fromRatios(0, 200, 0, 0, 1, 1).isEmpty());
        assertTrue(RoiGeometry.fromRatios(100, 200, Double.NaN, 0, 1, 1).isEmpty());
        assertTrue(RoiGeometry.fromRatios(100, 200, 0.8, 0, 0.2, 1).isEmpty());
    }

    @Test public void mapsScaledLocalCoordinatesWithRoiOffset() {
        Bounds result = RoiGeometry.toScreen(new Bounds(3, 5, 21, 31),
                new Bounds(100, 200, 300, 400), 0.5);
        assertEquals(106, result.left);
        assertEquals(210, result.top);
        assertEquals(142, result.right);
        assertEquals(262, result.bottom);
        Bounds rounded = RoiGeometry.toScreen(new Bounds(1, 2, 3, 4),
                new Bounds(10, 20, 100, 100), 0.6);
        assertEquals(12, rounded.left);
        assertEquals(23, rounded.top);
        assertEquals(15, rounded.right);
        assertEquals(27, rounded.bottom);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidScale() {
        RoiGeometry.toScreen(new Bounds(0, 0, 1, 1), new Bounds(0, 0, 1, 1), 0);
    }
}
