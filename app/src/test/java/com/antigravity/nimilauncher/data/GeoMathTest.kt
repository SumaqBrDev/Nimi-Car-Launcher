package com.antigravity.nimilauncher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoMathTest {

    private fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double) =
        GeoMath.distanceMeters(lat1, lon1, lat2, lon2).toDouble()

    @Test
    fun `identical points are zero metres apart`() {
        assertEquals(0.0, distance(40.0, -3.0, 40.0, -3.0), 0.0)
    }

    @Test
    fun `one degree of latitude is about 111 kilometres`() {
        // 111.19 km on the mean-radius sphere; the WGS84 value is 110.57-111.69 km depending on latitude.
        assertEquals(111_195.0, distance(0.0, 0.0, 1.0, 0.0), 50.0)
        assertEquals(111_195.0, distance(40.0, -3.0, 41.0, -3.0), 50.0)
    }

    @Test
    fun `one degree of longitude shrinks with the cosine of the latitude`() {
        assertEquals(111_195.0, distance(0.0, 10.0, 0.0, 11.0), 50.0)
        assertEquals(111_195.0 * 0.5, distance(60.0, 10.0, 60.0, 11.0), 100.0)
    }

    @Test
    fun `distance is symmetric`() {
        assertEquals(
            distance(40.4168, -3.7038, 41.3874, 2.1686),
            distance(41.3874, 2.1686, 40.4168, -3.7038),
            0.001,
        )
    }

    @Test
    fun `Madrid to Barcelona matches the published great-circle distance`() {
        // About 505 km (Puerta del Sol to Placa de Catalunya); the ellipsoidal result is within 0.5%.
        assertEquals(505_000.0, distance(40.4168, -3.7038, 41.3874, 2.1686), 505_000.0 * 0.005)
    }

    @Test
    fun `London to New York matches the published great-circle distance`() {
        // Heathrow to JFK is about 5,540 km.
        assertEquals(5_540_000.0, distance(51.4700, -0.4543, 40.6413, -73.7781), 5_540_000.0 * 0.005)
    }

    @Test
    fun `antipodal points are half the Earth circumference apart`() {
        assertEquals(20_015_087.0, distance(0.0, 0.0, 0.0, 180.0), 1_000.0)
    }

    @Test
    fun `crossing the antimeridian takes the short way round`() {
        assertEquals(111_195.0, distance(0.0, 179.5, 0.0, -179.5), 50.0)
    }
}
