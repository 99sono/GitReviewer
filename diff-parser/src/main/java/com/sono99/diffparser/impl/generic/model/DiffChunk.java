package com.sono99.diffparser.impl.generic.model;

import com.github.difflib.patch.AbstractDelta;

/**
 * A single hunk of a file's diff: the changed region plus its surrounding context, shown on both
 * the source (old) and target (new) sides.
 *
 * <p>Each side is a {@link LineRange}. A side is {@code null} when that side of the hunk has no
 * lines at all — which only happens at the file extremes:
 *
 * <ul>
 *   <li>{@code sourceLineRange == null} for a <b>created</b> file (there are no old lines).
 *   <li>{@code targetLineRange == null} for a <b>deleted</b> file (there are no new lines).
 * </ul>
 *
 * <p>For a normal edit both sides are present.
 *
 * @param sourceLineRange the hunk's range on the source (old) side, or {@code null} for a created
 *     file.
 * @param targetLineRange the hunk's range on the target (new) side, or {@code null} for a deleted
 *     file.
 * @param originalDelta the raw java-diff-utils {@link AbstractDelta} for this hunk, kept as an
 *     escape hatch (e.g. for the raw hunk text). Note: a delta produced by {@code
 *     UnifiedDiffReader} is always of type {@code CHANGE}.
 */
public record DiffChunk(
    LineRange sourceLineRange, LineRange targetLineRange, AbstractDelta<String> originalDelta) {}
