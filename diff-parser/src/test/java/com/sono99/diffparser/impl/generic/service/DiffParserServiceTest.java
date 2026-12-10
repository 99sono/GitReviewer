package com.sono99.diffparser.impl.generic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sono99.diffparser.impl.generic.model.DiffChunk;
import com.sono99.diffparser.impl.generic.model.DiffedFile;
import com.sono99.diffparser.impl.generic.model.ParsedDiff;
import com.sono99.diffparser.impl.utils.BasicTestHelper;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

/**
 * Fixture-based unit tests for {@link DiffParserService}, run against the committed diffs in {@code
 * src/test/resources/diff-examples/}. The fixtures cover the full spectrum of change shapes (a
 * multi-file diff with created/deleted/modified files, a dedicated rename fixture, plus inline
 * minimal and malformed inputs), and the tests pin the parser's observable contract: file status
 * flags and paths, hunk line ranges in both coordinate systems, structurally derived totals, and
 * graceful handling of bad input.
 *
 * <p>For the end-to-end acceptance suite built from real commits, see {@code
 * DiffParserAcceptanceTest}.
 */
@SpringBootTest
@ContextConfiguration(classes = {DiffParserService.class})
class DiffParserServiceTest {

  private static final Logger LOGGER = LoggerFactory.getLogger(DiffParserServiceTest.class);

  @Autowired private DiffParserService diffParserService;

  /**
   * Sanity check that the Spring context wires {@link DiffParserService} at all. If this fails,
   * nothing else in this class can run, so it earns its keep as a fast, obvious failure signal.
   */
  @Test
  void contextLoads() {
    assertNotNull(diffParserService);
  }

