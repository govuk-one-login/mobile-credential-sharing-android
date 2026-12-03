package uk.gov.onelogin.sharing.bluetooth.internal.peripheral

import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerEvent
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.GattServerManager
import uk.gov.onelogin.sharing.bluetooth.api.peripheral.SessionEndStateQueued
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates.NOTIFY_CLIENT_FAILED
import uk.gov.onelogin.sharing.bluetooth.internal.core.SessionEndStates.SUCCESS

class FakeGattServerManager : GattServerManager {
    private val _events = MutableSharedFlow<GattServerEvent>()
    override val events: SharedFlow<GattServerEvent> = _events

    var openCalls = 0
    var closeCalls = 0
    var disconnectCalls = 0
    var notifySessionEndCalls = 0
    var notifySessionEnd: Boolean = true
    var sendMessageResult: Boolean = true
    val sentMessages = mutableListOf<ByteArray>()

    override fun open(serviceUuid: UUID) {
        openCalls++
    }

    override fun cancelCurrentConnection() {
        disconnectCalls++
    }

    override fun notifySessionEnd(): SessionEndStateQueued {
        notifySessionEndCalls++
        return if (notifySessionEnd) {
            _events.tryEmit(GattServerEvent.SessionEnd(SUCCESS))
            SessionEndStateQueued.Success
        } else {
            _events.tryEmit(
                GattServerEvent.SessionEnd(NOTIFY_CLIENT_FAILED)
            )
            SessionEndStateQueued.Success
        }
    }

    override suspend fun sendMessage(data: ByteArray): Boolean {
        sentMessages.add(data)
        return sendMessageResult
    }

    override fun close() {
        closeCalls++
    }

    suspend fun emitEvent(event: GattServerEvent) {
        _events.emit(event)
    }
}
