package com.sono99.diffparser.impl.generic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sono99.diffparser.impl.generic.model.DiffChunk;
import com.sono99.diffparser.impl.generic.model.DiffedFile;
import com.sono99.diffparser.impl.generic.model.ParsedDiff;
import com.sono99.diffparser.impl.utils.BasicTestHelper;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

/**
 * Line-level tests against {@code git_diff_02.diff}: a single-file diff of DiffParserService.java
 * itself with one hand-crafted line addition and one line modification. The fixture is deliberately
 * small and known by heart, so these tests can assert exact indices — which chunk line corresponds
 * to which file line — without ambiguity.
 */
@SpringBootTest
@ContextConfiguration(classes = {DiffParserService.class})
class ParseDiffWithLineAdditionAndModificationTest {

  private static final Logger LOGGER =
      LoggerFactory.getLogger(ParseDiffWithLineAdditionAndModificationTest.class);

  @Autowired private DiffParserService diffParserService;

  /**
   * Sanity check that the Spring context wires {@link DiffParserService} at all — same fast,
   * obvious failure signal as in {@code DiffParserServiceTest}.
   */
  @Test
  void contextLoads() {
    assertNotNull(diffParserService);
  }

  /**
   * Smoke test for the second fixture. git_diff_02.diff is a single-file diff of this very service
   * (DiffParserService.java) with a hand-crafted addition and modification, which is what makes it
   * the right fixture for pinning line-level behavior. This test just confirms the parse is valid
   * and the original text is preserved.
   */
  @Test
  void shouldParseGitDiff02Successfully() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_02.diff");

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertNotNull(parsedDiff);
    assertTrue(parsedDiff.isValid());
    assertEquals(diffContent, parsedDiff.originalDiffContent());
  }

  /**
   * File-location check: the fixture's single file must be findable by its exact path. Trivial on
   * its own, but every subsequent test in this class filters the parsed files by this path — if the
   * lookup ever broke, those tests would fail for the wrong reason, so it is worth pinning
   * separately.
   */
  @Test
  void shouldIdentifyDiffParserServiceFile() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_02.diff");
    String targetFilePath =
        "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/service/DiffParserService.java";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertNotNull(parsedDiff);
    assertTrue(parsedDiff.isValid());
    DiffedFile diffedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(targetFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(diffedFile, "DiffParserService.java should be found in the parsed diff");
    assertEquals(targetFilePath, diffedFile.filePath());
  }

  /**
   * The core line-level test of this class. The fixture's hunk header is {@code @@ -42,11
   * +42,12 @@}: the source side spans 1-based lines 42-52 (0-based 41-51) and the target side 42-53
   * (0-based 41-52) — one line longer because the hunk adds a line. The test pins both coordinate
   * systems (0-based indices AND the 1-based {@code getStartLine}/{@code getEndLine}) and checks
   * the chunk content line by line, including which lines are context, added, or modified. This is
   * exactly the mapping a review rule needs: "the change lives in lines 42-53 of the new file."
   */
  @Test
  void shouldValidateLineRangesForSpecificChanges() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_02.diff");
    String targetFilePath =
        "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/service/DiffParserService.java";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile diffedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(targetFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(diffedFile, "DiffParserService.java should be found");
    assertFalse(diffedFile.diffChunks().isEmpty(), "DiffedFile should have chunks");

    DiffChunk diffChunk = diffedFile.diffChunks().get(0); // Assuming one chunk for simplicity

    // --- Validate LineRange startLine and endLine (0-based indices) ---
    // Hunk header: @@ -42,11 +42,12 @@
    // Source: starts at 1-based line 42, spans 11 lines (including line 42) meaning lines (42-52)
    // -> 0-based indices 41-51
    // Target: starts at 1-based line 42, spans 12 lines (including line 42) meaning lines (42-53)
    // -> 0-based indices 41-52

    assertNotNull(diffChunk.sourceLineRange(), "Source line range should not be null");
    assertEquals(
        41, diffChunk.sourceLineRange().startLineIndex(), "Source start line should be 41");
    assertEquals(
        42, diffChunk.sourceLineRange().getStartLine(), "Source 1-based start line should be 42");
    assertEquals(
        52, diffChunk.sourceLineRange().getEndLine(), "Source 1-based end line should be 52");

    assertNotNull(diffChunk.targetLineRange(), "Target line range should not be null");
    assertEquals(
        41, diffChunk.targetLineRange().startLineIndex(), "Target start line should be 41");
    assertEquals(52, diffChunk.targetLineRange().endLineIndex(), "Target end line should be 52");
    assertEquals(
        42, diffChunk.targetLineRange().getStartLine(), "Target 1-based start line should be 42");
    assertEquals(
        53, diffChunk.targetLineRange().getEndLine(), "Target 1-based end line should be 53");

    // --- Validate Content of originalGitHubChunk ---
    // Source chunk content validation
    List<String> sourceLines = diffChunk.sourceLineRange().originalGitHubChunk().getLines();
    assertFalse(sourceLines.isEmpty(), "Source lines should not be empty");
    assertTrue(
        sourceLines.get(0).contains("public ParsedDiff parseUnifiedDiff(String diffContent) {"),
        "Source first line content mismatch");
    assertTrue(
        sourceLines.get(10).contains(".map(this::convertUnifiedDiffFile)"),
        "Source last line content mismatch");
    assertTrue(
        sourceLines.get(7).contains("// (b) Convert to our domain model"),
        "Source modified line content mismatch");

    // Target chunk content validation
    List<String> targetLines = diffChunk.targetLineRange().originalGitHubChunk().getLines();
    assertFalse(targetLines.isEmpty(), "Target lines should not be empty");

    assertTrue(
        targetLines.get(0).contains("public ParsedDiff parseUnifiedDiff(String diffContent) {"),
        "Target first line content mismatch");

    assertTrue(
        targetLines.get(2).contains("      // (a) Parse using java-diff-utils library"),
        "Target added line content mismatch");

    assertTrue(
        targetLines.get(3).contains("// added a dummy line at line number 45 of this file."),
        "Target added line content mismatch");

    assertTrue(
        targetLines
            .get(8)
            .contains("      // (b) Convert to our domain model (dummy modification line 50)"),
        "Target modified line content mismatch");
    assertTrue(
        targetLines.get(11).contains(".map(this::convertUnifiedDiffFile)"),
        "Target last line content mismatch");
  }

  /**
   * Pinpoints a single added line (the dummy comment at new-file line 45) and verifies it sits at
   * the exact expected index inside the target chunk. The interesting part is the coordinate
   * arithmetic: the chunk starts at 0-based index 41, so chunk element 3 is new-file line 45 — an
   * off-by-one anywhere in that chain would misattribute the change.
   */
  @Test
  void shouldDetectLineAdditionAtSpecificLine() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_02.diff");
    String targetFilePath =
        "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/service/DiffParserService.java";
    String addedLineContent =
        "      // added a dummy line at line number 45 of this file."; // Note: leading spaces

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile diffedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(targetFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(diffedFile, "DiffParserService.java should be found");
    assertFalse(diffedFile.diffChunks().isEmpty(), "DiffedFile should have chunks");

    DiffChunk diffChunk = diffedFile.diffChunks().get(0); // Assuming one chunk for simplicity

    // Validate target line range accounts for the added line
    assertNotNull(diffChunk.targetLineRange(), "Target line range should not be null");
    assertEquals(
        41, diffChunk.targetLineRange().startLineIndex(), "Target start line should be 41");
    assertEquals(52, diffChunk.targetLineRange().endLineIndex(), "Target end line should be 52");

    // Validate the added line content is present in the target chunk
    List<String> targetLines = diffChunk.targetLineRange().originalGitHubChunk().getLines();
    assertTrue(
        targetLines.contains(addedLineContent), "Target chunk should contain the added line");
    assertEquals(
        addedLineContent, targetLines.get(3), "Added line content mismatch at expected index");
  }

  /**
   * The addition-side twin for a MODIFIED line (the "(b) Convert..." comment at new-file line 50).
   * A modification is a deletion on the source side and an addition on the target side at once;
   * this test confirms the modified line shows up in the target chunk at the expected index (chunk
   * element 8 = 0-based 49 = 1-based line 50). The LOGGER lines are deliberate: when this ever
   * fails, the dump makes an off-by-one diagnosable without a debugger.
   */
  @Test
  void shouldDetectLineModificationAtSpecificLine() throws IOException {
    // Given
    String diffContent = BasicTestHelper.readTestResourceToString("git_diff_02.diff");
    String targetFilePath =
        "diff-parser/src/main/java/com/sono99/diffparser/impl/generic/service/DiffParserService.java";
    String modifiedLineContent =
        "      // (b) Convert to our domain model (dummy modification line 50)";

    // When
    ParsedDiff parsedDiff = diffParserService.parseUnifiedDiff(diffContent);

    // Then
    assertTrue(parsedDiff.isValid());
    DiffedFile diffedFile =
        parsedDiff.topLevelResult().diffedFiles().stream()
            .filter(file -> file.filePath().equals(targetFilePath))
            .findFirst()
            .orElse(null);

    assertNotNull(diffedFile, "DiffParserService.java should be found");
    assertFalse(diffedFile.diffChunks().isEmpty(), "DiffedFile should have chunks");

    DiffChunk diffChunk = diffedFile.diffChunks().get(0); // Assuming one chunk for simplicity

    // Validate target line range accounts for the modified line
    assertNotNull(diffChunk.targetLineRange(), "Target line range should not be null");
    assertEquals(
        41, diffChunk.targetLineRange().startLineIndex(), "Target start line should be 41");
    assertEquals(52, diffChunk.targetLineRange().endLineIndex(), "Target end line should be 52");

    // Validate the modified line content is present in the target chunk
    List<String> targetLines = diffChunk.targetLineRange().originalGitHubChunk().getLines();
    LOGGER.info("--- Debugging shouldDetectLineModificationAtSpecificLine ---");
    LOGGER.info("Target Lines (size {}): {}", targetLines.size(), targetLines);
    LOGGER.info("Expected Modified Line: {}", modifiedLineContent);
    LOGGER.info("----------------------------------------------------------");

    assertTrue(
        targetLines.contains(modifiedLineContent), "Target chunk should contain the modified line");
    assertEquals(
        modifiedLineContent,
        targetLines.get(8),
        "Modified line content mismatch at expected index");
  }
}
