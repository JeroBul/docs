package be.djebult.dto;

import be.djebult.model.FileEntry;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

public record FileEntryDto(
    Long id,
    String name,
    String relativePath,
    String extension,
    long sizeBytes,
    String mimeType,
    Instant modifiedAt,
    Instant indexedAt,
    Set<String> tags,
    String openUrl
) {
    public static FileEntryDto from(FileEntry file) {
        return new FileEntryDto(
            file.id,
            file.name,
            file.relativePath,
            file.extension,
            file.sizeBytes,
            file.mimeType,
            file.modifiedAt,
            file.indexedAt,
            file.tags.stream().map(tag -> tag.name).collect(Collectors.toSet()),
            "/api/files/" + file.id + "/open");
    }
}
