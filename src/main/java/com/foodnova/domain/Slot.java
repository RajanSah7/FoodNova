package com.foodnova.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "slot")
public class Slot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "canteen_id")
    private Canteen canteen;
    @Column(name = "slot_date") private LocalDate slotDate;
    @Column(name = "start_time") private LocalTime startTime;
    @Column(name = "end_time") private LocalTime endTime;
    private int capacity;
    /** Part of capacity held back for cash / walk-in customers. Guests draw from the online share. */
    @Column(name = "walkin_reserve") private int walkinReserve;
    @Column(name = "online_booked") private int onlineBooked;
    @Column(name = "walkin_booked") private int walkinBooked;
    @Version private long version;

    public int onlineCapacity() { return capacity - walkinReserve; }

    /** Online orders (student + guest) may use only the online share. */
    public boolean hasOnlineRoom() { return onlineBooked < onlineCapacity(); }

    /**
     * Walk-ins use their reserve first, then any online capacity left unbooked,
     * so a cash customer is never turned away while the slot has room.
     */
    public boolean hasWalkinRoom() { return onlineBooked + walkinBooked < capacity; }

    public int totalBooked() { return onlineBooked + walkinBooked; }

    public LocalDateTime startAt() { return slotDate.atTime(startTime); }
    public LocalDateTime endAt() { return slotDate.atTime(endTime); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Canteen getCanteen() { return canteen; }
    public void setCanteen(Canteen canteen) { this.canteen = canteen; }
    public LocalDate getSlotDate() { return slotDate; }
    public void setSlotDate(LocalDate slotDate) { this.slotDate = slotDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public int getWalkinReserve() { return walkinReserve; }
    public void setWalkinReserve(int walkinReserve) { this.walkinReserve = walkinReserve; }
    public int getOnlineBooked() { return onlineBooked; }
    public void setOnlineBooked(int onlineBooked) { this.onlineBooked = onlineBooked; }
    public int getWalkinBooked() { return walkinBooked; }
    public void setWalkinBooked(int walkinBooked) { this.walkinBooked = walkinBooked; }
    public long getVersion() { return version; }
}
