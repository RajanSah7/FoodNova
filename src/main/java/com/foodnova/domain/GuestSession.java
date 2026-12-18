package com.foodnova.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A visitor with no account: name + phone, identified by a server-generated id kept in localStorage. */
@Entity
@Table(name = "guest_session")
public class GuestSession {
    @Id
    private String id;
    private String name;
    private String phone;
    @Column(name = "device_hash") private String deviceHash;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "last_seen_at") private LocalDateTime lastSeenAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getDeviceHash() { return deviceHash; }
    public void setDeviceHash(String deviceHash) { this.deviceHash = deviceHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
