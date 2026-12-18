package com.foodnova.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One item cooking on one unit of a station. Identical items from different orders share a batch. */
@Entity
@Table(name = "batch")
public class Batch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "station_id")
    private Station station;
    @Column(name = "unit_no") private int unitNo;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "menu_item_id")
    private MenuItem menuItem;
    @Column(name = "batch_date") private LocalDate batchDate;
    @Column(name = "start_at") private LocalDateTime startAt;
    @Column(name = "finish_at") private LocalDateTime finishAt;
    private int capacity;
    private int filled;
    @Enumerated(EnumType.STRING) private BatchStatus status;
    @Version private long version;

    public int room() { return capacity - filled; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Station getStation() { return station; }
    public void setStation(Station station) { this.station = station; }
    public int getUnitNo() { return unitNo; }
    public void setUnitNo(int unitNo) { this.unitNo = unitNo; }
    public MenuItem getMenuItem() { return menuItem; }
    public void setMenuItem(MenuItem menuItem) { this.menuItem = menuItem; }
    public LocalDate getBatchDate() { return batchDate; }
    public void setBatchDate(LocalDate batchDate) { this.batchDate = batchDate; }
    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }
    public LocalDateTime getFinishAt() { return finishAt; }
    public void setFinishAt(LocalDateTime finishAt) { this.finishAt = finishAt; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public int getFilled() { return filled; }
    public void setFilled(int filled) { this.filled = filled; }
    public BatchStatus getStatus() { return status; }
    public void setStatus(BatchStatus status) { this.status = status; }
    public long getVersion() { return version; }
}
