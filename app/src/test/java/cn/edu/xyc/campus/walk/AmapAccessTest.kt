package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.Access
import cn.edu.xyc.campus.walk.amap.MapPoint
import cn.edu.xyc.campus.walk.amap.mapAccess
import cn.edu.xyc.campus.walk.amap.validPoint
import org.junit.Assert.*
import org.junit.Test

class AmapAccessTest {
    @Test fun missingKeyWinsEvenIfUserAlreadyConsented() {
        assertEquals(Access.UNCONFIGURED, mapAccess(false, true))
        assertEquals(Access.UNCONFIGURED, mapAccess(false, false))
    }

    @Test fun configuredKeyAloneCannotStartSdk() {
        assertEquals(Access.NEED_CONSENT, mapAccess(true, false))
    }

    @Test fun browsingDoesNotDependOnLocationPermission() {
        assertEquals(Access.ALLOWED, mapAccess(true, true))
    }

    @Test fun badFixCannotMoveTheMapToZeroOrSwappedCoordinates() {
        assertFalse(validPoint(0.0, 0.0))
        assertFalse(validPoint(114.8, 27.3))
        assertFalse(validPoint(Double.NaN, 115.0))
        assertFalse(validPoint(27.0, Double.POSITIVE_INFINITY))
        assertFalse(validPoint(27.0, 181.0))
        assertTrue(validPoint(27.3, 114.8))
    }

    @Test fun copiedPinUsesLongitudeFirstAndSixDecimals() {
        val pin = MapPoint(27.1234563, 114.9876549)
        assertEquals("114.987655, 27.123456", pin.coordinates())
    }
}
