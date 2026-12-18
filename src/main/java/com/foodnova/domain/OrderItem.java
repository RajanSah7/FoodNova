package com.foodnova.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "order_item")
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "order_id")
    private Order order;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "menu_item_id")
    private MenuItem menuItem;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "batch_id")
    private Batch batch;
    private int qty;
    @Column(name = "unit_price") private BigDecimal unitPrice;
    @Column(name = "start_at") private LocalDateTime startAt;
    @Column(name = "finish_at") private LocalDateTime finishAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }
    public MenuItem getMenuItem() { return menuItem; }
    public void setMenuItem(MenuItem menuItem) { this.menuItem = menuItem; }
    public Batch getBatch() { return batch; }
    public void setBatch(Batch batch) { this.batch = batch; }
    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }
    public LocalDateTime getFinishAt() { return finishAt; }
    public void setFinishAt(LocalDateTime finishAt) { this.finishAt = finishAt; }
}
