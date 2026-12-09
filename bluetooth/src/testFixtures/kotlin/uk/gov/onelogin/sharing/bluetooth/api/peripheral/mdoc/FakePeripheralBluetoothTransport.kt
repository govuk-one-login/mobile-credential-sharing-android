package uk.gov.onelogin.sharing.bluetooth.api.peripheral.mdoc

import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakePeripheralBluetoothTransport(
    initialState: PeripheralBluetoothState = PeripheralBluetoothState.Idle
) : PeripheralBluetoothTransport {
    private val _state = MutableStateFlow(initialState)
    override val state: StateFlow<PeripheralBluetoothState> = _state

    var startCalls = 0
    var stopCalls = 0
    var stopAdvertisingCalls = 0
    var lastStopSendEndCommand: Boolean? = null
    var lastUuid: UUID? = null

    override suspend fun start(serviceUuid: UUID) {
        startCalls++
        lastUuid = serviceUuid
    }

    override suspend fun stop(sendEndCommand: Boolean) {
        stopCalls++
        lastStopSendEndCommand = sendEndCommand
    }

    override suspend fun stopAdvertising() {
        stopAdvertisingCalls++
    }

    fun emitState(state: PeripheralBluetoothState) {
        _state.value = state
    }

    var notifySessionEndCalls = 0

    override suspend fun notifySessionEnd() {
        notifySessionEndCalls++
    }

    var sendMessageResult: Boolean = true
    var sendMessageCalls: Int = 0

    var sendMessageResultDeferred: CompletableDeferred<Boolean>? = null

    override suspend fun sendMessage(data: ByteArray): Boolean {
        sendMessageCalls++
        return sendMessageResultDeferred?.await() ?: sendMessageResult
    }

    override suspend fun reset() {
        startCalls = 0
        stopCalls = 0
        stopAdvertisingCalls = 0
        lastStopSendEndCommand = null
        lastUuid = null
        sendMessageCalls = 0
    }
}
