package com.sono99.diffparser.impl.generic.model;

import com.github.difflib.unifieddiff.UnifiedDiff;

/**
 * The result of parsing one unified diff: the structured {@link TopLevelDiffResult} plus the
 * original inputs kept for reference.
 *
 * @param topLevelResult the parsed files and whole-diff counters. Empty when the diff could not be
 *     parsed.
 * @param originalDiffContent the exact diff text this was parsed from, unchanged.
 * @param originalGitHubUnifiedDiff the raw java-diff-utils {@link UnifiedDiff} the text was parsed
 *     into, kept as an escape hatch. {@code null} when the input was empty or parsing failed.
 * @param isValid true when the diff parsed into at least one file. False for empty/null input,
 *     unparseable input, or a diff that contains no files.
 */
public record ParsedDiff(
    TopLevelDiffResult topLevelResult,
    String originalDiffContent,
    UnifiedDiff originalGitHubUnifiedDiff,
    boolean isValid) {}
