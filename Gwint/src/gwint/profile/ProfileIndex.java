package gwint.profile;

import java.util.ArrayList;
import java.util.List;

public final class ProfileIndex {

    private int schemaVersion = 1;
    private String activeProfileId;
    private List<Summary> profiles = new ArrayList<>();

    public ProfileIndex() {
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getActiveProfileId() {
        return activeProfileId;
    }

    public void setActiveProfileId(String activeProfileId) {
        this.activeProfileId = activeProfileId;
    }

    public List<Summary> getProfiles() {
        return profiles;
    }

    public void setProfiles(List<Summary> profiles) {
        this.profiles = profiles == null ? new ArrayList<>() : profiles;
    }

    public Summary add(String id, String name, String updatedAt) {
        Summary summary = new Summary(id, name, updatedAt);
        profiles.removeIf(item -> item != null && id.equals(item.getId()));
        profiles.add(summary);
        return summary;
    }

    public void remove(String id) {
        profiles.removeIf(item -> item != null && id.equals(item.getId()));
    }

    public static final class Summary {

        private String id;
        private String name;
        private String updatedAt;

        public Summary() {
        }

        public Summary(String id, String name, String updatedAt) {
            this.id = id;
            this.name = name;
            this.updatedAt = updatedAt;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getUpdatedAt() {
            return updatedAt;
        }
    }
}
