package com.foodnova.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

/** Forecast dataset row. Deleted, not flagged, when its order is cancelled. */
@Entity
@Table(name = "demand_fact")
public class DemandFact {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "order_id") private Long orderId;
    @Column(name = "canteen_id") private Long canteenId;
    @Column(name = "menu_item_id") private Long menuItemId;
    @Column(name = "sale_date") private LocalDate saleDate;
    @Column(name = "slot_start") private LocalTime slotStart;
    @Enumerated(EnumType.STRING) private Channel channel;
    private int qty;

    public DemandFact() {}

    public DemandFact(Long orderId, Long canteenId, Long menuItemId, LocalDate saleDate,
                      LocalTime slotStart, Channel channel, int qty) {
        this.orderId = orderId; this.canteenId = canteenId; this.menuItemId = menuItemId;
        this.saleDate = saleDate; this.slotStart = slotStart; this.channel = channel; this.qty = qty;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getCanteenId() { return canteenId; }
    public Long getMenuItemId() { return menuItemId; }
    public LocalDate getSaleDate() { return saleDate; }
    public LocalTime getSlotStart() { return slotStart; }
    public Channel getChannel() { return channel; }
    public int getQty() { return qty; }
}
