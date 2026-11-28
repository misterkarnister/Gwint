package gwint.profile;

public final class ProfileStorageException extends RuntimeException {

    public ProfileStorageException(String message) {
        super(message);
    }

    public ProfileStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
