package net.coreprotect.event;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class CustomBlockRollbackEvent extends Event {

    public enum Operation {
        ROLLBACK,
        RESTORE
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final Location location;
    private final String initiator;
    private final String integrationId;
    private final String payload;
    private final Operation operation;
    private final boolean present;

    public CustomBlockRollbackEvent(Location location, String initiator, String integrationId, String payload, Operation operation, boolean present) {
        super(!Bukkit.isPrimaryThread());
        this.location = location.clone();
        this.initiator = initiator;
        this.integrationId = integrationId;
        this.payload = payload;
        this.operation = operation;
        this.present = present;
    }

    public Location getLocation() {
        return location.clone();
    }

    public String getInitiator() {
        return initiator;
    }

    public String getIntegrationId() {
        return integrationId;
    }

    public String getPayload() {
        return payload;
    }

    public Operation getOperation() {
        return operation;
    }

    public boolean shouldBePresent() {
        return present;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
