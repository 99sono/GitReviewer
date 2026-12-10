package com.sono99.diffparser.impl.generic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sono99.diffparser.impl.generic.model.DiffChunk;
import com.sono99.diffparser.impl.generic.model.DiffedFile;
import com.sono99.diffparser.impl.generic.model.LineRange;
import com.sono99.diffparser.impl.generic.model.ParsedDiff;
import com.sono99.diffparser.impl.utils.BasicTestHelper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Acceptance tests for the diff-parser. Each test is built from one real commit (mined into {@code
 * agent-metadata/challenges/}) that exercises a distinct change shape:
 *
 * <ol>
 *   <li>pure line addition ({@code 91b68cb})
 *   <li>pure line deletion within a file ({@code bc6d020})
 *   <li>modification — additions and deletions together ({@code 90a87f6})
 *   <li>whole-file creation ({@code 34ea678})
 *   <li>rename with content change ({@code 6cd7b13})
 *   <li>whole-file deletion ({@code 206a871})
 * </ol>
 *
 * <p>Every test parses a real unified diff and asserts the stable contract:
 *
 * <ul>
 *   <li>the file status flags and the {@code filePath} / {@code oldFilePath} pair (including the
 *       {@code /dev/null} sentinels for creation and deletion),
 *   <li>each hunk's source and target line ranges, 0-based and 1-based,
 *   <li>the exact changed lines per side — the {@code +}/{@code -} granularity — via {@link
 *       LineRange#getChangedLineNumbers()},
 *   <li>the whole-diff {@code totalAdditions} / {@code totalDeletions}.
 * </ul>
 *
 * <p>The inputs are the challenges' {@code diff.patch} files with the {@code git show}
 * commit-message preamble stripped, so each is a bare {@code diff --git} diff — the same shape the
 * GitHub API feeds the parser. The expected values were verified against the parser (see each
 * challenge's {@code EXPECTED.md}).
 *
 * <p>These are plain JUnit tests: {@link DiffParserService} has no injected dependencies, so it is
 * constructed directly and no Spring context is required.
 */
class DiffParserAcceptanceTest {

  private static final String LINE_RANGE_PATH =
      "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/model/LineRange.java";
  private static final String DIFFED_FILE_PATH =
      "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/model/DiffedFile.java";
  private static final String TEST_FILE_PATH =
      "diff-parser/src/test/java/com/sono99/diffparser/impl/generic/service/DiffParserServiceTest.java";
  private static final String CREATED_FILE_PATH =
      "java-parser/src/test/java/com/sono99/javaparser/api/v1/service/ReadmeExamplesTest.java";
  private static final String RENAMED_OLD_PATH =
      "java-parser/src/main/java/com/sono99/javaparser/api/v1/model/ClassDeclarationNodeV1.java";
  private static final String RENAMED_NEW_PATH =
      "java-parser/src/main/java/com/sono99/javaparser/api/v1/model/TypeDeclarationNodeV1.java";
  private static final String DELETED_FILE_PATH =
      "java-parser/src/main/java/com/example/javaparser/Modifier.java";

  private final DiffParserService diffParserService = new DiffParserService();

  // -----------------------------------------------------------------------
  // helpers
  // -----------------------------------------------------------------------

  /** Loads a challenge diff, parses it, and asserts it is a valid single-file parse. */
  private ParsedDiff parseSingleFileChallenge(String resourceFileName) throws IOException {
    String diff = BasicTestHelper.readTestResourceToString(resourceFileName);
    ParsedDiff parsed = diffParserService.parseUnifiedDiff(diff);
    assertTrue(parsed.isValid(), "expected a valid parse for " + resourceFileName);
    assertEquals(
        1, parsed.topLevelResult().totalFilesChanged(), "expected exactly one changed file");
    assertEquals(
        1, parsed.topLevelResult().diffedFiles().size(), "expected exactly one DiffedFile");
    return parsed;
  }

  /**
   * Asserts a non-null {@link LineRange} spans exactly {@code [start0..end0]} (0-based), which is
   * {@code [start0+1..end0+1]} in 1-based terms.
   */
  private void assertRange(LineRange range, int start0, int end0, String label) {
    assertNotNull(range, label + " should not be null");
    assertEquals(start0, range.startLineIndex(), label + " startLineIndex (0-based)");
    assertEquals(end0, range.endLineIndex(), label + " endLineIndex (0-based)");
    assertEquals(start0 + 1, range.getStartLine(), label + " getStartLine (1-based)");
    assertEquals(end0 + 1, range.getEndLine(), label + " getEndLine (1-based)");
  }

  /** The contiguous 1-based line numbers {@code from..to} inclusive — for a changed-line list. */
  private static List<Integer> lines(int from, int to) {
    List<Integer> result = new ArrayList<>();
    for (int i = from; i <= to; i++) {
      result.add(i);
    }
    return result;
  }

  // -----------------------------------------------------------------------
  // 1. pure line addition (91b68cb): LineRange.java gains two imports and a new method
  // -----------------------------------------------------------------------

  /**
   * Shape: two hunks that add lines and delete nothing. Why it matters: the source side of every
   * hunk must report an EMPTY changed-line list (not null, not a guess), and the target side must
   * report exactly the added lines — [5, 7] in hunk 1 and [121..144] in hunk 2. Hunk 2 also pins
   * cross-hunk arithmetic: its target start sits two lines below the source start precisely because
   * hunk 1 added two lines above it.
   */
  @Test
  void pureAddition() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_91b68cb_pure_addition.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    // An existing file was edited: nothing created, deleted, or renamed; old path == new path.
    assertEquals(LINE_RANGE_PATH, file.filePath());
    assertEquals(LINE_RANGE_PATH, file.oldFilePath());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isDeleted());
    assertFalse(file.isRenamed());

    assertEquals(2, file.diffChunks().size(), "two hunks");

    // Hunk 1: two import lines added. The source side holds context only — nothing was deleted.
    DiffChunk chunk0 = file.diffChunks().get(0);
    assertRange(chunk0.sourceLineRange(), 1, 7, "addition hunk1 source");
    assertRange(chunk0.targetLineRange(), 1, 9, "addition hunk1 target");
    assertEquals(
        List.of(), chunk0.sourceLineRange().getChangedLineNumbers(), "hunk1: nothing deleted");
    assertEquals(
        List.of(5, 7),
        chunk0.targetLineRange().getChangedLineNumbers(),
        "hunk1: the two added import lines");

    // Hunk 2: the new method appended at the end of the file. The target start (117) sits 2 below
    // the source start (115) because hunk 1 added two lines above it.
    DiffChunk chunk1 = file.diffChunks().get(1);
    assertRange(chunk1.sourceLineRange(), 115, 118, "addition hunk2 source");
    assertRange(chunk1.targetLineRange(), 117, 144, "addition hunk2 target");
    assertEquals(
        List.of(), chunk1.sourceLineRange().getChangedLineNumbers(), "hunk2: nothing deleted");
    assertEquals(
        lines(121, 144),
        chunk1.targetLineRange().getChangedLineNumbers(),
        "hunk2: the 24 added lines");

    assertEquals(26, parsed.topLevelResult().totalAdditions());
    assertEquals(0, parsed.topLevelResult().totalDeletions());
  }

  // -----------------------------------------------------------------------
  // 2. pure line deletion within a file (bc6d020): DiffedFile.java loses two lines
  // -----------------------------------------------------------------------

  /**
   * Shape: two hunks that delete lines and add nothing — the mirror of {@link #pureAddition()}. Why
   * it matters: the target side must report empty changed-line lists while the source side reports
   * exactly the deleted lines ([16] and [28]), and hunk 2's target start sits one line BELOW the
   * source start because hunk 1 removed a line above it. Deletions live in the "old" coordinate
   * system, which is what review tools most often get wrong, so they get their own fixture.
   */
  @Test
  void pureDeletion() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_bc6d020_pure_deletion.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    assertEquals(DIFFED_FILE_PATH, file.filePath());
    assertEquals(DIFFED_FILE_PATH, file.oldFilePath());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isDeleted());
    assertFalse(file.isRenamed());

    assertEquals(2, file.diffChunks().size(), "two hunks");

    // Hunk 1: one Javadoc line deleted. The target side holds context only — nothing was added.
    DiffChunk chunk0 = file.diffChunks().get(0);
    assertRange(chunk0.sourceLineRange(), 12, 18, "deletion hunk1 source");
    assertRange(chunk0.targetLineRange(), 12, 17, "deletion hunk1 target");
    assertEquals(
        List.of(16),
        chunk0.sourceLineRange().getChangedLineNumbers(),
        "hunk1: the one deleted line");
    assertEquals(
        List.of(), chunk0.targetLineRange().getChangedLineNumbers(), "hunk1: nothing added");

    // Hunk 2: the record component deleted. The target start (23) sits 1 below the source start
    // (24)
    // because hunk 1 deleted one line above it.
    DiffChunk chunk1 = file.diffChunks().get(1);
    assertRange(chunk1.sourceLineRange(), 24, 30, "deletion hunk2 source");
    assertRange(chunk1.targetLineRange(), 23, 28, "deletion hunk2 target");
    assertEquals(
        List.of(28),
        chunk1.sourceLineRange().getChangedLineNumbers(),
        "hunk2: the one deleted line");
    assertEquals(
        List.of(), chunk1.targetLineRange().getChangedLineNumbers(), "hunk2: nothing added");

    assertEquals(0, parsed.topLevelResult().totalAdditions());
    assertEquals(2, parsed.topLevelResult().totalDeletions());
  }

  // -----------------------------------------------------------------------
  // 3. modification (90a87f6): DiffParserServiceTest.java adds 80 lines, removes 11
  // -----------------------------------------------------------------------

  /**
   * Shape: additions and deletions in the same file across two hunks (+80/-11). Why it matters:
   * this is the everyday PR shape, and it forces BOTH coordinate systems into one test — hunk 2
   * deletes old-file lines [72..79] and adds new-file lines [69..148]. Asserting both sides of one
   * hunk is what proves the parser keeps old and new line numbers separate instead of collapsing
   * them into one.
   */
  @Test
  void modification() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_90a87f6_modification.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    assertEquals(TEST_FILE_PATH, file.filePath());
    assertEquals(TEST_FILE_PATH, file.oldFilePath());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isDeleted());
    assertFalse(file.isRenamed());

    assertEquals(2, file.diffChunks().size(), "two hunks");

    // Hunk 1: three imports deleted, nothing added.
    DiffChunk chunk0 = file.diffChunks().get(0);
    assertRange(chunk0.sourceLineRange(), 2, 17, "modification hunk1 source");
    assertRange(chunk0.targetLineRange(), 2, 14, "modification hunk1 target");
    assertEquals(
        List.of(6, 9, 15),
        chunk0.sourceLineRange().getChangedLineNumbers(),
        "hunk1: the three deleted imports");
    assertEquals(
        List.of(), chunk0.targetLineRange().getChangedLineNumbers(), "hunk1: nothing added");

    // Hunk 2: eight lines replaced by eighty. Note the two coordinate systems: source changed lines
    // are OLD-file line numbers, target changed lines are NEW-file line numbers.
    DiffChunk chunk1 = file.diffChunks().get(1);
    assertRange(chunk1.sourceLineRange(), 68, 81, "modification hunk2 source");
    assertRange(chunk1.targetLineRange(), 65, 150, "modification hunk2 target");
    assertEquals(
        lines(72, 79),
        chunk1.sourceLineRange().getChangedLineNumbers(),
        "hunk2: the eight deleted lines");
    assertEquals(
        lines(69, 148),
        chunk1.targetLineRange().getChangedLineNumbers(),
        "hunk2: the eighty added lines");

    assertEquals(80, parsed.topLevelResult().totalAdditions());
    assertEquals(11, parsed.topLevelResult().totalDeletions());
  }

  // -----------------------------------------------------------------------
  // 4. whole-file creation (34ea678): a brand-new 210-line file
  // -----------------------------------------------------------------------

  /**
   * Shape: a brand-new 210-line file ({@code --- /dev/null}). Why it matters: the extreme addition
   * case — the source side has no lines at all, so {@code sourceLineRange()} must be null, and the
   * single target range must span the whole file [1..210] with every line reported as changed. A
   * parser that invented an empty source range instead of null would silently make "new file" look
   * like "empty old file" downstream.
   */
  @Test
  void fileCreation() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_34ea678_file_creation.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    // A brand-new file: created, not deleted or renamed; the old path is the /dev/null sentinel.
    assertEquals(CREATED_FILE_PATH, file.filePath());
    assertEquals("/dev/null", file.oldFilePath());
    assertTrue(file.isCreatedNewInMergeRequest());
    assertFalse(file.isDeleted());
    assertFalse(file.isRenamed());

    assertEquals(1, file.diffChunks().size(), "one hunk");

    // The source side has zero lines, so its range is null; the target side is the whole new file.
    DiffChunk chunk = file.diffChunks().get(0);
    assertNull(chunk.sourceLineRange(), "a created file has no source lines");
    assertRange(chunk.targetLineRange(), 0, 209, "creation target");
    assertEquals(
        lines(1, 210), chunk.targetLineRange().getChangedLineNumbers(), "all 210 lines are added");

    assertEquals(210, parsed.topLevelResult().totalAdditions());
    assertEquals(0, parsed.topLevelResult().totalDeletions());
  }

  // -----------------------------------------------------------------------
  // 5. rename with content change (6cd7b13): ClassDeclarationNodeV1 -> TypeDeclarationNodeV1
  // -----------------------------------------------------------------------

  /**
   * Shape: a rename (70% similarity) whose content also changed, across four hunks. Why it matters:
   * it combines two tricky facts — the path pair (old -> new, {@code isRenamed()} true, neither
   * created nor deleted) AND ordinary per-hunk change tracking inside a renamed file. Hunk 1 is the
   * subtle one: it deletes and re-adds at the same positions, so the source and target changed-line
   * lists coincide ([7, 8, 9, 13]) — a good check that the two sides are reported independently
   * rather than copied from each other.
   */
  @Test
  void renameWithContentChange() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_6cd7b13_rename.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    // A rename: the path changed, but the file was neither created nor deleted. filePath is the NEW
    // path, oldFilePath is the OLD path.
    assertEquals(RENAMED_NEW_PATH, file.filePath());
    assertEquals(RENAMED_OLD_PATH, file.oldFilePath());
    assertTrue(file.isRenamed());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isDeleted());

    assertEquals(4, file.diffChunks().size(), "four hunks");

    // Hunk 1 is symmetric: the source and target changed-line lists coincide ([7,8,9,13]) because
    // this hunk removes and re-adds lines at the same positions on both sides.
    DiffChunk chunk0 = file.diffChunks().get(0);
    assertRange(chunk0.sourceLineRange(), 3, 15, "rename hunk1 source");
    assertRange(chunk0.targetLineRange(), 3, 15, "rename hunk1 target");
    assertEquals(
        List.of(7, 8, 9, 13),
        chunk0.sourceLineRange().getChangedLineNumbers(),
        "hunk1 source deleted");
    assertEquals(
        List.of(7, 8, 9, 13),
        chunk0.targetLineRange().getChangedLineNumbers(),
        "hunk1 target added");

    // Hunk 2: four lines replaced by one.
    DiffChunk chunk1 = file.diffChunks().get(1);
    assertRange(chunk1.sourceLineRange(), 17, 27, "rename hunk2 source");
    assertRange(chunk1.targetLineRange(), 17, 24, "rename hunk2 target");
    assertEquals(
        List.of(21, 22, 23, 25),
        chunk1.sourceLineRange().getChangedLineNumbers(),
        "hunk2 source deleted");
    assertEquals(
        List.of(22), chunk1.targetLineRange().getChangedLineNumbers(), "hunk2 target added");

    // Hunk 3: four lines replaced by one.
    DiffChunk chunk2 = file.diffChunks().get(2);
    assertRange(chunk2.sourceLineRange(), 29, 50, "rename hunk3 source");
    assertRange(chunk2.targetLineRange(), 26, 44, "rename hunk3 target");
    assertEquals(
        List.of(33, 36, 43, 48),
        chunk2.sourceLineRange().getChangedLineNumbers(),
        "hunk3 source deleted");
    assertEquals(
        List.of(32), chunk2.targetLineRange().getChangedLineNumbers(), "hunk3 target added");

    // Hunk 4 is a deletion-only hunk inside the rename: nine lines removed, nothing added.
    DiffChunk chunk3 = file.diffChunks().get(3);
    assertRange(chunk3.sourceLineRange(), 65, 79, "rename hunk4 source");
    assertRange(chunk3.targetLineRange(), 59, 64, "rename hunk4 target");
    assertEquals(
        lines(69, 77), chunk3.sourceLineRange().getChangedLineNumbers(), "hunk4 source deleted");
    assertEquals(
        List.of(), chunk3.targetLineRange().getChangedLineNumbers(), "hunk4: nothing added");

    assertEquals(6, parsed.topLevelResult().totalAdditions());
    assertEquals(21, parsed.topLevelResult().totalDeletions());
  }

  // -----------------------------------------------------------------------
  // 6. whole-file deletion (206a871): Modifier.java is removed entirely
  // -----------------------------------------------------------------------

  /**
   * Shape: the entire file removed ({@code +++ /dev/null}). Why it matters: the extreme deletion
   * case — {@code targetLineRange()} must be null, the source range must span the whole old file
   * [1..21], and every line must be reported as deleted. Together with {@link #fileCreation()} this
   * pins both /dev/null conventions — the only places where the parser's path semantics change
   * shape.
   */
  @Test
  void wholeFileDeletion() throws IOException {
    ParsedDiff parsed = parseSingleFileChallenge("challenge_206a871_file_deletion.diff");
    DiffedFile file = parsed.topLevelResult().diffedFiles().get(0);

    // A whole-file deletion: filePath becomes the /dev/null sentinel; the real path is in
    // oldFilePath.
    assertEquals("/dev/null", file.filePath());
    assertEquals(DELETED_FILE_PATH, file.oldFilePath());
    assertTrue(file.isDeleted());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isRenamed());

    assertEquals(1, file.diffChunks().size(), "one hunk");

    // The target side has zero lines, so its range is null; the source side is the whole old file.
    DiffChunk chunk = file.diffChunks().get(0);
    assertNull(chunk.targetLineRange(), "a deleted file has no target lines");
    assertRange(chunk.sourceLineRange(), 0, 20, "deletion source");
    assertEquals(
        lines(1, 21), chunk.sourceLineRange().getChangedLineNumbers(), "all 21 lines are deleted");

    assertEquals(0, parsed.topLevelResult().totalAdditions());
    assertEquals(21, parsed.topLevelResult().totalDeletions());
  }
}
