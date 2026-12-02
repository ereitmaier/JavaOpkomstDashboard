package nl.hjo.opkomst.model;

import javafx.beans.property.*;

public class PlayerAttendance {
    private final IntegerProperty id = new SimpleIntegerProperty();
    private final StringProperty firstName = new SimpleStringProperty();
    private final IntegerProperty groupId = new SimpleIntegerProperty();
    private final ObjectProperty<StatusOption> status = new SimpleObjectProperty<>();

    public PlayerAttendance(int id, String firstName, int groupId, String statusCode) {
        this.id.set(id);
        this.firstName.set(firstName != null ? firstName.trim() : "");
        this.groupId.set(groupId);
        this.status.set(StatusOption.fromCode(statusCode));
    }

    public int getId() { return id.get(); }
    public String getFirstName() { return firstName.get(); }
    public int getGroupId() { return groupId.get(); }
    public String getGroupLabel() { return "Groep " + groupId.get(); }

    public StatusOption getStatus() { return status.get(); }
    public void setStatus(StatusOption status) { this.status.set(status); }
    public ObjectProperty<StatusOption> statusProperty() { return status; }
}