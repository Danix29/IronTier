package io.github.danix29.irontier.domain.backup

data class BackupSummary(
    val customExercises: Int,
    val routines: Int,
    val checkIns: Int,
    val sessions: Int,
    val sets: Int,
)

sealed interface ImportResult {
    data class Success(val summary: BackupSummary) : ImportResult

    /** The file comes from a newer app version. */
    data class UnsupportedVersion(val version: Int) : ImportResult

    /** @property reason technical detail for logs, not meant for the user. */
    data class InvalidFile(val reason: String) : ImportResult
}
