package be.djebult.dto;

import java.nio.file.Path;

public record ScanItemDto(String relativePath, String name) {
    public static ScanItemDto from(Path root, Path path) {
        String relativePath = root.relativize(path).toString().replace('\\', '/');
        return new ScanItemDto(relativePath, path.getFileName().toString());
    }
}
