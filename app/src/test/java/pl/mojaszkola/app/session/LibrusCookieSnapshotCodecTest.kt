package pl.mojaszkola.app.session

import okhttp3.Cookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrusCookieSnapshotCodecTest {
    private val codec = LibrusCookieSnapshotCodec()

    @Test
    fun roundTripPreservesCookieMatchingAttributes() {
        val original = listOf(
            Cookie.Builder().name("host").value("one").hostOnlyDomain("api.librus.pl")
                .path("/OAuth").secure().httpOnly().build(),
            Cookie.Builder().name("shared").value("two").domain("librus.pl")
                .path("/").secure().expiresAt(System.currentTimeMillis() + 60_000).build()
        )

        val restored = codec.decode(codec.encode(original))

        assertEquals(2, restored.size)
        assertTrue(restored[0].hostOnly)
        assertEquals("/OAuth", restored[0].path)
        assertTrue(restored[0].secure)
        assertTrue(restored[0].httpOnly)
        assertFalse(restored[1].hostOnly)
        assertTrue(restored[1].persistent)
        assertEquals(original[1].expiresAt, restored[1].expiresAt)
    }

    @Test
    fun rejectsUnsupportedVersion() {
        val error = runCatching {
            codec.decode("""{"version":2,"cookies":[]}""")
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun skipsExpiredPersistentCookieAndPreservesSessionCookies() {
        val now = 1_000_000L
        val snapshot = codec.encode(
            listOf(
                Cookie.Builder().name("oauth_token").value("short-lived").domain("librus.pl")
                    .expiresAt(now + 1_000).build(),
                Cookie.Builder().name("DZIENNIKSID").value("session-a").domain("librus.pl").build(),
                Cookie.Builder().name("SDZIENNIKSID").value("session-b").domain("librus.pl").build()
            )
        )

        val restored = codec.decode(snapshot, nowMillis = now + 2_000)

        assertEquals(setOf("DZIENNIKSID", "SDZIENNIKSID"), restored.map { it.name }.toSet())
    }

    @Test
    fun describeShowsSessionAndPersistentCookieTtlWithoutValues() {
        val now = 1_000_000L
        val snapshot = codec.encode(
            listOf(
                Cookie.Builder().name("DZIENNIKSID").value("secret-session-value").domain("librus.pl").build(),
                Cookie.Builder().name("SDZIENNIKSID").value("another-secret").domain("librus.pl").build(),
                Cookie.Builder().name("oauth_token").value("secret-oauth-value").domain("librus.pl").expiresAt(now + 840_000).build(),
                Cookie.Builder().name("old_cookie").value("expired-secret").domain("librus.pl").expiresAt(now - 120_000).build()
            )
        )
        val summary = codec.describe(snapshot, now)
        assertEquals("DZIENNIKSID:session,SDZIENNIKSID:session,oauth_token:+840s,old_cookie:-120s", summary)
        assertFalse(summary.contains("secret"))
        assertFalse(summary.contains("librus.pl"))
    }

    @Test
    fun describeReturnsUnparseableForInvalidSnapshot() {
        assertEquals("unparseable", codec.describe("not-json", 1_000L))
    }

    @Test
    fun rejectsCookieOutsideLibrusDomain() {
        val snapshot = """{"version":1,"cookies":[{"name":"x","value":"y","domain":"example.com","hostOnly":false,"path":"/","secure":true,"httpOnly":false,"persistent":false}]}"""

        val error = runCatching { codec.decode(snapshot) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }
}
