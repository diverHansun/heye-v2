package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.cache.ProductCatalogCache;
import cn.heye.model.Account;
import cn.heye.service.AccountService;
import cn.heye.service.DashboardService;
import cn.heye.service.NotificationService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class DashboardController {
    private final DashboardService dashboard;
    private final ProductCatalogCache cache;
    private final NotificationService inbox;
    private final AccountService accounts;

    DashboardController(
            DashboardService dashboard,
            ProductCatalogCache cache,
            NotificationService inbox,
            AccountService accounts) {
        this.dashboard = dashboard;
        this.cache = cache;
        this.inbox = inbox;
        this.accounts = accounts;
    }

    private void charts(Model model, DashboardService.Charts charts) {
        model.addAttribute("chartDays", charts.days());
        model.addAttribute("series", charts.series());
        model.addAttribute("states", charts.states());
        model.addAttribute("periodAmount", charts.amount());
        model.addAttribute("periodCount", charts.count());
        model.addAttribute("productsTop", charts.products());
        model.addAttribute("farmsTop", charts.farms());
    }

    @GetMapping({"/admin/dashboard", "/farmer/dashboard"})
    String dashboard(Model model) {
        var me = current(model);
        var data = dashboard.overview(me);
        model.addAttribute("today", data.date());
        model.addAttribute("todayRows", data.today());
        model.addAttribute("todayAmount", data.amount());
        model.addAttribute("waiting", data.waiting());
        model.addAttribute("low", data.low());
        model.addAttribute("listed", data.listed());
        if (me.isAdmin()) {
            model.addAttribute("cache", cache);
            model.addAttribute("buyerCount", dashboard.buyerCount());
            model.addAttribute("farmCount", dashboard.farmCount());
        } else {
            model.addAttribute("recent", inbox.messages(me, false, 4));
        }
        charts(model, data.charts());
        return "dashboard";
    }

    @GetMapping({"/admin/statistics", "/farmer/statistics"})
    String statistics(@RequestParam(defaultValue = "7") int days, Model model) {
        Account me = current(model);
        charts(model, dashboard.statistics(me, days));
        return "statistics";
    }

    @GetMapping("/farmer/profile")
    String profile() {
        return "farm-profile";
    }

    @PostMapping("/farmer/profile")
    public String update(
            @RequestParam String nickname,
            @RequestParam String intro,
            Model model,
            RedirectAttributes flash) {
        accounts.updateFarmer(current(model).getId(), nickname, intro);
        return success(flash, "/farmer/profile", "农户资料已更新。");
    }
}
