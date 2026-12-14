package be.djebult.resource;

import be.djebult.dto.FileEntryDto;
import be.djebult.dto.FileTagUpdate;
import be.djebult.dto.IndexRequest;
import be.djebult.dto.ScanItemDto;
import be.djebult.model.FileEntry;
import be.djebult.model.Tag;
import be.djebult.dto.TagDto;
import be.djebult.service.FileService;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

@jakarta.ws.rs.Path("/api")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class FileResource {
    private final FileService fileService;

    public FileResource(FileService fileService) {
        this.fileService = fileService;
    }

    @GET
    @jakarta.ws.rs.Path("/scan")
    @Produces(MediaType.APPLICATION_JSON)
    public List<ScanItemDto> scan() {
        try {
            Path root = fileService.root();
            return fileService.scanUnindexed().stream()
                .map(path -> ScanItemDto.from(root, path))
                .toList();
        } catch (IOException exception) {
            throw new InternalServerErrorException(exception.getMessage());
        }
    }

    @POST
    @jakarta.ws.rs.Path("/files/index-all")
    public List<FileEntryDto> indexAll() {
        try {
            return fileService.indexAll().stream().map(FileEntryDto::from).toList();
        } catch (IOException | IllegalStateException exception) {
            throw new InternalServerErrorException(exception.getMessage());
        }
    }

    @POST
    @jakarta.ws.rs.Path("/files/index")
    public List<FileEntryDto> index(IndexRequest request) {
        if (request == null || request.relativePaths() == null) {
            throw new BadRequestException("relativePaths is required");
        }
        try {
            Path root = fileService.root();
            return request.relativePaths().stream()
                .map(relativePath -> root.resolve(relativePath).normalize())
                .map(path -> {
                    try {
                        return fileService.indexPath(path);
                    } catch (IOException exception) {
                        throw new InternalServerErrorException(exception.getMessage());
                    }
                })
                .map(FileEntryDto::from)
                .toList();
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(exception.getMessage());
        } catch (IOException exception) {
            throw new InternalServerErrorException(exception.getMessage());
        }
    }

    @GET
    @jakarta.ws.rs.Path("/files")
    public List<FileEntryDto> search(
        @QueryParam("q") String query,
        @QueryParam("tag") List<String> tags,
        @QueryParam("extension") String extension,
        @QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
        @QueryParam("size") @jakarta.ws.rs.DefaultValue("50") int size) {
        return fileService.search(query, tags, extension, page, size).stream()
            .map(FileEntryDto::from)
            .toList();
    }

    @GET
    @jakarta.ws.rs.Path("/files/{id}")
    public FileEntryDto get(@PathParam("id") Long id) {
        FileEntry file = FileEntry.findById(id);
        if (file == null) {
            throw new NotFoundException();
        }
        return FileEntryDto.from(file);
    }

    @PUT
    @Transactional
    @jakarta.ws.rs.Path("/files/{id}/tags")
    public FileEntryDto updateTags(@PathParam("id") Long id, FileTagUpdate update) {
        try {
            Set<String> tags = update == null ? Set.of() : update.tags();
            return FileEntryDto.from(fileService.replaceTags(id, tags));
        } catch (IllegalArgumentException exception) {
            throw new NotFoundException(exception.getMessage());
        }
    }

    @DELETE
    @Transactional
    @jakarta.ws.rs.Path("/files/{id}")
    public Response delete(@PathParam("id") Long id) {
        try {
            fileService.deleteFileEntry(id);
            return Response.noContent().build();
        } catch (IllegalArgumentException exception) {
            throw new NotFoundException(exception.getMessage());
        }
    }

    @GET
    @jakarta.ws.rs.Path("/tags")
    public List<TagDto> tags() {
        return Tag.<Tag>findAll().list().stream().map(TagDto::from).toList();
    }

    @GET
    @jakarta.ws.rs.Path("/tags/related")
    public List<String> relatedTags(
        @QueryParam("selected") List<String> selected,
        @QueryParam("q") String prefix) {
        return fileService.relatedTags(selected, prefix);
    }

    @GET
    @jakarta.ws.rs.Path("/files/{id}/open")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response open(@PathParam("id") Long id) {
        FileEntry file = FileEntry.findById(id);
        if (file == null) {
            throw new NotFoundException();
        }
        try {
            Path path = fileService.resolveOpenPath(file);
            String mediaType = file.mimeType == null ? MediaType.APPLICATION_OCTET_STREAM : file.mimeType;
            StreamingOutput output = stream -> {
                try (var input = Files.newInputStream(path)) {
                    input.transferTo(stream);
                }
            };
            return Response.ok(output)
                .header("Content-Type", mediaType)
                .header("Content-Disposition", "inline; filename=\"" + path.getFileName() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .build();
        } catch (IOException | IllegalArgumentException exception) {
            throw new NotFoundException(exception.getMessage());
        }
    }
}
