package com.foodnova.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "canteen")
public class Canteen {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    @Column(name = "name_ta") private String nameTa;
    private String location;
    @Column(name = "buffer_min") private int bufferMin;
    @Column(name = "shelf_count") private int shelfCount;
    @Column(name = "slot_minutes") private int slotMinutes;
    @Column(name = "slot_capacity") private int slotCapacity;
    @Column(name = "walkin_share_pct") private int walkinSharePct;

    /** Pickup shelf letter for a daily sequence number. Consecutive orders spread across shelves. */
    public String shelfFor(int seq) {
        return String.valueOf((char) ('A' + Math.floorMod(seq - 1, shelfCount)));
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameTa() { return nameTa; }
    public void setNameTa(String nameTa) { this.nameTa = nameTa; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public int getBufferMin() { return bufferMin; }
    public void setBufferMin(int bufferMin) { this.bufferMin = bufferMin; }
    public int getShelfCount() { return shelfCount; }
    public void setShelfCount(int shelfCount) { this.shelfCount = shelfCount; }
    public int getSlotMinutes() { return slotMinutes; }
    public void setSlotMinutes(int slotMinutes) { this.slotMinutes = slotMinutes; }
    public int getSlotCapacity() { return slotCapacity; }
    public void setSlotCapacity(int slotCapacity) { this.slotCapacity = slotCapacity; }
    public int getWalkinSharePct() { return walkinSharePct; }
    public void setWalkinSharePct(int walkinSharePct) { this.walkinSharePct = walkinSharePct; }
}
