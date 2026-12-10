package com.sono99.diffparser.impl.generic.service;

import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Chunk;
import com.github.difflib.unifieddiff.UnifiedDiff;
import com.github.difflib.unifieddiff.UnifiedDiffFile;
import com.github.difflib.unifieddiff.UnifiedDiffReader;
import com.sono99.diffparser.impl.generic.model.DiffChunk;
import com.sono99.diffparser.impl.generic.model.DiffedFile;
import com.sono99.diffparser.impl.generic.model.LineRange;
import com.sono99.diffparser.impl.generic.model.ParsedDiff;
import com.sono99.diffparser.impl.generic.model.TopLevelDiffResult;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Parses a unified diff (the {@code git diff} / pull-request format) into GitReviewer's small
 * domain model using the java-diff-utils library.
 *
 * <p>The whole job is to answer, deterministically: <i>which lines of which file changed?</i> The
 * answer lives in {@link DiffedFile} → {@link DiffChunk} → {@link LineRange}. The library's raw
 * objects are kept on the model as escape hatches, but nothing here depends on them.
 */
@Service
public class DiffParserService {

  private static final Logger LOGGER = LoggerFactory.getLogger(DiffParserService.class);

  /**
   * Parses a unified diff string into a {@link ParsedDiff}.
   *
   * @param diffContent the unified diff text.
   * @return the parsed result. When the input is empty, unparseable, or contains no files, the
   *     result is marked {@code isValid == false} and carries empty totals rather than throwing.
   */
  public ParsedDiff parseUnifiedDiff(String diffContent) {
    // (a) Nothing to parse.
    if (diffContent == null || diffContent.trim().isEmpty()) {
      return emptyResult(diffContent, null);
    }

    try {
      // (b) Parse the text with java-diff-utils.
      InputStream inputStream =
          new ByteArrayInputStream(diffContent.getBytes(StandardCharsets.UTF_8));
      UnifiedDiff unifiedDiff = UnifiedDiffReader.parseUnifiedDiff(inputStream);

      // (c) Convert each file into our domain model.
      List<DiffedFile> diffedFiles =
          unifiedDiff.getFiles().stream()
              .map(this::convertUnifiedDiffFile)
              .collect(Collectors.toList());

      // (d) A diff that yields no files is not a usable parse.
      if (diffedFiles.isEmpty()) {
        return new ParsedDiff(
            new TopLevelDiffResult(List.of(), "", 0, 0, 0), diffContent, unifiedDiff, false);
      }

      // (e) Build the top-level result. The addition/deletion totals are derived from the
      // structured
      //     parse (the changed-line positions java-diff-utils recorded per chunk) — never by
      // counting
      //     "+" / "-" characters in the raw text.
      TopLevelDiffResult topLevelResult =
          new TopLevelDiffResult(
              diffedFiles,
              extractDiffHeader(unifiedDiff),
              diffedFiles.size(),
              countAddedLines(unifiedDiff),
              countDeletedLines(unifiedDiff));

      return new ParsedDiff(topLevelResult, diffContent, unifiedDiff, true);

    } catch (Exception e) {
      // (f) Any parse failure degrades to an invalid, empty result instead of propagating.
      LOGGER.warn("Failed to parse unified diff: {}", e.getMessage(), e);
      return emptyResult(diffContent, null);
    }
  }

  /**
   * An invalid result with no files and zeroed totals, optionally still carrying the parsed {@link
   * UnifiedDiff} when one exists.
   */
  private ParsedDiff emptyResult(String diffContent, UnifiedDiff unifiedDiff) {
    return new ParsedDiff(
        new TopLevelDiffResult(List.of(), "", 0, 0, 0), diffContent, unifiedDiff, false);
  }

  /**
   * Converts one library {@link UnifiedDiffFile} into our {@link DiffedFile}.
   *
   * @param unifiedDiffFile the library's file object.
   * @return our domain model for that file.
   */
  private DiffedFile convertUnifiedDiffFile(UnifiedDiffFile unifiedDiffFile) {
    // (a) The two paths come from the diff's "---" (from / old) and "+++" (to / new) headers.
    String fromFile = unifiedDiffFile.getFromFile();
    String toFile = unifiedDiffFile.getToFile();

    // (b) Convert the file's deltas (hunks) into our chunks.
    List<DiffChunk> diffChunks =
        unifiedDiffFile.getPatch().getDeltas().stream()
            .map(this::convertDeltaToDiffChunk)
            .collect(Collectors.toList());

    // (c) Classify the change using the "/dev/null" sentinel the diff format uses.
    boolean isDeleted = toFile.equals("/dev/null");
    boolean isCreatedNew = fromFile.equals("/dev/null");
    boolean isRenamed = !fromFile.equals(toFile) && !isDeleted && !isCreatedNew;

    return new DiffedFile(
        toFile, isCreatedNew, isDeleted, isRenamed, fromFile, diffChunks, unifiedDiffFile);
  }

  /**
   * Converts one library {@link AbstractDelta} (a hunk) into our {@link DiffChunk}.
   *
   * @param delta the library's hunk object.
   * @return our domain model for that hunk.
   */
  private DiffChunk convertDeltaToDiffChunk(AbstractDelta<String> delta) {
    // (a) The hunk's two sides: the source (old) chunk and the target (new) chunk.
    Chunk<String> sourceChunk = delta.getSource();
    Chunk<String> targetChunk = delta.getTarget();

    // (b) Wrap each non-empty side in a LineRange. An empty side means there are no lines on that
    //     side — a created file has no old lines, a deleted file has no new lines — so that side's
    //     range is null.
    LineRange sourceLineRange =
        sourceChunk.size() > 0
            ? new LineRange(sourceChunk.getPosition(), sourceChunk.last(), sourceChunk)
            : null;
    LineRange targetLineRange =
        targetChunk.size() > 0
            ? new LineRange(targetChunk.getPosition(), targetChunk.last(), targetChunk)
            : null;

    return new DiffChunk(sourceLineRange, targetLineRange, delta);
  }

  /** The text that appeared before the first file header, or {@code ""} when there is none. */
  private String extractDiffHeader(UnifiedDiff unifiedDiff) {
    return unifiedDiff.getHeader() != null ? unifiedDiff.getHeader() : "";
  }

  /**
   * Total lines added across the whole diff.
   *
   * <p>java-diff-utils records, on each target chunk, the 1-based positions of the lines that were
   * added. Summing those across every hunk gives the addition count. Derived from the structured
   * parse, not by counting {@code "+"} text.
   */
  private int countAddedLines(UnifiedDiff unifiedDiff) {
    return unifiedDiff.getFiles().stream()
        .flatMap(file -> file.getPatch().getDeltas().stream())
        .mapToInt(delta -> changedLineCount(delta.getTarget()))
        .sum();
  }

  /**
   * Total lines removed across the whole diff — the same idea as {@link
   * #countAddedLines(UnifiedDiff)} but reading each source (old) chunk's changed-line positions.
   */
  private int countDeletedLines(UnifiedDiff unifiedDiff) {
    return unifiedDiff.getFiles().stream()
        .flatMap(file -> file.getPatch().getDeltas().stream())
        .mapToInt(delta -> changedLineCount(delta.getSource()))
        .sum();
  }

  /** How many changed lines a chunk records, or 0 when it records none. */
  private int changedLineCount(Chunk<String> chunk) {
    List<Integer> changePositions = chunk.getChangePosition();
    return changePositions == null ? 0 : changePositions.size();
  }
}
