package be.djebult.dto;

import java.util.Set;

public record IndexRequest(Set<String> relativePaths) {}
