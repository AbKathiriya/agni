package com.akash.agni.backup

import java.time.LocalDate

/** The weekly backup's settings and last result. All of it belongs to this phone: a restore keeps it. */
data class AutoBackupState(
    val on: Boolean = false,
    /** The tree URI of the folder he picked, or null. */
    val folder: String? = null,
    val folderName: String? = null,
    val lastDay: Long? = null,
    /** Why the last backup failed, in plain words, or null if it worked. */
    val error: String? = null,
    /** How many weeks in a row had a failed backup, and the day the latest of them was counted. */
    val failedWeeks: Int = 0,
    val failedDay: Long? = null,
    val notified: Boolean = false,
)

/** The rules for names, what to delete and when to speak up. No Android in here. */
object BackupRules {
    const val KEEP = 8

    private val NAME = Regex("""agni-\d{4}-\d{2}-\d{2}(-\d+)?\.json""")

    /** [copy] 2 and up are further files of the same day. */
    fun fileName(date: LocalDate, copy: Int = 1) = if (copy == 1) "agni-$date.json" else "agni-$date-$copy.json"

    fun tempName(date: LocalDate, copy: Int = 1) = fileName(date, copy) + ".part"

    /**
     * The backups to delete: all but the newest [KEEP]. Only exact backup names count, so a file he put
     * in the folder, or a copy a provider renamed, is never touched. [written] is never deleted.
     */
    fun toDelete(names: List<String>, written: String): Set<String> =
        names.filter { NAME.matches(it) }.distinct().sortedDescending().drop(KEEP).toSet() - written

    fun succeeded(state: AutoBackupState, day: Long) =
        state.copy(lastDay = day, error = null, failedWeeks = 0, failedDay = null, notified = false)

    /** Retries and "Back up now" in the same week count once. */
    fun failed(state: AutoBackupState, day: Long, reason: String): AutoBackupState {
        val newWeek = state.failedDay == null || day - state.failedDay >= 6
        return state.copy(
            error = reason,
            failedWeeks = state.failedWeeks + if (newWeek) 1 else 0,
            failedDay = if (newWeek) day else state.failedDay,
        )
    }

    /** One notification for each run of failures, after the third week. */
    fun shouldNotify(state: AutoBackupState) = state.failedWeeks >= 3 && !state.notified

    fun failureText(reason: String) = "The last backup failed: $reason"
}
