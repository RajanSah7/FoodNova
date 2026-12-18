package com.foodnova.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "customer_order")
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "canteen_id")
    private Canteen canteen;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "slot_id")
    private Slot slot;
    @Column(name = "order_date") private LocalDate orderDate;
    @Column(name = "seq_no") private int seqNo;
    @Column(name = "token_no") private String tokenNo;
    @Enumerated(EnumType.STRING) private Channel channel;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id")
    private User user;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "guest_session_id")
    private GuestSession guestSession;
    @Column(name = "customer_name") private String customerName;
    @Enumerated(EnumType.STRING) private OrderStatus status;
    @Column(name = "placed_at") private LocalDateTime placedAt;
    @Column(name = "promised_ready_at") private LocalDateTime promisedReadyAt;
    /** What the customer sees. Only ever moves earlier. */
    @Column(name = "displayed_ready_at") private LocalDateTime displayedReadyAt;
    /** Internal estimate used for scheduling. May move later than displayed. */
    @Column(name = "estimated_ready_at") private LocalDateTime estimatedReadyAt;
    @Column(name = "ready_at") private LocalDateTime readyAt;
    @Column(name = "collected_at") private LocalDateTime collectedAt;
    @Column(name = "cancelled_at") private LocalDateTime cancelledAt;
    private String shelf;
    @Column(name = "total_amount") private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING) @Column(name = "payment_status") private PaymentStatus paymentStatus;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method") private PaymentMethod paymentMethod;
    @Column(name = "track_code") private String trackCode;
    @Column(name = "qr_signature") private String qrSignature;
    @Column(name = "delay_notified") private boolean delayNotified;
    @Column(name = "collected_via") private String collectedVia;
    @Version private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
    }

    /** Monotone display rule: the shown time may move earlier, never later. */
    public void offerEstimate(LocalDateTime newEstimate) {
        this.estimatedReadyAt = newEstimate;
        if (displayedReadyAt == null || newEstimate.isBefore(displayedReadyAt)) {
            this.displayedReadyAt = newEstimate;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Canteen getCanteen() { return canteen; }
    public void setCanteen(Canteen canteen) { this.canteen = canteen; }
    public Slot getSlot() { return slot; }
    public void setSlot(Slot slot) { this.slot = slot; }
    public LocalDate getOrderDate() { return orderDate; }
    public void setOrderDate(LocalDate orderDate) { this.orderDate = orderDate; }
    public int getSeqNo() { return seqNo; }
    public void setSeqNo(int seqNo) { this.seqNo = seqNo; }
    public String getTokenNo() { return tokenNo; }
    public void setTokenNo(String tokenNo) { this.tokenNo = tokenNo; }
    public Channel getChannel() { return channel; }
    public void setChannel(Channel channel) { this.channel = channel; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public GuestSession getGuestSession() { return guestSession; }
    public void setGuestSession(GuestSession guestSession) { this.guestSession = guestSession; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }
    public LocalDateTime getPlacedAt() { return placedAt; }
    public void setPlacedAt(LocalDateTime placedAt) { this.placedAt = placedAt; }
    public LocalDateTime getPromisedReadyAt() { return promisedReadyAt; }
    public void setPromisedReadyAt(LocalDateTime promisedReadyAt) { this.promisedReadyAt = promisedReadyAt; }
    public LocalDateTime getDisplayedReadyAt() { return displayedReadyAt; }
    public void setDisplayedReadyAt(LocalDateTime displayedReadyAt) { this.displayedReadyAt = displayedReadyAt; }
    public LocalDateTime getEstimatedReadyAt() { return estimatedReadyAt; }
    public void setEstimatedReadyAt(LocalDateTime estimatedReadyAt) { this.estimatedReadyAt = estimatedReadyAt; }
    public LocalDateTime getReadyAt() { return readyAt; }
    public void setReadyAt(LocalDateTime readyAt) { this.readyAt = readyAt; }
    public LocalDateTime getCollectedAt() { return collectedAt; }
    public void setCollectedAt(LocalDateTime collectedAt) { this.collectedAt = collectedAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
    public String getShelf() { return shelf; }
    public void setShelf(String shelf) { this.shelf = shelf; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getTrackCode() { return trackCode; }
    public void setTrackCode(String trackCode) { this.trackCode = trackCode; }
    public String getQrSignature() { return qrSignature; }
    public void setQrSignature(String qrSignature) { this.qrSignature = qrSignature; }
    public boolean isDelayNotified() { return delayNotified; }
    public void setDelayNotified(boolean delayNotified) { this.delayNotified = delayNotified; }
    public String getCollectedVia() { return collectedVia; }
    public void setCollectedVia(String collectedVia) { this.collectedVia = collectedVia; }
    public long getVersion() { return version; }
    public List<OrderItem> getItems() { return items; }
}
