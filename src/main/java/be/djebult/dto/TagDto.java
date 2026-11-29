package be.djebult.dto;

import be.djebult.model.Tag;

public record TagDto(Long id, String name) {
    public static TagDto from(Tag tag) {
        return new TagDto(tag.id, tag.name);
    }
}
