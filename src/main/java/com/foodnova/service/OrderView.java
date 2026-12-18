package com.foodnova.service;

import com.foodnova.domain.Order;
import com.foodnova.domain.OrderItem;
import com.foodnova.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Everything a customer needs without asking: what was ordered, when it's ready,
 * where to collect it, and whether it's paid. There is deliberately no queue
 * position, because orders cook in parallel and position means nothing.
 */
public record OrderView(Long id, String token, String channel, String status,
                        Long canteenId, String canteenName, String canteenNameTa, String canteenLocation,
                        LocalTime slotStart, LocalTime slotEnd,
                        LocalDateTime placedAt, LocalDateTime readyAt, LocalDateTime readyActualAt,
                        String shelf, BigDecimal total, boolean paid, String paymentMethod,
                        String trackCode, String qr, boolean canCancel, boolean delayed,
                        String customerName, List<Line> items) {

    public record Line(Long menuItemId, String name, String nameTa, String icon, int qty,
                       BigDecimal unitPrice, String station, LocalDateTime startAt, LocalDateTime finishAt) {}

    public static OrderView of(Order o, String qrPayload, LocalDateTime now) {
        List<Line> lines = o.getItems().stream().map(OrderView::line).toList();
        boolean cancellable = o.getStatus() == OrderStatus.PLACED
                && o.getItems().stream().allMatch(i -> i.getStartAt().isAfter(now));
        return new OrderView(o.getId(), o.getTokenNo(), o.getChannel().name(), o.getStatus().name(),
                o.getCanteen().getId(), o.getCanteen().getName(), o.getCanteen().getNameTa(), o.getCanteen().getLocation(),
                o.getSlot().getStartTime(), o.getSlot().getEndTime(),
                o.getPlacedAt(), o.getDisplayedReadyAt(), o.getReadyAt(),
                o.getShelf(), o.getTotalAmount(), o.getPaymentStatus().name().equals("PAID"), o.getPaymentMethod().name(),
                o.getTrackCode(), qrPayload, cancellable, o.getStatus() == OrderStatus.DELAYED,
                o.getCustomerName() != null ? o.getCustomerName()
                        : o.getGuestSession() != null ? o.getGuestSession().getName()
                        : o.getUser() != null ? o.getUser().getDisplayName() : null,
                lines);
    }

    private static Line line(OrderItem i) {
        var m = i.getMenuItem();
        return new Line(m.getId(), m.getName(), m.getNameTa(), m.getIcon(), i.getQty(), i.getUnitPrice(),
                m.getStation().getCode(), i.getStartAt(), i.getFinishAt());
    }
}
