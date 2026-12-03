package com.tudorEnterprises.bagofholding.objects

/**
 * Opens something that can fail in a way a reset fixes (for example encrypted storage whose key is gone).
 *
 * Tries [open]. If it throws, runs the next step in [resetSteps] and tries again, until it succeeds or
 * the steps run out; then the last error is thrown. [onReset] is told about each failure before its reset
 * step runs. Plain Kotlin, so it can be unit tested without a device.
 */
fun <T> openWithRecovery(
    open: () -> T,
    resetSteps: List<() -> Unit>,
    onReset: (attempt: Int, error: Exception) -> Unit = { _, _ -> },
): T {
    var lastError: Exception
    try {
        return open()
    } catch (e: Exception) {
        lastError = e
    }
    resetSteps.forEachIndexed { index, reset ->
        onReset(index + 1, lastError)
        reset()
        try {
            return open()
        } catch (e: Exception) {
            lastError = e
        }
    }
    throw lastError
}
