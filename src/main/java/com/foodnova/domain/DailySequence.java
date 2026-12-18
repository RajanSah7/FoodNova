package com.foodnova.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** Per-canteen, per-day token counter. Resets daily by virtue of the date key. */
@Entity
@Table(name = "daily_sequence")
@IdClass(DailySequence.Key.class)
public class DailySequence {
    @Id @Column(name = "canteen_id") private Long canteenId;
    @Id @Column(name = "seq_date") private LocalDate seqDate;
    @Column(name = "last_seq") private int lastSeq;

    public DailySequence() {}

    public DailySequence(Long canteenId, LocalDate seqDate) {
        this.canteenId = canteenId; this.seqDate = seqDate;
    }

    public int next() { return ++lastSeq; }

    public Long getCanteenId() { return canteenId; }
    public LocalDate getSeqDate() { return seqDate; }
    public int getLastSeq() { return lastSeq; }
    public void setLastSeq(int lastSeq) { this.lastSeq = lastSeq; }

    public static class Key implements Serializable {
        private Long canteenId;
        private LocalDate seqDate;
        public Key() {}
        public Key(Long canteenId, LocalDate seqDate) { this.canteenId = canteenId; this.seqDate = seqDate; }
        @Override public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(canteenId, k.canteenId) && Objects.equals(seqDate, k.seqDate);
        }
        @Override public int hashCode() { return Objects.hash(canteenId, seqDate); }
    }
}
