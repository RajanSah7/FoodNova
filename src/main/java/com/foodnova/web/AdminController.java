package com.foodnova.web;

import com.foodnova.security.AuthUser;
import com.foodnova.service.AdminService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/menu")
    public List<AdminService.MenuRow> menu(@RequestParam Long canteenId) { return admin.menu(canteenId); }

    @PutMapping("/menu/{id}")
    public Map<String, String> update(@PathVariable Long id, @RequestBody AdminService.MenuUpdate u) {
        admin.updateMenu(id, u);
        return Map.of("ok", "true");
    }

    @GetMapping("/stock")
    public Map<String, Object> stock(@RequestParam Long canteenId) { return admin.stock(canteenId); }

    @GetMapping("/forecast")
    public Map<String, Object> forecast(@RequestParam Long canteenId) { return admin.forecast(canteenId); }

    @GetMapping("/sales")
    public Map<String, Object> sales(@RequestParam Long canteenId, @RequestParam(defaultValue = "14") int days) {
        return admin.sales(canteenId, Math.max(1, Math.min(days, 60)));
    }

    @GetMapping("/peak")
    public Map<String, Object> peak(@RequestParam Long canteenId) { return admin.peak(canteenId); }

    @GetMapping("/fairness")
    public Map<String, Object> fairness(@RequestParam Long canteenId, @RequestParam(defaultValue = "28") int days) {
        return admin.fairness(canteenId, Math.max(1, Math.min(days, 90)));
    }

    @GetMapping("/reliability")
    public Map<String, Object> reliability(@RequestParam Long canteenId, @RequestParam(defaultValue = "28") int days) {
        return admin.reliability(canteenId, days);
    }

    /** Demo only: fire N real orders (mixed channels) through the real scheduler. */
    @PostMapping("/demo/rush")
    public Map<String, Object> rush(@AuthenticationPrincipal AuthUser me, @RequestParam Long canteenId,
                                    @RequestParam(defaultValue = "40") int orders) {
        return admin.rush(me, canteenId, Math.max(1, Math.min(orders, 300)));
    }
}
