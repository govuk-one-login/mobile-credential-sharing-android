package uk.gov.onelogin.sharing.orchestration.holder.session

import kotlin.test.Test
import kotlin.test.assertEquals
import org.hamcrest.Matcher
import uk.gov.logging.api.v3.MemorisedLogger
import uk.gov.onelogin.sharing.orchestration.holder.session.data.HolderSessionContextStub.holderSessionContextStub
import uk.gov.onelogin.sharing.orchestration.holder.session.matchers.HolderSessionStateMatchers
import uk.gov.onelogin.sharing.orchestration.session.SessionFactoryImplTest
import uk.gov.onelogin.sharing.orchestration.session.StateContainer
import uk.gov.onelogin.sharing.orchestration.session.matchers.StateContainerMatchers

class HolderSessionFactoryImplTest :
    SessionFactoryImplTest<StateContainer<in HolderSessionState>> {

    private val logger = MemorisedLogger()
    override val factory: HolderSessionFactory = HolderSessionFactory(
        logger = logger,
        contextFactory = { holderSessionContextStub }
    )
    override val assertion: Matcher<StateContainer<in HolderSessionState>> =
        StateContainerMatchers.hasCurrentState(HolderSessionStateMatchers.isNotStarted())

    @Test
    fun `creates a session with key material from the context factory`() {
        assertEquals(holderSessionContextStub, factory.create().sessionContext)
    }
}
