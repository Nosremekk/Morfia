package com.ffmpegstudio.domain.model;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Pure-domain validator for output file paths preventing blank, malformed,
 * or input-overwriting destinations before execution or enqueueing.
 */
public final class OutputPathValidator {

    private OutputPathValidator() {}

    public static Optional<String> validate(Path inputPath, String rawOutputPath) {
        return validate(inputPath == null ? List.of() : List.of(inputPath), rawOutputPath);
    }

    public static Optional<String> validate(List<Path> inputPaths, String rawOutputPath) {
        if (rawOutputPath == null || rawOutputPath.isBlank()) {
            return Optional.of("Informe um caminho de saída válido.");
        }

        final Path parsedOutput;
        try {
            parsedOutput = Path.of(rawOutputPath.trim());
        } catch (InvalidPathException e) {
            return Optional.of("Caminho de saída inválido: " + e.getReason());
        }

        Path normalizedOutput = parsedOutput.toAbsolutePath().normalize();
        if (normalizedOutput.getFileName() == null) {
            return Optional.of("O caminho de saída deve apontar para um arquivo válido.");
        }

        if (inputPaths != null) {
            for (Path inputPath : inputPaths) {
                if (inputPath != null && inputPath.toAbsolutePath().normalize().equals(normalizedOutput)) {
                    return Optional.of("O arquivo de saída não pode ser igual ao arquivo de entrada (isso sobrescreveria o original).");
                }
            }
        }

        return Optional.empty();
    }
}
