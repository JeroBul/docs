package be.djebult.model;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "file_entry", uniqueConstraints = @UniqueConstraint(columnNames = "relative_path"))
public class FileEntry extends PanacheEntity {
    @Column(name = "relative_path", nullable = false)
    public String relativePath;

    @Column(nullable = false)
    public String name;

    public String extension;

    @Column(name = "size_bytes")
    public long sizeBytes;

    @Column(name = "mime_type")
    public String mimeType;

    @Column(name = "modified_at")
    public Instant modifiedAt;

    @Column(name = "indexed_at", nullable = false)
    public Instant indexedAt = Instant.now();

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "file_tag",
        joinColumns = @JoinColumn(name = "file_id"),
        inverseJoinColumns = @JoinColumn(name = "tag_id"))
    public Set<Tag> tags = new HashSet<>();

    public static FileEntry findByRelativePath(String relativePath) {
        return find("relativePath", relativePath).firstResult();
    }
}
