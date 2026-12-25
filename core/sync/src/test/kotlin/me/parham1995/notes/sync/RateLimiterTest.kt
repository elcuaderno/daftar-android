package me.parham1995.notes.sync

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Test

/** The pace, by what GitHub's headers say is left of the hour. */
class RateLimiterTest {
    private val slept = mutableListOf<Long>()
    private val limiter = RateLimiter(nanoTime = { 0L }, sleep = { slept += it })

    private fun answer(
        limit: Int,
        remaining: Int,
    ) = Response
        .Builder()
        .request(Request.Builder().url("https://api.github.com/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .header("x-ratelimit-limit", "$limit")
        .header("x-ratelimit-remaining", "$remaining")
        .header("x-ratelimit-reset", "${System.currentTimeMillis() / 1000 + HOUR}")
        .build()

    @Test
    fun `the last of a token's requests are spread over what is left of the hour`() =
        runTest {
            limiter.observe(answer(limit = 5_000, remaining = 36))
            limiter.acquire()

            // A hundred seconds each, give or take the clock moving under the test.
            assertThat(slept.single()).isAtLeast(95_000L)
        }

    @Test
    fun `sixty an hour without a token is not low from the first request`() =
        runTest {
            limiter.observe(answer(limit = 60, remaining = 59))
            limiter.acquire()
            limiter.observe(answer(limit = 60, remaining = 5))
            limiter.acquire()

            // Only the ordinary tenth of a second between two requests.
            assertThat(slept).containsExactly(100L)
        }

    private companion object {
        const val HOUR = 3_600
    }
}
