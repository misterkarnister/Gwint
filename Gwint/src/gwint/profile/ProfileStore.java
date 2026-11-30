package gwint.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;

public final class ProfileStore {

    private static final String INDEX_FILE = "index.json";

    private final Path root;
    private final Path indexFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public ProfileStore(Path root) {
        this.root = root.toAbsolutePath().normalize();
        this.indexFile = root.resolve(INDEX_FILE);
    }

    public Path root() {
        return root;
    }

    public ProfileIndex loadIndex() {
        if (!Files.exists(indexFile)) {
            return new ProfileIndex();
        }
        try {
            ProfileIndex index = gson.fromJson(
                    Files.readString(indexFile, StandardCharsets.UTF_8), ProfileIndex.class);
            return index == null ? new ProfileIndex() : index;
        } catch (IOException | JsonParseException e) {
            quarantineQuietly(indexFile);
            return rebuildIndex();
        }
    }

    public PlayerProfile loadProfile(String id) {
        validateId(id);
        Path file = profileFile(id);
        if (!Files.exists(file)) {
            throw new ProfileStorageException("Profile file is missing: " + file);
        }
        try {
            PlayerProfile profile = gson.fromJson(
                    Files.readString(file, StandardCharsets.UTF_8), PlayerProfile.class);
            if (profile == null) {
                quarantineQuietly(file);
                throw new ProfileStorageException("Profile file is empty: " + file);
            }
            profile.setId(id);
            return profile;
        } catch (IOException | JsonParseException e) {
            quarantineQuietly(file);
            throw new ProfileStorageException("Cannot read profile " + id, e);
        }
    }

    public void saveProfile(PlayerProfile profile) {
        if (profile == null) {
            throw new ProfileStorageException("Cannot save a null profile");
        }
        validateId(profile.getId());
        writeJson(profileFile(profile.getId()), profile);
    }

    public void saveIndex(ProfileIndex index) {
        writeJson(indexFile, index);
    }

    public void deleteProfile(String id) {
        validateId(id);
        try {
            Files.deleteIfExists(profileFile(id));
        } catch (IOException e) {
            throw new ProfileStorageException("Cannot delete profile " + id, e);
        }
    }

    private ProfileIndex rebuildIndex() {
        ProfileIndex index = new ProfileIndex();
        if (!Files.isDirectory(root)) {
            return index;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(root, "*.json")) {
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                if (fileName.equals(INDEX_FILE) || fileName.endsWith(".json.json")) {
                    continue;
                }
                String id = fileName.substring(0, fileName.length() - ".json".length());
                try {
                    validateId(id);
                    index.add(id, "Recovered profile", Instant.now().toString());
                } catch (ProfileStorageException ignored) {
                    continue;
                }
            }
        } catch (IOException ignored) {
            return new ProfileIndex();
        }
        return index;
    }

    private Path profileFile(String id) {
        return root.resolve(id + ".json");
    }

    private void writeJson(Path target, Object value) {
        try {
            Files.createDirectories(root);
            if (Files.exists(target)) {
                Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            Path temp = Files.createTempFile(root, target.getFileName() + ".", ".tmp");
            try {
                Files.writeString(temp, gson.toJson(value), StandardCharsets.UTF_8);
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new ProfileStorageException("Cannot write " + target, e);
        }
    }

    private void validateId(String id) {
        if (id == null) {
            throw new ProfileStorageException("Invalid profile id: null");
        }
        try {
            UUID parsed = UUID.fromString(id);
            if (!parsed.toString().equals(id)) {
                throw new IllegalArgumentException("non-canonical id");
            }
        } catch (IllegalArgumentException e) {
            throw new ProfileStorageException("Invalid profile id: " + id, e);
        }
    }

    private void quarantineQuietly(Path file) {
        try {
            if (Files.exists(file)) {
                Path target = file.resolveSibling(
                        file.getFileName() + ".corrupt-" + System.currentTimeMillis());
                Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            return;
        }
    }
}
