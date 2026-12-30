package com.dculus.tepal.core.media

import com.dculus.tepal.core.stats.CountRange
import com.dculus.tepal.core.stats.ErrorType
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.StatsEvent

/** What a finished copy or move may be counted as. Only numbers in ranges leave here, never the report itself. */
internal fun TransferReport.statsEvents(): List<StatsEvent> {
    val used = if (done > 0) {
        listOf(StatsEvent.FeatureUsed(if (isMove) Feature.Move else Feature.Copy, CountRange.of(done)))
    } else {
        emptyList()
    }
    val errors = (failed.keys + stayed.keys).map { reason ->
        val count = (failed[reason] ?: 0) + (stayed[reason] ?: 0)
        StatsEvent.ErrorSeen(reason.errorType, CountRange.of(count))
    }
    return used + errors
}

internal val FailureReason.errorType: ErrorType
    get() = when (this) {
        FailureReason.NoSpace -> ErrorType.NoSpace
        FailureReason.StorageRemoved -> ErrorType.StorageRemoved
        FailureReason.SourceMissing -> ErrorType.SourceMissing
        FailureReason.SourceChanged -> ErrorType.SourceChanged
        FailureReason.NotReadable -> ErrorType.Unreadable
        FailureReason.CouldNotWrite -> ErrorType.CouldNotWrite
        FailureReason.NotVerified -> ErrorType.NotVerified
        FailureReason.LocationHidden -> ErrorType.LocationHidden
        FailureReason.CouldNotBin -> ErrorType.CouldNotBin
        FailureReason.FolderNotAllowed -> ErrorType.FolderNotAllowed
        FailureReason.AlreadyThere -> ErrorType.AlreadyThere
        FailureReason.Interrupted -> ErrorType.Interrupted
    }
