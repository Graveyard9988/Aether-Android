package io.github.irantsr.aether

object CoreState {
    @Volatile var status: String = "Stopped"
    @Volatile var running: Boolean = false
    private val logBuffer = StringBuilder()

    @Synchronized
    fun log(line: String) {
        logBuffer.append(line).append('\n')
        if (logBuffer.length > 120_000) {
            logBuffer.delete(0, logBuffer.length - 80_000)
        }
    }

    @Synchronized
    fun clearLog() = logBuffer.setLength(0)

    @Synchronized
    fun snapshot(): String = logBuffer.toString()
}
