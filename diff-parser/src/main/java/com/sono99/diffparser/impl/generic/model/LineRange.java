package com.sono99.diffparser.impl.generic.model;

import com.github.difflib.patch.Chunk;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One contiguous block of lines on a single side of a diff hunk — either the source (old) side or
 * the target (new) side.
 *
 * <p>This is the unit the rest of GitReviewer reasons about: "the change touches target lines
 * 41..52 (0-based)." It wraps the {@link Chunk} that java-diff-utils produced for that side of the
 * hunk, so the line text and the exact lines that changed stay reachable.
 *
 * <p>Both indices are <b>0-based</b> — they line up with array indexing, {@link
 * Chunk#getPosition()} and {@link Chunk#last()}. Use {@link #getStartLine()} / {@link
 * #getEndLine()} when you need human 1-based line numbers.
 *
 * <p>Example — the hunk header {@code @@ -42,11 +42,12 @@} describes:
 *
 * <ul>
 *   <li>Source (old) side: 1-based lines 42..52, i.e. 0-based indices 41..51.
 *   <li>Target (new) side: 1-based lines 42..53, i.e. 0-based indices 41..52.
 * </ul>
 *
 * @param startLineIndex 0-based index of the first line of this block (== {@link
 *     Chunk#getPosition()}).
 * @param endLineIndex 0-based index of the last line of this block (== {@link Chunk#last()}).
 * @param originalGitHubChunk the java-diff-utils {@link Chunk} this range wraps. It holds the line
 *     text of the block and the 1-based positions of the lines that actually changed within it.
 */
public record LineRange(int startLineIndex, int endLineIndex, Chunk<String> originalGitHubChunk) {

  /**
   * The 1-based number of the first line of this block.
   *
   * @return {@code startLineIndex + 1}.
   */
  public int getStartLine() {
    return startLineIndex + 1;
  }

  /**
   * The 1-based number of the last line of this block.
   *
   * @return {@code endLineIndex + 1}.
   */
  public int getEndLine() {
    return endLineIndex + 1;
  }

  /**
   * Every line of this block, joined with newlines, exactly as it appears on this side of the hunk
   * (context lines included).
   *
   * @return the block's lines as a single string.
   */
  public String getChunkLinesAsString() {
    return String.join("\n", originalGitHubChunk.getLines());
  }

  /**
   * The 1-based line numbers, within this block, that the diff marks as changed — the lines added
   * on the target side, or removed on the source side.
   *
   * <p>These come from {@link Chunk#getChangePosition()}. Despite the library's name, the values
   * are real 1-based line numbers, not 0-based indices. (Chunks produced by {@code
   * UnifiedDiffReader} always carry a non-null change-position list.)
   *
   * @return the changed line numbers, 1-based.
   */
  public List<Integer> getChangedLineNumbers() {
    return new ArrayList<>(originalGitHubChunk.getChangePosition());
  }

  /**
   * The same changed lines as {@link #getChangedLineNumbers()}, but mapped to their text: key =
   * 1-based changed line number, value = that line's content.
   *
   * @return changed line number → line content.
   */
  public Map<Integer, String> getChangedLineNumberToLineContentMap() {
    Map<Integer, String> changedLinesMap = new HashMap<>();
    List<String> chunkLines = originalGitHubChunk.getLines();
    int startLine = getStartLine();

    for (Integer changedLineNumber : getChangedLineNumbers()) {
      int chunkIndex = changedLineNumber - startLine;
      if (chunkIndex >= 0 && chunkIndex < chunkLines.size()) {
        changedLinesMap.put(changedLineNumber, chunkLines.get(chunkIndex));
      }
    }
    return changedLinesMap;
  }
}