  /**
   * The smoke test: parse a real, multi-file Git diff ({@code git_diff_01.diff}) end to end and
   * check the two most basic promises — the result is valid, and the original diff text is
   * preserved verbatim in {@code originalDiffContent()} (the escape hatch downstream consumers may
   * need). If this breaks, the parser is fundamentally broken; everything else here is detail.
   */
  @Test
  void shouldParseGitDiff01Successfully() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertNotNull(parsedDiff);
    assertTrue(parsedDiff.isValid());
    assertEquals(diffContent, parsedDiff.originalDiffContent());
  }

  /**
   * A deleted file is the trickiest path shape the parser handles, because the diff's {@code +++}
   * header is the {@code /dev/null} sentinel rather than a real path. This test pins the whole
   * convention: {@code isDeleted()} is true, the real path survives in {@code oldFilePath()}, and
   * {@code filePath()} becomes {@code "/dev/null"}. Getting this backwards would silently point
   * downstream rules at a file that no longer exists.
   */
  @Test
  void shouldDetectFileDeletion() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");
    String deletedOldFilePathExpected = "java-parser/ACTIONPLAN.md";
    String deletedFileNewFilePathExpected = "/dev/null";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile deletedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.oldFilePath().equals(deletedOldFilePathExpected))
            .findFirst()
            .orElse(null);

    assertNotNull(deletedFile, "Deleted file not found in parsed diff");
    assertTrue(deletedFile.isDeleted(), "File should be marked as deleted");
    assertFalse(deletedFile.isCreatedNewInMergeRequest(), "File should not be marked as new");
    assertFalse(deletedFile.isRenamed(), "File should not be marked as renamed");
    assertEquals(deletedOldFilePathExpected, deletedFile.oldFilePath());
    assertEquals(deletedFileNewFilePathExpected, deletedFile.filePath());
  }

  /**
   * The mirror image of deletion: a created file's {@code ---} header is {@code /dev/null}. Pins
   * that {@code isCreatedNewInMergeRequest()} is true, {@code oldFilePath()} is the sentinel, and
   * {@code filePath()} holds the new path. Created vs. deleted is the single most important
   * distinction for a review tool — a rule must never try to read the "old" side of a new file.
   */
  @Test
  void shouldDetectFileCreation() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");
    String createdFilePath =
        "java-parser/src/main/java/com/sono99/javaparser/api/v1/model/AbstractJavaNodeV1.java";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile createdFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(createdFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(createdFile, "Created file not found in parsed diff");
    assertTrue(createdFile.isCreatedNewInMergeRequest(), "File should be marked as new");
    assertFalse(createdFile.isDeleted(), "File should not be marked as deleted");
    assertFalse(createdFile.isRenamed(), "File should not be marked as renamed");
    assertEquals("/dev/null", createdFile.oldFilePath());
    assertEquals(createdFilePath, createdFile.filePath());
  }

  /**
   * The boring-but-essential baseline: an ordinary edit (neither created, deleted, nor renamed)
   * keeps {@code oldFilePath() == filePath()} and all three status flags false. Every other test in
   * this class is a variation on this shape, so pinning the baseline cheaply protects all of them.
   */
  @Test
  void shouldDetectFileModification() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");
    String modifiedFilePath = "java-parser/pom.xml";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile modifiedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(modifiedFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(modifiedFile, "Modified file not found in parsed diff");
    assertFalse(modifiedFile.isCreatedNewInMergeRequest(), "File should not be marked as new");
    assertFalse(modifiedFile.isDeleted(), "File should not be marked as deleted");
    assertFalse(modifiedFile.isRenamed(), "File should not be marked as renamed");
    assertEquals(modifiedFilePath, modifiedFile.oldFilePath());
    assertEquals(modifiedFilePath, modifiedFile.filePath());
  }

  /**
   * Renames are detected from the diff's {@code rename from}/{@code rename to} metadata (the parser
   * compares {@code fromFile != toFile}), not from {@code /dev/null} sentinels. This test uses the
   * dedicated rename fixture ({@code git_diff_03_rename.diff}) to pin that a rename keeps both real
   * paths, sets {@code isRenamed()}, and does NOT set the created/deleted flags — a rename is a
   * move, not a new file.
   */
  @Test
  void shouldDetectFileRename() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_03_rename.diff");
    String oldFilePath = "old_file.txt";
    String newFilePath = "new_file.txt";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile renamedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(
                file ->
                    file.oldFilePath().equals(oldFilePath) && file.filePath().equals(newFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(renamedFile, "Renamed file not found in parsed diff");
    assertTrue(renamedFile.isRenamed(), "File should be marked as renamed");
    assertFalse(renamedFile.isCreatedNewInMergeRequest(), "File should not be marked as new");
    assertFalse(renamedFile.isDeleted(), "File should not be marked as deleted");
    assertEquals(oldFilePath, renamedFile.oldFilePath());
    assertEquals(newFilePath, renamedFile.filePath());
  }

  /**
   * A created file has no "before" side, so the parser must leave {@code sourceLineRange()} null
   * rather than inventing an empty range. That null is the contract downstream code relies on:
   * {@code sourceLineRange == null} means "the file did not exist before." The deliberate {@code
   * assertNull} matters — an empty-but-non-null range would be a silent voodoo value.
   */
  @Test
  void shouldHandleLineRangesForNewFile() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");
    String newFilePath =
        "java-parser/src/main/java/com/sono99/javaparser/api/v1/model/JavadocNodeV1.java";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile newFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(newFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(newFile, "New file not found in parsed diff");
    assertTrue(newFile.isCreatedNewInMergeRequest(), "File should be marked as new");

    // Assuming a new file will have at least one diff chunk
    assertFalse(newFile.diffChunks().isEmpty(), "New file should have diff chunks");
    DiffChunk firstChunk = newFile.diffChunks().get(0);

    assertNull(firstChunk.sourceLineRange(), "Source line range should be null for a new file");

    assertNotNull(
        firstChunk.targetLineRange(), "Target line range should not be null for a new file");
  }

  /**
   * Pins the exact hunk geometry of a real modified file (java-parser/pom.xml in git_diff_01): the
   * source range is 0-based [0..7] and the target range [0..6] — one line shorter on the target
   * side because the hunk deletes more than it adds. Exact numbers matter because the whole product
   * is "the affected range in the new file": an off-by-one here would make rules fire on the wrong
   * lines.
   */
  @Test
  void shouldValidateDiffChunkContentForModifiedFile() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");
    String modifiedFilePath = "java-parser/pom.xml";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile modifiedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(modifiedFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(modifiedFile, "Modified file not found in parsed diff");
    assertFalse(modifiedFile.diffChunks().isEmpty(), "Modified file should have diff chunks");

    DiffChunk firstChunk = modifiedFile.diffChunks().get(0);

    // Assert sourceLineRange
    assertNotNull(firstChunk.sourceLineRange(), "Source line range should not be null");
    assertEquals(
        0,
        firstChunk.sourceLineRange().startLineIndex(),
        "Source start line should be 0 (0-based)");
    assertEquals(
        7, firstChunk.sourceLineRange().endLineIndex(), "Source end line should be 7 (0-based)");

    // Assert targetLineRange
    assertNotNull(firstChunk.targetLineRange(), "Target line range should not be null");
    assertEquals(
        0,
        firstChunk.targetLineRange().startLineIndex(),
        "Target start line should be 0 (0-based)");
    assertEquals(
        6, firstChunk.targetLineRange().endLineIndex(), "Target end line should be 6 (0-based)");
  }

  /**
   * The null-presence contract in one test: a modified file has BOTH ranges, a deleted file has
   * only the source range, a created file has only the target range. The java-parser and
   * rule-engine layers branch on this invariant, so it is worth asserting all three states from one
   * fixture instead of spreading the knowledge across tests.
   */
  @Test
  void shouldValidateLineRangePresenceForEachFileState() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());

    // --- Modified file (java-parser/pom.xml): both sides present ---
    String modifiedFilePath = "java-parser/pom.xml";
    DiffedFile modifiedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(modifiedFilePath))
            .findFirst()
            .orElse(null);
    assertNotNull(modifiedFile, "Modified file not found");
    assertFalse(modifiedFile.diffChunks().isEmpty(), "Modified file should have diff chunks");
    DiffChunk modifiedChunk = modifiedFile.diffChunks().get(0);
    assertNotNull(modifiedChunk.sourceLineRange(), "Modified file should have a source line range");
    assertNotNull(modifiedChunk.targetLineRange(), "Modified file should have a target line range");

    // --- Deleted file (java-parser/ACTIONPLAN.md): source side only ---
    String deletedFilePath = "java-parser/ACTIONPLAN.md";
    DiffedFile deletedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.oldFilePath().equals(deletedFilePath))
            .findFirst()
            .orElse(null);
    assertNotNull(deletedFile, "Deleted file not found");
    assertFalse(deletedFile.diffChunks().isEmpty(), "Deleted file should have diff chunks");
    DiffChunk deletedChunk = deletedFile.diffChunks().get(0);
    assertNotNull(deletedChunk.sourceLineRange(), "Deleted file should have a source line range");
    assertNull(deletedChunk.targetLineRange(), "Deleted file should have no target line range");

    // --- Created file (JavadocNodeV1.java): target side only ---
    String newFilePath =
        "java-parser/src/main/java/com/sono99/javaparser/api/v1/model/JavadocNodeV1.java";
    DiffedFile newFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(newFilePath))
            .findFirst()
            .orElse(null);
    assertNotNull(newFile, "Created file not found");
    assertFalse(newFile.diffChunks().isEmpty(), "Created file should have diff chunks");
    DiffChunk newChunk = newFile.diffChunks().get(0);
    assertNull(newChunk.sourceLineRange(), "Created file should have no source line range");
    assertNotNull(newChunk.targetLineRange(), "Created file should have a target line range");
  }

  /**
   * Cross-checks {@code totalFilesChanged()} against an independent raw-text count of {@code diff
   * --git} lines in the same fixture. Two different derivation paths agreeing on the same input is
   * the cheapest possible proof that the file-level bookkeeping is right.
   */
  @Test
  void shouldValidateTotalFilesChanged() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    // Count the number of 'diff --git' lines
    long expectedFilesChanged =
        diffContent.lines().filter(line -> line.startsWith("diff --git")).count();
    assertEquals(expectedFilesChanged, parsedDiff.topLevelResult().totalFilesChanged());
  }

  /**
   * The important totals test. The parser derives {@code totalAdditions()} structurally (summing
   * each hunk's added-line positions from java-diff-utils), never by counting {@code +} lines in
   * the raw text. This test recomputes the naive raw-text count independently and requires the two
   * to agree — independent validation that the structural derivation is correct on a real, messy
   * multi-file diff.
   */
  @Test
  void shouldValidateTotalAdditions() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    // Count lines starting with '+' but not '+++'
    long expectedAdditions =
        diffContent.lines().filter(line -> line.startsWith("+") && !line.startsWith("+++")).count();
    assertEquals(expectedAdditions, parsedDiff.topLevelResult().totalAdditions());
  }

  /**
   * The deletion-side twin of {@link #shouldValidateTotalAdditions()}: the structurally derived
   * {@code totalDeletions()} must equal an independent raw-text count of {@code -} lines (minus the
   * {@code ---} file headers) on the same fixture.
   */
  @Test
  void shouldValidateTotalDeletions() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_01.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    // Count lines starting with '-' but not '---'
    long expectedDeletions =
        diffContent.lines().filter(line -> line.startsWith("-") && !line.startsWith("---")).count();
    assertEquals(expectedDeletions, parsedDiff.topLevelResult().totalDeletions());
  }

  /**
   * Garbage-in behavior: an empty string must come back as an invalid parse with all-zero totals —
   * not an exception, and not a silently "valid" empty diff. A review pipeline will occasionally
   * hand the parser empty input; it has to fail loudly and cleanly, not mysteriously.
   */
  @Test
  void shouldHandleEmptyDiffString() {
    // Given
    String emptyDiff = "";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(emptyDiff);

    // Then
    assertFalse(parsedDiff.isValid());
    assertEquals(0, parsedDiff.topLevelResult().totalFilesChanged());
    assertEquals(0, parsedDiff.topLevelResult().totalAdditions());
    assertEquals(0, parsedDiff.topLevelResult().totalDeletions());
  }

  /**
   * Same contract as {@link #shouldHandleEmptyDiffString()} but for arbitrary non-diff text: the
   * parser must not throw an unhandled exception (java-diff-utils would happily choke on it) and
   * must report invalid with zero totals. This is the "don't crash the review on a bad PR"
   * guarantee.
   */
  @Test
  void shouldHandleMalformedDiffString() {
    // Given
    String malformedDiff = "hello world\nnot a diff";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(malformedDiff);

    // Then
    assertFalse(parsedDiff.isValid());
    assertEquals(0, parsedDiff.topLevelResult().totalFilesChanged());
    assertEquals(0, parsedDiff.topLevelResult().totalAdditions());
    assertEquals(0, parsedDiff.topLevelResult().totalDeletions());
  }

  /**
   * A subtle edge: a diff with file headers but zero hunks is structurally VALID (one file is
   * mentioned) yet has zero additions and zero deletions. The test pins that the parser does not
   * confuse "file present in the diff" with "file changed" — a PR can list files that ended up
   * unchanged, and the totals must stay honest about it.
   */
  @Test
  void shouldHandleDiffWithNoChanges() {
    // Given: A diff with file headers but no changes
    String noChangesDiff =
        """
        diff --git a/test.txt b/test.txt
        index 1234567..abcdef0 100644
        --- a/test.txt
        +++ b/test.txt
        """;

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(noChangesDiff);

    // Then
    assertTrue(parsedDiff.isValid()); // Valid diff structure, just no changes
    assertEquals(1, parsedDiff.topLevelResult().totalFilesChanged()); // One file mentioned
    assertEquals(0, parsedDiff.topLevelResult().totalAdditions());
    assertEquals(0, parsedDiff.topLevelResult().totalDeletions());
  }

  /**
   * The minimal end-to-end case: one file, one hunk, one deletion + two additions, written inline
   * so the expected totals (+2/-1) are trivially auditable by eye. Every aggregate assertion in the
   * fixture-based tests is ultimately grounded in cases like this, where the diff is small enough
   * to verify by reading it.
   */
  @Test
  void shouldHandleSingleFileSingleHunkDiff() {
    // Given: Minimal diff with one file and one hunk
    String singleFileDiff =
        """
        diff --git a/test.txt b/test.txt
        index 1234567..abcdef0 100644
        --- a/test.txt
        +++ b/test.txt
        @@ -1,2 +1,3 @@
         line1
        -line2
        +line2 modified
        +line3
        """;

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(singleFileDiff);

    // Then
    assertTrue(parsedDiff.isValid());
    assertEquals(1, parsedDiff.topLevelResult().totalFilesChanged());
    assertEquals(2, parsedDiff.topLevelResult().totalAdditions()); // +line2 modified, +line3
    assertEquals(1, parsedDiff.topLevelResult().totalDeletions()); // -line2

    // Validate file details
    assertEquals(1, parsedDiff.topLevelResult().diffedFiles().size());
    DiffedFile file = parsedDiff.topLevelResult().diffedFiles().get(0);
    assertEquals("test.txt", file.filePath());
    assertFalse(file.isDeleted());
    assertFalse(file.isCreatedNewInMergeRequest());
    assertFalse(file.isRenamed());
  }
}
