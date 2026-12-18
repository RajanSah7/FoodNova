package com.foodnova.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Reliability log entry: DELAYED, LATER_ESTIMATE_HIDDEN, ADMIN_OVERRIDE, REPLAY_BLOCKED ... */
@Entity
@Table(name = "order_event")
public class OrderEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "order_id") private Long orderId;
    private String type;
    private String detail;
    private String actor;
    @Column(name = "created_at") private LocalDateTime createdAt;

    public OrderEvent() {}

    public OrderEvent(Long orderId, String type, String detail, String actor, LocalDateTime createdAt) {
        this.orderId = orderId; this.type = type; this.detail = detail; this.actor = actor; this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public String getType() { return type; }
    public String getDetail() { return detail; }
    public String getActor() { return actor; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
