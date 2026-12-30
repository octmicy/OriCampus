package cn.edu.xyc.campus

import cn.edu.xyc.campus.data.remote.LibraryAuth
import cn.edu.xyc.campus.data.remote.LibraryAuthInvalidException
import cn.edu.xyc.campus.data.remote.LibraryCredentialProtocol
import cn.edu.xyc.campus.data.remote.LibrarySchemaException
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LibraryCredentialTest {

    private fun jwt(payload: String): String {
        val enc = Base64.getUrlEncoder().withoutPadding()
        return enc.encodeToString("{\"alg\":\"HS512\"}".toByteArray()) + "." +
            enc.encodeToString(payload.toByteArray()) + ".signature"
    }

    private fun pngDataUrl(): String {
        val magic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        return LibraryCredentialProtocol.PNG_DATA_PREFIX +
            Base64.getEncoder().encodeToString(magic)
    }

    @Test
    fun jwtExpiryIsReadFromPayload() {
        val token = jwt("{\"exp\":1798723548,\"created\":1798637148,\"sub\":\"fixture\"}")
        assertEquals(1798723548L, LibraryCredentialProtocol.parseJwtExpirySeconds(token))
        assertNull(LibraryCredentialProtocol.parseJwtExpirySeconds("not-a-jwt"))
        assertNull(LibraryCredentialProtocol.parseJwtExpirySeconds("a.b"))
    }

    @Test
    fun authIsRejectedNearLocalExpiry() {
        val auth = LibraryAuth("token", "jwtOpacAuth", 2_000L)
        assertFalse(auth.isUsableAt(1_980L))
        assertTrue(auth.isUsableAt(1_900L))
        assertFalse(auth.copy(headerName = "").isUsableAt(1_900L))
    }

    @Test
    fun cookieHeaderExtractsDynamicHeaderName() {
        val token = jwt("{\"exp\":1798723548}")
        val auth = LibraryCredentialProtocol.parseLibraryAuthCookies(
            "SESSION=fixture; jwt=$token; jwtHeader=jwtOpacAuth; route=fixture",
        )
        assertNotNull(auth)
        assertEquals(token, auth!!.jwt)
        assertEquals("jwtOpacAuth", auth.headerName)
        assertEquals(1798723548L, auth.expiresAtSec)
        assertNull(LibraryCredentialProtocol.parseLibraryAuthCookies("jwt=$token; route=fixture"))
        assertNull(LibraryCredentialProtocol.parseLibraryAuthCookies(null))
    }

    @Test
    fun nativeRequestUsesDynamicHeaderAndNeverBearer() {
        val req = LibraryCredentialProtocol.buildCredentialRequest(
            LibraryAuth("fixture-jwt", "X-Dynamic-Auth", 1798723548L),
        )
        assertEquals("POST", req.method)
        assertEquals(LibraryCredentialProtocol.CODE_URL, req.url.toString())
        assertEquals("fixture-jwt", req.header("X-Dynamic-Auth"))
        assertNull(req.header("Authorization"))
        assertEquals("application/json", req.body?.contentType()?.toString()?.substringBefore(';'))
    }

    @Test
    fun successfulPayloadProducesPngUrls() {
        val root = JSONObject()
            .put("success", true)
            .put("errCode", 80000)
            .put(
                "data",
                JSONObject()
                    .put("name", "测试姓名")
                    .put("qrCode", pngDataUrl())
                    .put("odCode", pngDataUrl())
                    .put("userBarcodeDyn", "1234567890"),
            )
        val payload = LibraryCredentialProtocol.parseCredentialResponse(root.toString())
        assertEquals("测试姓名", payload.name)
        assertEquals("1234567890", payload.barcodeText)
        assertTrue(payload.qrDataUrl.startsWith(LibraryCredentialProtocol.PNG_DATA_PREFIX))
        assertArrayEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3),
            LibraryCredentialProtocol.decodePngDataUrl(payload.qrDataUrl),
        )
    }

    @Test(expected = LibraryAuthInvalidException::class)
    fun successTrueWithNullDataIsAuthFailure() {
        LibraryCredentialProtocol.parseCredentialResponse(
            "{\"success\":true,\"errCode\":80000,\"data\":null}",
        )
    }

    @Test(expected = LibraryAuthInvalidException::class)
    fun businessRejectionIsAuthFailure() {
        LibraryCredentialProtocol.parseCredentialResponse("{\"success\":false,\"errCode\":401}")
    }

    @Test(expected = LibrarySchemaException::class)
    fun missingImageDataIsSchemaFailure() {
        LibraryCredentialProtocol.parseCredentialResponse(
            "{\"success\":true,\"data\":{\"name\":\"fixture\",\"qrCode\":\"\",\"odCode\":\"\"}}",
        )
    }

    @Test(expected = LibrarySchemaException::class)
    fun nonPngPayloadIsRejected() {
        LibraryCredentialProtocol.decodePngDataUrl(
            LibraryCredentialProtocol.PNG_DATA_PREFIX + Base64.getEncoder().encodeToString("not-png".toByteArray()),
        )
    }
}
