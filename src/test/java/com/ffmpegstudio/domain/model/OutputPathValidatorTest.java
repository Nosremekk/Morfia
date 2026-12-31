package com.ffmpegstudio.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("OutputPathValidator Domain Tests")
class OutputPathValidatorTest {

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    @DisplayName("Should reject null, empty, or blank output paths")
    void shouldRejectBlankOrNullOutput(String rawOutput) {
        Path input = tempDir.resolve("input.mp4");
        Optional<String> err = OutputPathValidator.validate(input, rawOutput);
        assertTrue(err.isPresent(), "Expected validation error for blank/null output");
    }

    @Test
    @DisplayName("Should reject invalid path syntax and root path without file name")
    void shouldRejectInvalidPathSyntaxAndRootPath() {
        Path input = tempDir.resolve("input.mp4");

        // NUL character is invalid in Linux/POSIX file paths
        Optional<String> nulErr = OutputPathValidator.validate(input, tempDir + "/bad\0name.mp4");
        assertTrue(nulErr.isPresent());
        assertTrue(nulErr.get().contains("inválido"));

        Optional<String> rootErr = OutputPathValidator.validate(input, "/");
        assertTrue(rootErr.isPresent());
    }

    @Test
    @DisplayName("Should reject output matching input (exact and non-normalized ./.. segments)")
    void shouldRejectExactAndNonNormalizedSamePath() {
        Path input = tempDir.resolve("clip.mp4");

        // Exact match
        Optional<String> exactErr = OutputPathValidator.validate(input, input.toString());
        assertTrue(exactErr.isPresent());
        assertTrue(exactErr.get().contains("sobrescreveria"));

        // Non-normalized via ./ and sub/../
        Path nonNormalized = tempDir.resolve(".").resolve("nested").resolve("..").resolve("clip.mp4");
        Optional<String> normErr = OutputPathValidator.validate(input, nonNormalized.toString());
        assertTrue(normErr.isPresent());
        assertTrue(normErr.get().contains("sobrescreveria"));

        // Leading/trailing whitespace around colliding path
        Optional<String> paddedErr = OutputPathValidator.validate(input, "  " + input + "  ");
        assertTrue(paddedErr.isPresent());
    }

    @Test
    @DisplayName("Should reject output colliding with any entry in multi-input list while handling null elements safely")
    void shouldRejectMultiInputCollisions() {
        Path in1 = tempDir.resolve("part1.mp4");
        Path in2 = tempDir.resolve("part2.mp4");
        Path in3 = tempDir.resolve("part3.mp4");

        List<Path> inputsWithNull = Arrays.asList(in1, null, in2, in3);

        // Collides with second non-null input via non-normalized path
        String collidingWithIn2 = tempDir.resolve("sub").resolve("..").resolve("part2.mp4").toString();
        Optional<String> err2 = OutputPathValidator.validate(inputsWithNull, collidingWithIn2);
        assertTrue(err2.isPresent());

        // Collides with third input
        Optional<String> err3 = OutputPathValidator.validate(inputsWithNull, in3.toString());
        assertTrue(err3.isPresent());

        // Distinct output against multi-input list succeeds
        Optional<String> valid = OutputPathValidator.validate(inputsWithNull, tempDir.resolve("merged.mp4").toString());
        assertTrue(valid.isEmpty());
    }

    @Test
    @DisplayName("Should accept valid distinct output paths")
    void shouldAcceptValidDistinctOutputPaths() {
        Path input = tempDir.resolve("source.mp4");

        assertTrue(OutputPathValidator.validate(input, tempDir.resolve("source_converted.mp4").toString()).isEmpty());
        assertTrue(OutputPathValidator.validate(input, tempDir.resolve("out").resolve("source.mp4").toString()).isEmpty());
        assertTrue(OutputPathValidator.validate((Path) null, tempDir.resolve("standalone.mp4").toString()).isEmpty());
        assertTrue(OutputPathValidator.validate((List<Path>) null, "  " + tempDir.resolve("trimmed.mp4") + "  ").isEmpty());
    }
}
