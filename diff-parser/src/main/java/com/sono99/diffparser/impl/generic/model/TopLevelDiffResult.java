package com.sono99.diffparser.impl.generic.model;

import java.util.List;

/**
 * The top-level view of a whole diff: every file it touches plus a few whole-diff counters.
 *
 * @param diffedFiles every file the diff touches, in diff order.
 * @param diffHeader the text that appeared before the first file header (usually empty for a pull
 *     request diff), or {@code ""} when there is none.
 * @param totalFilesChanged how many files the diff touches (== {@code diffedFiles.size()}).
 * @param totalAdditions total lines added across the whole diff. Derived from the structured parse
 *     (the target side's changed-line positions), never by counting {@code "+"} text.
 * @param totalDeletions total lines removed across the whole diff. Derived from the structured
 *     parse (the source side's changed-line positions), never by counting {@code "-"} text.
 */
public record TopLevelDiffResult(
    List<DiffedFile> diffedFiles,
    String diffHeader,
    int totalFilesChanged,
    int totalAdditions,
    int totalDeletions) {}
