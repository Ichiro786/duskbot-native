package bot.dusk.nativeapp.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import bot.dusk.nativeapp.protocol.*
import bot.dusk.nativeapp.ui.common.DialogAction
import bot.dusk.nativeapp.ui.common.GlassDialog
import bot.dusk.nativeapp.ui.common.SecretField
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

// Scoped to the navigation entry. Only the authorization request survives rotation.
internal class ReturnSession : ViewModel() {
    var client by mutableStateOf<WorkspaceClient?>(null)
    private var operation: kotlinx.coroutines.Job? = null
    var name = ""
    var provider: SignIn? = null
    var composio = false
    var flow by mutableStateOf<McpSignInState?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var opened = false

    fun start(client: WorkspaceClient, name: String, initial: McpSignInState? = null,
              provider: SignIn? = null, composio: Boolean = false) {
        if (busy || flow?.terminal == false) return
        this.client = client
        this.name = name
        this.provider = provider
        this.composio = composio
        opened = false
        error = null
        flow = initial
        if (initial != null) return
        busy = true
        operation = viewModelScope.launch {
            try {
                val next = if (provider == null) client.startMcpSignIn(name) else {
                    val f = checkNotNull(client.startSignIn(name))
                    McpSignInState(f.flowId, f.phase, f.url, null, true, f.expiresAt)
                }
                if (isActive) flow = next
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (isActive) flow = McpSignInState(null, "failed", null, null) }
            finally { if (isActive) busy = false }
        }
    }

    fun close() {
        operation?.cancel()
        busy = false
        val f = flow
        val id = f?.flowId
        val owner = client ?: return
        val target = name
        val mcp = provider == null
        flow = null
        client = null
        if (id != null && f?.terminal == false) viewModelScope.launch {
            runCatching { if (mcp) owner.cancelMcpSignIn(target, id) else owner.cancelSignIn(target, id) }
        }
    }

    fun finish(value: String) {
        val f = flow ?: return
        val owner = client ?: return
        if (busy || f.terminal) return
        val auth = SignInFlow(f.phase, f.flowId, f.url, null, null)
        val allowCode = provider == SignIn.PasteCode
        val valid = if (provider == null) validCallback(f.url, value, requireState = true)
            else validProviderReturn(auth, value, allowCode)
        if (!valid) {
            error = "That response doesn’t match this sign-in. Copy it again from the browser."
            return
        }
        busy = true
        error = null
        operation = viewModelScope.launch {
            try {
                val next = if (provider == null) owner.completeMcpSignIn(name, f, value) else {
                    owner.finishSignIn(name, auth, value, allowCode)
                    f.copy(phase = "succeeded")
                }
                if (isActive) flow = next
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (isActive) error = "Couldn’t finish. Check the response or cancel and start again." }
            finally { if (isActive) busy = false }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
internal fun signInReturnDialog(client: WorkspaceClient?, success: (ReturnSession) -> Unit): ReturnSession {
    val session = viewModel<ReturnSession>()
    val f = session.flow
    if (session.client !== client || client == null) {
        if (session.client != null) LaunchedEffect(client) { session.close() }
        return session
    }
    if (f == null) {
        if (session.busy) GlassDialog("Starting sign-in…", session::close, DialogAction("Cancel", onClick = session::close)) { LinearProgressIndicator() }
        return session
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var input by remember(f) { mutableStateOf("") }
    val busy = session.busy
    val id = f.flowId
    val deadline = remember(f) { runCatching { Instant.parse(f.expiresAt).toEpochMilli() }.getOrNull() }
    var now by remember(f) { mutableLongStateOf(System.currentTimeMillis()) }
    fun open() {
        if (!safeAuthorizationUrl(f.url) || runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(requireNotNull(f.url))))
            }.isFailure) session.error = "Couldn’t open the sign-in page."
    }
    LaunchedEffect(f, busy) {
        if (f.terminal || busy) return@LaunchedEffect
        if (id.isNullOrBlank() || !safeAuthorizationUrl(f.url)) {
            session.flow = f.copy(phase = "failed")
            return@LaunchedEffect
        }
        if (!session.opened) { session.opened = true; open() }
        var poll = true
        val retrying = "Can’t check sign-in yet. Retrying…"
        while (true) {
            delay(2_000)
            now = System.currentTimeMillis()
            if (deadline != null && now >= deadline) {
                session.flow = f.copy(phase = "expired")
                break
            }
            if (!poll) continue
            val phase = try {
                if (session.provider == null) client.mcpSignInStatus(session.name, id).phase
                else client.signInStatus(session.name, id)?.phase
            } catch (e: CancellationException) { throw e }
            catch (e: HttpError) {
                if (e.status == 404 && session.provider != null) {
                    // Manual providers may have no status endpoint.
                    poll = false
                    continue
                }
                if (e.status in listOf(401, 403, 404)) "failed" else null
            }
            catch (_: Exception) { null }
            if (phase == null) {
                if (session.error == null) session.error = retrying
                continue
            }
            if (session.error == retrying) session.error = null
            val next = f.copy(phase = phase)
            if (next.terminal && session.flow === f && !session.busy) {
                session.flow = next
                break
            }
        }
    }
    val done = f.phase == "succeeded"
    val close = {
        input = ""
        session.close()
        if (done) success(session)
    }
    GlassDialog("Sign in · ${session.name}", close,
        confirm = when {
            done -> DialogAction(if (session.composio) "Continue" else "Done", onClick = close)
            f.terminal -> DialogAction("Retry") {
                session.start(client, session.name, provider = session.provider, composio = session.composio)
            }
            f.canPaste -> DialogAction("Finish", enabled = !busy && input.isNotBlank()) {
                val response = input.trim()
                input = ""
                session.finish(response)
            }
            else -> DialogAction("Open page", onClick = ::open)
        },
        dismiss = if (done) null else DialogAction("Cancel", enabled = !busy, onClick = close),
        tag = "signIn.return", dismissible = !busy, scrollBody = true,
    ) {
        when {
            done -> Text("Signed in successfully.")
            f.terminal -> Text(when (f.phase) {
                "expired" -> "Sign-in expired. Start again for a new link."
                "cancelled" -> "Sign-in cancelled."
                else -> "Sign-in failed. Check your connection and try again."
            })
            busy -> { Text("Finishing sign-in…"); LinearProgressIndicator() }
            else -> {
                Text("Finish signing in with your browser, then return here.")
                if (f.canPaste) {
                    val code = session.provider == SignIn.PasteCode
                    Text(if (code) "Paste the code shown or the full return URL."
                        else "If localhost or 127.0.0.1 won’t load, copy the full URL from the browser address bar and paste it here.")
                    fun change(value: String) {
                        input = value.takeIf { it.length <= MAX_RETURN_LENGTH }.orEmpty()
                        session.error = if (value.length > MAX_RETURN_LENGTH) "Response too long." else null
                    }
                    SecretField(input, ::change, if (code) "Code or return URL" else "Return URL")
                    TextButton(onClick = { change(runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()) }) { Text("Paste from clipboard") }
                    TextButton(onClick = ::open) { Text("Open page again") }
                }
                deadline?.let { Text("Expires in ${((it - now) / 1000).coerceAtLeast(0)} seconds") }
                session.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                LinearProgressIndicator()
            }
        }
    }
    return session
}
