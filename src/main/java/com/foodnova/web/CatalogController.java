package com.foodnova.web;

import com.foodnova.domain.Canteen;
import com.foodnova.domain.MenuItem;
import com.foodnova.repo.CanteenRepository;
import com.foodnova.repo.MenuItemRepository;
import com.foodnova.service.SlotService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

/** Public reads: canteens, menu, pickup slots. */
@RestController
@RequestMapping("/api/canteens")
public class CatalogController {
    private final CanteenRepository canteens;
    private final MenuItemRepository menu;
    private final SlotService slots;
    private final Clock clock;

    public CatalogController(CanteenRepository canteens, MenuItemRepository menu, SlotService slots, Clock clock) {
        this.canteens = canteens;
        this.menu = menu;
        this.slots = slots;
        this.clock = clock;
    }

    public record CanteenView(Long id, String code, String name, String nameTa, String location, String busyNow) {}

    public record MenuView(Long id, String code, String name, String nameTa, String icon, BigDecimal price,
                           boolean veg, int prepMin, String station, String stationName, String stationNameTa,
                           int stockLeft, boolean soldOut, boolean low) {}

    @GetMapping
    public List<CanteenView> list() {
        LocalDate today = LocalDate.now(clock);
        List<CanteenView> out = new ArrayList<>();
        for (Canteen c : canteens.findAll()) {
            String busy = slots.list(c.getId(), today, null).stream()
                    .filter(SlotService.SlotView::open).map(SlotService.SlotView::busy).findFirst().orElse("CLOSED");
            out.add(new CanteenView(c.getId(), c.getCode(), c.getName(), c.getNameTa(), c.getLocation(), busy));
        }
        return out;
    }

    /** Phase 7: which canteen gets THIS cart ready soonest. items=dosa:2,tea:1 (item codes). */
    @GetMapping("/recommend")
    public List<SlotService.Recommendation> recommend(@RequestParam String items) {
        Map<String, Integer> cart = new LinkedHashMap<>();
        for (String part : items.split(",")) {
            String[] kv = part.split(":");
            if (kv[0].isBlank()) continue;
            try { cart.merge(kv[0].trim(), kv.length > 1 ? Integer.parseInt(kv[1].trim()) : 1, Integer::sum); }
            catch (NumberFormatException e) { throw ApiException.bad("INVALID", "items must look like dosa:2,tea:1"); }
        }
        if (cart.isEmpty()) throw ApiException.bad("EMPTY_CART", "No items");
        return slots.recommend(cart);
    }

    @GetMapping("/{id}/menu")
    @Transactional(readOnly = true)
    public List<MenuView> menu(@PathVariable Long id) {
        return menu.findByCanteenIdOrderById(id).stream().map(m -> new MenuView(
                m.getId(), m.getCode(), m.getName(), m.getNameTa(), m.getIcon(), m.getPrice(), m.isVeg(),
                m.getPrepTimeMin(), m.getStation().getCode(), m.getStation().getName(), m.getStation().getNameTa(),
                m.getStockLeft(), !m.isAvailable() || m.getStockLeft() <= 0,
                m.getStockLeft() > 0 && m.getStockLeft() <= Math.max(5, m.getStockStart() / 10))).toList();
    }

    /**
     * Pickup slots. Optional items=12:2,15:1 (itemId:qty) adds the pickup time
     * that cart would get in each slot, from a dry run of the scheduler.
     */
    @GetMapping("/{id}/slots")
    public List<SlotService.SlotView> slots(@PathVariable Long id,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                            @RequestParam(required = false) String items) {
        Map<Long, Integer> cart = new HashMap<>();
        if (items != null && !items.isBlank()) {
            for (String part : items.split(",")) {
                String[] kv = part.split(":");
                try {
                    cart.merge(Long.parseLong(kv[0].trim()), kv.length > 1 ? Integer.parseInt(kv[1].trim()) : 1, Integer::sum);
                } catch (NumberFormatException e) {
                    throw ApiException.bad("INVALID", "items must look like 12:2,15:1");
                }
            }
        }
        return slots.list(id, date == null ? LocalDate.now(clock) : date, cart);
    }
}
