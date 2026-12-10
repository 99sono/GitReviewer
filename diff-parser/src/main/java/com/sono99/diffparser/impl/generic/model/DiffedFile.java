package com.sono99.diffparser.impl.generic.model;

import com.github.difflib.unifieddiff.UnifiedDiffFile;
import java.util.List;

/**
 * Everything the diff says about a single file: where it lives, whether it was created / deleted /
 * renamed, and the hunks that changed inside it.
 *
 * <p>The path fields come straight from the diff's {@code ---} (from / old) and {@code +++} (to /
 * new) header lines, so their exact meaning depends on the kind of change:
 *
 * <ul>
 *   <li><b>Normal edit:</b> {@code oldFilePath == filePath} (same path before and after).
 *   <li><b>Created file:</b> {@code oldFilePath == "/dev/null"}, {@code filePath} is the new path.
 *   <li><b>Deleted file:</b> {@code oldFilePath} is the old path, {@code filePath == "/dev/null"}.
 *   <li><b>Renamed file:</b> {@code oldFilePath} is the old path, {@code filePath} is the new path.
 * </ul>
 *
 * @param filePath the file's path after the change (the diff's "+++" / to side). {@code
 *     "/dev/null"} for a deleted file.
 * @param isCreatedNewInMergeRequest true when the file did not exist before this change (the diff's
 *     "---" / from side is {@code /dev/null}).
 * @param isDeleted true when the file no longer exists after this change (the diff's "+++" / to
 *     side is {@code /dev/null}).
 * @param isRenamed true when the file's path changed but it was neither created nor deleted.
 * @param oldFilePath the file's path before the change (the diff's "---" / from side). Equals
 *     {@code filePath} for a normal edit; {@code "/dev/null"} for a newly created file.
 * @param diffChunks the hunks that changed inside this file, in diff order. Empty when the file is
 *     mentioned but has no hunks (e.g. a pure rename with no content change).
 * @param originalDiffFile the raw java-diff-utils {@link UnifiedDiffFile} this was built from, kept
 *     as an escape hatch for anything the fields above do not expose (e.g. the raw patch text).
 */
public record DiffedFile(
    String filePath,
    boolean isCreatedNewInMergeRequest,
    boolean isDeleted,
    boolean isRenamed,
    String oldFilePath,
    List<DiffChunk> diffChunks,
    UnifiedDiffFile originalDiffFile) {}
