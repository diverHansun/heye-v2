package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.cache.ProductCatalogCache;
import cn.heye.dto.request.ProductCreateRequest;
import cn.heye.exception.BusinessException;
import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.model.Purchase;
import cn.heye.model.TraceFlow;
import cn.heye.service.AccountService;
import cn.heye.service.DashboardService;
import cn.heye.service.OrderService;
import cn.heye.service.ProductService;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/manage")
class ManageController {
    private final DashboardService dashboard;
    private final AccountService accounts;
    private final OrderService trade;
    private final ProductService catalog;
    private final ProductCatalogCache cache;

    ManageController(
            DashboardService dashboard,
            AccountService accounts,
            OrderService trade,
            ProductService catalog,
            ProductCatalogCache cache) {
        this.accounts = accounts;
        this.dashboard = dashboard;
        this.trade = trade;
        this.catalog = catalog;
        this.cache = cache;
    }

    @GetMapping
    String dashboard(Model model) {
        var me = current(model);
        var data = dashboard.management(me);
        model.addAttribute("products", data.products());
        model.addAttribute("activeCount", data.active());
        model.addAttribute("paid", data.paid());
        model.addAttribute("done", data.done());
        model.addAttribute("revenue", data.revenue());
        model.addAttribute("cache", cache);
        return "manage";
    }

    @GetMapping("/new")
    String form(Model model) {
        model.addAttribute("farms", accounts.activeFarmers());
        model.addAttribute("pictures", ProductService.PICTURES);
        model.addAttribute("flows", TraceFlow.ALL);
        model.addAttribute("stages", ProductService.STAGES);
        model.addAttribute("today", LocalDate.now());
        return "new";
    }

    @PostMapping("/new")
    String publish(
            @RequestParam(required = false) Long owner,
            ProductCreateRequest listing,
            Model model,
            RedirectAttributes flash) {
        Account me = current(model);
        Product p = catalog.publish(me, owner, listing);
        return success(flash, "/manage/items/" + p.getId(), "商品已上架，已生成专属批次码。");
    }

    @GetMapping("/items/{id}")
    String edit(@PathVariable long id, Model model) {
        Product product = catalog.owned(id, current(model));
        model.addAttribute("p", product);
        model.addAttribute("passport", catalog.trace(product.getCode()));
        model.addAttribute("flow", TraceFlow.of(product));
        model.addAttribute("stages", ProductService.STAGES);
        model.addAttribute("today", LocalDate.now());
        return "edit";
    }

    @PostMapping("/items/{id}")
    String offer(
            @PathVariable long id,
            @RequestParam BigDecimal price,
            @RequestParam int stock,
            @RequestParam(defaultValue = "false") boolean active,
            @RequestParam(defaultValue = "0") long version,
            Model model,
            RedirectAttributes flash) {
        try {
            catalog.changeOffer(current(model), id, price, stock, active, version);
        } catch (OptimisticLockingFailureException conflict) {
            throw new BusinessException(Reason.PRODUCT, "库存刚刚发生变化，本次修改未保存。请核对后重新提交。");
        }
        return success(flash, "/manage/items/" + id, "售价、库存和上架状态已更新。");
    }

    @PostMapping("/items/{id}/events")
    String append(
            @PathVariable long id,
            @RequestParam LocalDate date,
            @RequestParam String stage,
            @RequestParam String detail,
            Model model,
            RedirectAttributes flash) {
        catalog.addStep(current(model), id, date, stage, detail);
        return success(flash, "/manage/items/" + id, "溯源档案已更新。");
    }

    @PostMapping("/items/{id}/limit")
    String limit(
            @PathVariable long id, @RequestParam int limit, Model model, RedirectAttributes flash) {
        catalog.changeLimit(current(model), id, limit);
        return success(flash, "/manage/items/" + id, "库存预警值已保存。");
    }

    @GetMapping("/orders")
    String orders(
            Model model,
            @RequestParam(defaultValue = "") String state,
            @RequestParam(defaultValue = "false") boolean today) {
        model.addAttribute("sales", true);
        model.addAttribute("todayOnly", today);
        model.addAttribute("filter", state);
        model.addAttribute("states", Purchase.State.values());
        model.addAttribute("orders", trade.sales(current(model), state, today));
        return "orders";
    }

    @PostMapping("/orders/{id}/ship")
    String ship(
            @PathVariable long id,
            @RequestParam String tracking,
            Model model,
            RedirectAttributes flash) {
        trade.ship(current(model), id, tracking);
        return success(flash, "/manage/orders", "物流单号已登记，订单已发货。");
    }
}
