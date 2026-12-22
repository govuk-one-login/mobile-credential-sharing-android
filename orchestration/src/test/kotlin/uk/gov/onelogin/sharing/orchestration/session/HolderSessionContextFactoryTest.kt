package uk.gov.onelogin.sharing.orchestration.session

import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.cryptoService.FakeSessionSecurity
import uk.gov.onelogin.sharing.cryptoService.engagement.Engagement
import uk.gov.onelogin.sharing.cryptoService.engagement.FakeEngagementGenerator
import uk.gov.onelogin.sharing.orchestration.holder.session.HolderSessionContextFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame

class HolderSessionContextFactoryTest {
    private val engagementGenerator = FakeEngagementGenerator("engagement")
    private val factory = HolderSessionContextFactory(
        logger = MemorisedLogger(),
        sessionSecurity = FakeSessionSecurity(),
        engagementGenerator = engagementGenerator
    )

    @Test
    fun `creates a context with a key pair, engagement, and QR code`() {
        val ctx = factory.create()

        assertNotNull(ctx.keyPair)
        assertEquals("engagement", ctx.engagement)
        assertEquals("${Engagement.QR_CODE_SCHEME}engagement", ctx.qrCode)
    }

    @Test
    fun `builds the engagement from the context session UUID`() {
        val ctx = factory.create()
        assertEquals(ctx.sessionUuid, engagementGenerator.uuid)
    }

    @Test
    fun `each context gets its own session UUID and key pair`() {
        val first = factory.create()
        val second = factory.create()

        assertNotEquals(first.sessionUuid, second.sessionUuid)
        assertNotSame(first.keyPair, second.keyPair)
    }
}
