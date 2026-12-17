package space.webkombinat.MobileWebCamera.camera

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamGeometryTest {

    @Test
    fun rotationFor_backCamera_addsDeviceOrientation() {
        assertEquals(90, StreamGeometry.rotationFor(90, frontFacing = false, deviceOrientation = 0))
        assertEquals(0, StreamGeometry.rotationFor(90, frontFacing = false, deviceOrientation = 270))
        assertEquals(180, StreamGeometry.rotationFor(90, frontFacing = false, deviceOrientation = 90))
    }

    @Test
    fun rotationFor_frontCamera_subtractsDeviceOrientation() {
        assertEquals(270, StreamGeometry.rotationFor(270, frontFacing = true, deviceOrientation = 0))
        assertEquals(180, StreamGeometry.rotationFor(270, frontFacing = true, deviceOrientation = 90))
        assertEquals(0, StreamGeometry.rotationFor(270, frontFacing = true, deviceOrientation = 270))
    }

    @Test
    fun orientationBucket_unknownCurrent_roundsToNearest90() {
        assertEquals(0, StreamGeometry.orientationBucket(10, -1))
        assertEquals(90, StreamGeometry.orientationBucket(80, -1))
        assertEquals(270, StreamGeometry.orientationBucket(300, -1))
        assertEquals(0, StreamGeometry.orientationBucket(350, -1))
    }

    @Test
    fun orientationBucket_smallTilt_keepsCurrent() {
        assertNull(StreamGeometry.orientationBucket(50, 0))
        assertNull(StreamGeometry.orientationBucket(320, 0)) // 0° をまたいでも 40° しか傾いていない
        assertEquals(90, StreamGeometry.orientationBucket(70, 0))
    }

    @Test
    fun orientationFromDisplayRotation_isInverseOfDisplayRotation() {
        assertEquals(0, StreamGeometry.orientationFromDisplayRotation(Surface.ROTATION_0))
        assertEquals(270, StreamGeometry.orientationFromDisplayRotation(Surface.ROTATION_90))
        assertEquals(180, StreamGeometry.orientationFromDisplayRotation(Surface.ROTATION_180))
        assertEquals(90, StreamGeometry.orientationFromDisplayRotation(Surface.ROTATION_270))
    }
}
