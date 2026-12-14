package be.djebult.service;

import be.djebult.model.FileEntry;
import be.djebult.model.Tag;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.stream.Stream;

@ApplicationScoped
public class FileService {
    @ConfigProperty(name = "docs.directory")
    String configuredDirectory;

    @ConfigProperty(name = "docs.directory.max-depth", defaultValue = "20")
    int maxDepth;

    public Path root() throws IOException {
        Path root = Path.of(configuredDirectory).toAbsolutePath().normalize();
        if (!Files.exists(root) || !Files.isDirectory(root)) {
            throw new IOException("Configured directory does not exist: " + root);
        }
        return root.toRealPath();
    }

    public List<Path> scanUnindexed() throws IOException {
        Path root = root();
        try (Stream<Path> paths = Files.walk(root, maxDepth, FileVisitOption.FOLLOW_LINKS)) {
            return paths
                .filter(Files::isRegularFile)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> FileEntry.findByRelativePath(relativePath(root, path)) == null)
                .sorted(Comparator.comparing(path -> path.toString()))
                .toList();
        }
    }

    public List<FileEntry> indexAll() throws IOException {
        return scanUnindexed().stream()
            .map(path -> {
                try {
                    return indexPath(path);
                } catch (IOException exception) {
                    throw new IllegalStateException(exception);
                }
            })
            .toList();
    }

    @Transactional
    public FileEntry indexPath(Path path) throws IOException {
        Path root = root();
        Path resolved = path.toAbsolutePath().normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("Path is outside the configured directory");
        }
        if (!Files.isRegularFile(resolved) || Files.isSymbolicLink(resolved)) {
            throw new IllegalArgumentException("Path is not a regular file");
        }

        String relativePath = relativePath(root, resolved);
        FileEntry existing = FileEntry.findByRelativePath(relativePath);
        if (existing != null) {
            return existing;
        }

        String name = resolved.getFileName().toString();
        String extension = extension(name);
        FileEntry entry = new FileEntry();
        entry.relativePath = relativePath;
        entry.name = name;
        entry.extension = extension;
        entry.sizeBytes = Files.size(resolved);
        entry.mimeType = Objects.requireNonNullElse(Files.probeContentType(resolved), "application/octet-stream");
        entry.modifiedAt = Instant.ofEpochMilli(Files.getLastModifiedTime(resolved).toMillis());
        entry.persist();
        return entry;
    }

    @Transactional
    public FileEntry replaceTags(Long fileId, Set<String> tagNames) {
        FileEntry file = FileEntry.findById(fileId);
        if (file == null) {
            throw new IllegalArgumentException("File not found");
        }
        file.tags.clear();
        for (String rawName : tagNames == null ? Set.<String>of() : tagNames) {
            String name = normalizeTag(rawName);
            if (name.isBlank()) {
                continue;
            }
            Tag tag = Tag.findByName(name);
            if (tag == null) {
                tag = new Tag();
                tag.name = name;
                tag.persist();
            }
            file.tags.add(tag);
        }
        file.persist();
        return file;
    }

    @Transactional
    public void deleteFileEntry(Long fileId) {
        if (!FileEntry.deleteById(fileId)) {
            throw new IllegalArgumentException("File not found");
        }
    }

    public List<FileEntry> search(String query, List<String> tags, String extension, int page, int size) {
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<String> normalizedTags = normalizeTags(tags);
        String normalizedExtension = extension == null ? "" : extension.trim().toLowerCase(Locale.ROOT).replace(".", "");

        Map<String, Object> parameters = new HashMap<>();
        StringBuilder hql = new StringBuilder("from FileEntry f where 1 = 1 ");
        appendTagFilters(hql, parameters, normalizedTags);
        if (!normalizedQuery.isEmpty()) {
            hql.append("and lower(f.name) like :query ");
            parameters.put("query", "%" + normalizedQuery + "%");
        }
        if (!normalizedExtension.isEmpty()) {
            hql.append("and lower(f.extension) = :extension ");
            parameters.put("extension", normalizedExtension);
        }
        if (normalizedQuery.isEmpty() && normalizedTags.isEmpty() && normalizedExtension.isEmpty()) {
            return FileEntry.findAll()
                .page(Math.max(0, page), Math.max(1, size))
                .list();
        }
        return FileEntry.find(hql.toString(), parameters)
            .page(Math.max(0, page), Math.max(1, size))
            .list();
    }

    public List<String> relatedTags(List<String> selectedTags, String prefix) {
        List<String> normalizedTags = normalizeTags(selectedTags);
        String normalizedPrefix = prefix == null ? "" : normalizeTag(prefix);
        Map<String, Object> fileParameters = new HashMap<>();
        List<?> matchingFileIds = List.of();

        if (!normalizedTags.isEmpty()) {
            StringBuilder fileQuery = new StringBuilder("select f.id from FileEntry f where 1 = 1 ");
            appendTagFilters(fileQuery, fileParameters, normalizedTags);
            matchingFileIds = FileEntry.find(fileQuery.toString(), fileParameters).list();
            if (matchingFileIds.isEmpty()) {
                return List.of();
            }
        }

        Map<String, Object> tagParameters = new HashMap<>();
        StringBuilder tagQuery = new StringBuilder("select distinct t from Tag t ");
        if (!normalizedTags.isEmpty()) {
            tagQuery.append("where exists (select f.id from FileEntry f join f.tags fileTag ")
                .append("where f.id in :fileIds and fileTag = t) ");
            tagParameters.put("fileIds", matchingFileIds);
        }
        if (!normalizedPrefix.isEmpty()) {
            tagQuery.append(normalizedTags.isEmpty() ? "where " : "and ")
                .append("lower(t.name) like :prefix ");
            tagParameters.put("prefix", "%" + normalizedPrefix + "%");
        }

        List<Tag> related = tagParameters.isEmpty()
            ? Tag.find("order by name").list()
            : Tag.find(tagQuery.append("order by lower(t.name)").toString(), tagParameters).list();
        Set<String> selected = Set.copyOf(normalizedTags);
        return related.stream()
            .map(tag -> tag.name)
            .filter(name -> !selected.contains(name))
            .toList();
    }

    private void appendTagFilters(StringBuilder hql, Map<String, Object> parameters, List<String> tags) {
        for (int index = 0; index < tags.size(); index++) {
            String parameter = "tag" + index;
            hql.append("and exists (select matchedTag.id from FileEntry matched ")
                .append("join matched.tags matchedTag where matched = f ")
                .append("and lower(matchedTag.name) = :").append(parameter).append(") ");
            parameters.put(parameter, tags.get(index));
        }
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(tags.stream()
            .map(this::normalizeTag)
            .filter(name -> !name.isBlank())
            .collect(LinkedHashSet::new, LinkedHashSet::add, LinkedHashSet::addAll));
    }

    public Path resolveOpenPath(FileEntry file) throws IOException {
        Path root = root();
        Path resolved = root.resolve(file.relativePath).normalize();
        if (!resolved.startsWith(root) || !Files.isRegularFile(resolved) || Files.isSymbolicLink(resolved)) {
            throw new IllegalArgumentException("Indexed file is no longer accessible");
        }
        return resolved;
    }

    public String relativePath(Path root, Path path) {
        return root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    public String normalizeTag(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "-");
    }

    private String extension(String name) {
        int separator = name.lastIndexOf('.');
        return separator >= 0 ? name.substring(separator + 1).toLowerCase(Locale.ROOT) : "";
    }
}
