package bot.dusk.nativeapp.protocol

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * Minimal RFC 6143 RFB (VNC) client input encoder and WebSocket transport matching
 * `duskbot/server/routes/desktop-viewer.ts` (`/api/desktop-viewer/<target>/websockify`).
 */
object RfbProtocol {
    const val BUTTON_NONE = 0
    const val BUTTON_LEFT = 1
    const val BUTTON_MIDDLE = 2
    const val BUTTON_RIGHT = 4
    const val BUTTON_SCROLL_UP = 8
    const val BUTTON_SCROLL_DOWN = 16

    // Standard X11 keysyms (RFC 6143 §7.5.4)
    const val KEY_BACKSPACE = 0xFF08
    const val KEY_TAB = 0xFF09
    const val KEY_RETURN = 0xFF0D
    const val KEY_ESCAPE = 0xFF1B
    const val KEY_LEFT = 0xFF51
    const val KEY_UP = 0xFF52
    const val KEY_RIGHT = 0xFF53
    const val KEY_DOWN = 0xFF54
    const val KEY_SHIFT_L = 0xFFE1
    const val KEY_CTRL_L = 0xFFE3
    const val KEY_ALT_L = 0xFFE9
    const val KEY_META_L = 0xFFE7

    /** RFB PointerEvent (message-type 5): 6 bytes [5, buttonMask, x_be16, y_be16]. */
    fun encodePointerEvent(buttonMask: Int, x: Int, y: Int): ByteArray =
        ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).apply {
            put(5.toByte())
            put((buttonMask and 0xFF).toByte())
            putShort(x.coerceIn(0, 65535).toShort())
            putShort(y.coerceIn(0, 65535).toShort())
        }.array()

    /** RFB KeyEvent (message-type 4): 8 bytes [4, downFlag, 0, 0, keysym_be32]. */
    fun encodeKeyEvent(down: Boolean, keysym: Int): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).apply {
            put(4.toByte())
            put(if (down) 1.toByte() else 0.toByte())
            putShort(0)
            putInt(keysym)
        }.array()

    /** Maps a Unicode character to its X11 keysym (ASCII/Latin-1 direct, BMP Unicode `0x01000000 | codepoint`). */
    fun charToKeysym(c: Char): Int = when (c) {
        '\n', '\r' -> KEY_RETURN
        '\t' -> KEY_TAB
        '\b' -> KEY_BACKSPACE
        else -> {
            val code = c.code
            if (code in 0x20..0xFF) code else (0x01000000 or code)
        }
    }

    /** Builds the WebSocket URL for `/api/desktop-viewer/<target>/websockify`. */
    fun websockifyUrl(httpBase: String, target: String, serverHandshake: Boolean = false): String {
        val cleanBase = httpBase.trimEnd('/')
        val wsBase = when {
            cleanBase.startsWith("https://") -> "wss://" + cleanBase.removePrefix("https://")
            cleanBase.startsWith("http://") -> "ws://" + cleanBase.removePrefix("http://")
            else -> cleanBase
        }
        val cleanTarget = target.trimStart('/')
        val suffix = if (serverHandshake && cleanTarget.startsWith("vps/")) "?rfb=server" else ""
        return "$wsBase/api/desktop-viewer/$cleanTarget/websockify$suffix"
    }
}

sealed interface RfbStatus {
    data object Disconnected : RfbStatus
    data object Connecting : RfbStatus
    data object Ready : RfbStatus
    data class Failed(val reason: String) : RfbStatus
}

/**
 * Lightweight RFB-over-WebSocket input session for sending pointer, click, scroll, and key events
 * to `/api/desktop-viewer/<target>/websockify`.
 */
class RfbSession(
    private val wsUrl: String,
    private val authToken: String?,
    private val onStatus: (RfbStatus) -> Unit,
) {
    private val http = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private var socket: WebSocket? = null
    @Volatile private var handshakeStage = 0 // 0=version, 1=security, 2=ready

    fun connect() {
        close()
        handshakeStage = 0
        onStatus(RfbStatus.Connecting)
        val reqBuilder = Request.Builder().url(wsUrl)
        if (!authToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $authToken")
        socket = http.newWebSocket(reqBuilder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                // Wait for server RFB version banner ("RFB 003.008\n")
            }

            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                when (handshakeStage) {
                    0 -> {
                        // Reply with RFB 3.8 version banner
                        webSocket.send("RFB 003.008\n".toByteArray().toByteString())
                        handshakeStage = 1
                    }
                    1 -> {
                        // Select security type 1 (None) if offered, then ClientInit (shared = 1)
                        webSocket.send(byteArrayOf(1).toByteString())
                        webSocket.send(byteArrayOf(1).toByteString())
                        handshakeStage = 2
                        onStatus(RfbStatus.Ready)
                    }
                    else -> Unit // Frame pixels continue streaming via /api/computers/frames
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatus(RfbStatus.Failed(t.message ?: "Desktop input connection closed"))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatus(RfbStatus.Disconnected)
            }
        })
    }

    val isReady: Boolean get() = handshakeStage == 2 && socket != null

    fun move(x: Int, y: Int) {
        sendRaw(RfbProtocol.encodePointerEvent(RfbProtocol.BUTTON_NONE, x, y))
    }

    fun click(x: Int, y: Int, right: Boolean = false) {
        val mask = if (right) RfbProtocol.BUTTON_RIGHT else RfbProtocol.BUTTON_LEFT
        sendRaw(RfbProtocol.encodePointerEvent(mask, x, y))
        sendRaw(RfbProtocol.encodePointerEvent(RfbProtocol.BUTTON_NONE, x, y))
    }

    fun scroll(x: Int, y: Int, up: Boolean) {
        val mask = if (up) RfbProtocol.BUTTON_SCROLL_UP else RfbProtocol.BUTTON_SCROLL_DOWN
        sendRaw(RfbProtocol.encodePointerEvent(mask, x, y))
        sendRaw(RfbProtocol.encodePointerEvent(RfbProtocol.BUTTON_NONE, x, y))
    }

    fun pressKey(keysym: Int, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false) {
        if (ctrl) sendRaw(RfbProtocol.encodeKeyEvent(true, RfbProtocol.KEY_CTRL_L))
        if (alt) sendRaw(RfbProtocol.encodeKeyEvent(true, RfbProtocol.KEY_ALT_L))
        if (shift) sendRaw(RfbProtocol.encodeKeyEvent(true, RfbProtocol.KEY_SHIFT_L))
        sendRaw(RfbProtocol.encodeKeyEvent(true, keysym))
        sendRaw(RfbProtocol.encodeKeyEvent(false, keysym))
        if (shift) sendRaw(RfbProtocol.encodeKeyEvent(false, RfbProtocol.KEY_SHIFT_L))
        if (alt) sendRaw(RfbProtocol.encodeKeyEvent(false, RfbProtocol.KEY_ALT_L))
        if (ctrl) sendRaw(RfbProtocol.encodeKeyEvent(false, RfbProtocol.KEY_CTRL_L))
    }

    fun typeText(text: String) {
        text.forEach { ch -> pressKey(RfbProtocol.charToKeysym(ch)) }
    }

    private fun sendRaw(bytes: ByteArray) {
        if (!isReady) return
        socket?.send(bytes.toByteString())
    }

    fun close() {
        handshakeStage = 0
        runCatching { socket?.close(1000, "closed") }
        socket = null
    }
}
