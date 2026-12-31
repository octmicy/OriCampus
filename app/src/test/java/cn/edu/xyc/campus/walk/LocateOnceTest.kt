package cn.edu.xyc.campus.walk

import cn.edu.xyc.campus.walk.amap.LocateOnceRequests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocateOnceTest {
    private var prompts = 0
    private var closed = 0
    private val attempts = mutableListOf<LocateOnceRequests.Request>()
    private val requests = LocateOnceRequests { request ->
        attempts += request
        request.cleanup = { closed++ }
    }

    private fun click(granted: Boolean = false) = requests.click(granted) { prompts++ }

    @Test fun permissionResultBeforeResumeWaitsAndRunsOnlyOnce() {
        click()
        assertEquals(0, prompts)
        requests.resume()
        click()
        click()
        assertEquals(1, prompts)
        requests.pause()
        requests.permissionResult()
        assertTrue(attempts.isEmpty())
        requests.resume()
        requests.permissionResult()
        click(granted = true)
        assertEquals(1, attempts.size)
    }

    @Test fun resumeBeforePermissionResultDoesNotStartEarly() {
        requests.resume()
        click()
        requests.pause()
        requests.resume()
        assertTrue(attempts.isEmpty())
        requests.permissionResult()
        assertEquals(1, attempts.size)
    }

    @Test fun stopDiscardsPermissionResultInEitherOrder() {
        requests.resume()
        click()
        requests.pause()
        requests.permissionResult()
        requests.stop()
        requests.resume()
        click()
        requests.pause()
        requests.stop()
        requests.permissionResult()
        requests.resume()
        assertEquals(2, prompts)
        assertTrue(attempts.isEmpty())
    }

    @Test fun newGrantedClickAfterStopDoesNotWaitForOldPermissionCallback() {
        requests.resume()
        click()
        requests.stop()
        requests.resume()
        click(granted = true)
        assertEquals(1, attempts.size)
        requests.permissionResult()
        assertEquals(1, attempts.size)
        assertTrue(attempts.single().finish())
    }

    @Test fun pauseClosesOnceAndStaleCallbackCannotFinishNextRequest() {
        requests.resume()
        click(granted = true)
        val first = attempts.single()
        requests.pause()
        requests.stop()
        assertEquals(1, closed)
        requests.resume()
        assertEquals(1, attempts.size)
        click(granted = true)
        assertEquals(0, prompts)
        assertFalse(first.finish())
        assertEquals(1, closed)
        val second = attempts.last()
        assertTrue(second.finish())
        assertFalse(second.finish())
        assertEquals(2, closed)
    }
}
