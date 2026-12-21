package com.band6.gnav.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleMapsLinkParserTest {

    @Test
    fun parsesExactPin3d4dOverViewportAtCoords() {
        val url = "https://www.google.com/maps/place/H%E1%BB%93+Ho%C3%A0n+Ki%E1%BA%BFm/@21.0290,105.8500,17z/data=!3m1!4b1!4m6!3m5!1s0x31!8m2!3d21.028511!4d105.852002"
        val parsed = GoogleMapsLinkParser.parseSharedText(url)
        assertNotNull(parsed.coordinates)
        assertEquals(21.028511, parsed.coordinates!!.lat, 0.00001)
        assertEquals(105.852002, parsed.coordinates!!.lng, 0.00001)
        assertEquals("Hồ Hoàn Kiếm", parsed.label)
        assertNull(parsed.urlToExpand)
    }

    @Test
    fun parsesViewportAtCoords() {
        val url = "https://www.google.com/maps/@21.01234,105.81234,16z"
        val parsed = GoogleMapsLinkParser.parseSharedText(url)
        assertNotNull(parsed.coordinates)
        assertEquals(21.01234, parsed.coordinates!!.lat, 0.00001)
        assertEquals(105.81234, parsed.coordinates!!.lng, 0.00001)
    }

    @Test
    fun parsesQueryCoordsAndEncodedComma() {
        val url = "https://maps.google.com/?q=10.772540%2C106.698020"
        val parsed = GoogleMapsLinkParser.parseSharedText(url, subject = "Chợ Bến Thành")
        assertNotNull(parsed.coordinates)
        assertEquals(10.772540, parsed.coordinates!!.lat, 0.00001)
        assertEquals(106.698020, parsed.coordinates!!.lng, 0.00001)
        assertEquals("Chợ Bến Thành", parsed.label)
    }

    @Test
    fun parsesGeoUriWithLabel() {
        val uri = "geo:21.0333,105.8500?q=21.0333,105.8500(C%C3%A0+ph%C3%AA+Gi%E1%BA%A3ng)"
        val parsed = GoogleMapsLinkParser.parseSharedText(uri)
        assertNotNull(parsed.coordinates)
        assertEquals(21.0333, parsed.coordinates!!.lat, 0.00001)
        assertEquals(105.8500, parsed.coordinates!!.lng, 0.00001)
        assertEquals("Cà phê Giảng", parsed.label)
    }

    @Test
    fun parsesRawCoords() {
        val parsed = GoogleMapsLinkParser.parseSharedText("21.0285, 105.8542")
        assertNotNull(parsed.coordinates)
        assertEquals(21.0285, parsed.coordinates!!.lat, 0.00001)
        assertEquals(105.8542, parsed.coordinates!!.lng, 0.00001)
    }

    @Test
    fun detectsShortGoogleMapsUrlAndExtractsPlaceText() {
        val shared = "Phở Thìn Lò Đúc\nhttps://maps.app.goo.gl/AbCdEf123456"
        val parsed = GoogleMapsLinkParser.parseSharedText(shared)
        assertNull(parsed.coordinates)
        assertEquals("https://maps.app.goo.gl/AbCdEf123456", parsed.urlToExpand)
        assertEquals("Phở Thìn Lò Đúc", parsed.label)
    }
}
