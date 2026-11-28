package net.prototux.aare.adb

import io.github.muntashirakon.adb.AdbStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * An ADB `shell:` stream seen as a [Process], so the root helper's starter (RootHandover) can run
 * the same command as the shell user without knowing the difference. The shell merges stderr into
 * stdout, so [getErrorStream] is empty. Closing the stream ends the command, as closing stdin
 * ends the helper.
 */
internal class AdbProcess(private val stream: AdbStream) : Process() {
    private val stdin: OutputStream by lazy { stream.openOutputStream() }
    private val stdout: InputStream by lazy { stream.openInputStream() }

    override fun getOutputStream(): OutputStream = stdin
    override fun getInputStream(): InputStream = stdout
    override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))

    override fun waitFor(): Int {
        while (!stream.isClosed) Thread.sleep(POLL_MS)
        return 0
    }

    override fun exitValue(): Int {
        if (!stream.isClosed) throw IllegalThreadStateException("still running")
        return 0
    }

    override fun destroy() {
        runCatching { stream.close() }
    }

    override fun isAlive(): Boolean = !stream.isClosed

    private companion object {
        const val POLL_MS = 50L
    }
}
