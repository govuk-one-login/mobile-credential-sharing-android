package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.cryptoService.FakeSessionSecurity
import uk.gov.onelogin.sharing.cryptoService.engagement.Engagement
import uk.gov.onelogin.sharing.cryptoService.engagement.FakeEngagementGenerator

class HolderSessionContextFactoryTest {
    private val engagementGenerator = FakeEngagementGenerator("engagement")
    private val contextFactory = HolderSessionContextFactory(
        logger = MemorisedLogger(),
        sessionSecurity = FakeSessionSecurity(),
        engagementGenerator = engagementGenerator
    )

    @Test
    fun `creates a context with a key pair, engagement, and QR code`() {
        val ctx = contextFactory.create()

        assertNotNull(ctx.keyPair)
        assertEquals("engagement", ctx.engagement)
        assertEquals("${Engagement.QR_CODE_SCHEME}engagement", ctx.qrCode)
    }

    @Test
    fun `builds the engagement from the context session UUID`() {
        val ctx = contextFactory.create()
        assertEquals(ctx.sessionUuid, engagementGenerator.uuid)
    }

    @Test
    fun `each context gets its own session UUID and key pair`() {
        val first = contextFactory.create()
        val second = contextFactory.create()

        assertNotEquals(first.sessionUuid, second.sessionUuid)
        assertNotSame(first.keyPair, second.keyPair)
    }
}
