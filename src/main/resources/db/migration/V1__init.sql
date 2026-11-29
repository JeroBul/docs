CREATE SEQUENCE IF NOT EXISTS hibernate_sequence START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS file_entry_SEQ START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE IF NOT EXISTS tag_SEQ START WITH 1 INCREMENT BY 50;

CREATE TABLE IF NOT EXISTS file_entry (
    id bigint PRIMARY KEY,
    relative_path varchar(2048) NOT NULL,
    name varchar(1024) NOT NULL,
    extension varchar(255),
    size_bytes bigint,
    mime_type varchar(255),
    modified_at timestamp,
    indexed_at timestamp NOT NULL,
    CONSTRAINT uk_file_entry_relative_path UNIQUE (relative_path)
);

CREATE TABLE IF NOT EXISTS tag (
    id bigint PRIMARY KEY,
    name varchar(255) NOT NULL,
    CONSTRAINT uk_tag_name UNIQUE (name)
);

CREATE TABLE IF NOT EXISTS file_tag (
    file_id bigint NOT NULL,
    tag_id bigint NOT NULL,
    PRIMARY KEY (file_id, tag_id),
    CONSTRAINT fk_file_tag_file FOREIGN KEY (file_id) REFERENCES file_entry(id) ON DELETE CASCADE,
    CONSTRAINT fk_file_tag_tag FOREIGN KEY (tag_id) REFERENCES tag(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_file_entry_name ON file_entry (name);
CREATE INDEX IF NOT EXISTS idx_file_entry_extension ON file_entry (extension);
CREATE INDEX IF NOT EXISTS idx_tag_name ON tag (name);
