package com.foodnova.seed;

import com.foodnova.domain.Canteen;
import com.foodnova.domain.Slot;
import com.foodnova.repo.SlotRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Cuts service windows into fixed pickup slots, each split into an online share and a walk-in reserve. */
@Component
public class SlotGenerator {
    private final SlotRepository slots;

    public SlotGenerator(SlotRepository slots) {
        this.slots = slots;
    }

    public static int walkinReserve(Canteen c) {
        return (int) Math.round(c.getSlotCapacity() * c.getWalkinSharePct() / 100.0);
    }

    /** Builds (unsaved) slots for one canteen and date. */
    public List<Slot> build(Canteen c, LocalDate date, List<SeedData.Window> windows) {
        List<Slot> out = new ArrayList<>();
        for (SeedData.Window w : windows) {
            LocalTime t = LocalTime.parse(w.start());
            LocalTime end = LocalTime.parse(w.end());
            while (t.isBefore(end)) {
                LocalTime next = t.plusMinutes(c.getSlotMinutes());
                Slot s = new Slot();
                s.setCanteen(c);
                s.setSlotDate(date);
                s.setStartTime(t);
                s.setEndTime(next);
                s.setCapacity(c.getSlotCapacity());
                s.setWalkinReserve(walkinReserve(c));
                out.add(s);
                if (!next.isAfter(t)) break; // window crosses midnight: stop
                t = next;
            }
        }
        return out;
    }

    /** Creates the day's slots if none exist yet. Returns true if created. */
    @Transactional
    public boolean ensure(Canteen c, LocalDate date, List<SeedData.Window> windows) {
        if (slots.existsByCanteenIdAndSlotDate(c.getId(), date)) return false;
        slots.saveAll(build(c, date, windows));
        return true;
    }
}
