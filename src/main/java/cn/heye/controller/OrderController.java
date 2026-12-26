package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.dto.request.ShippingRequest;
import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.service.OrderService;
import cn.heye.service.ProductService;
import cn.heye.service.ReviewService;
import cn.heye.session.ShoppingCart;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class OrderController {
    private final ShoppingCart basket;
    private final ProductService catalog;
    private final OrderService trade;
    private final ReviewService reviews;

    OrderController(
            ShoppingCart basket,
            ProductService catalog,
            OrderService trade,
            ReviewService reviews) {
        this.reviews = reviews;
        this.basket = basket;
        this.catalog = catalog;
        this.trade = trade;
    }

    @GetMapping("/cart")
    String cart(Model model) {
        model.addAttribute(
                "bag", basket.summary(catalog, false, (Account) model.getAttribute("me")));
        return "cart";
    }

    @PostMapping("/cart/{id}")
    String update(
            @PathVariable long id,
            @RequestParam int count,
            @RequestParam(defaultValue = "add") String action,
            Model model,
            RedirectAttributes flash) {
        Product p = catalog.get(id);
        boolean update = action.equals("set");
        Account me = (Account) model.getAttribute("me");
        basket.change(p, count, !update, me);
        if (action.equals("buy")) return "redirect:/checkout";
        if (update) return "redirect:/cart";
        return success(flash, "/cart", p.getName() + " 已加入购物车。");
    }

    @GetMapping("/checkout")
    String checkout(Model model) {
        model.addAttribute("bag", basket.summary(catalog, true, current(model)));
        model.addAttribute("paymentMinutes", trade.paymentMinutes());
        return "checkout";
    }

    @PostMapping("/checkout")
    String place(
            @RequestParam String token,
            ShippingRequest shipping,
            Model model,
            RedirectAttributes flash) {
        shipping.validate();
        var rows = basket.take(token);
        int count = trade.place(current(model), rows, shipping);
        basket.purchased(rows);
        return success(flash, "/orders", "已按农户生成 " + count + " 笔订单，请完成模拟付款。");
    }

    @GetMapping("/orders")
    String orders(Model model) {
        model.addAttribute("sales", false);
        model.addAttribute("reviewed", reviews.reviewed(current(model)));
        model.addAttribute("orders", trade.own(current(model)));
        return "orders";
    }

    @PostMapping("/orders/{id}/{action}")
    String process(
            @PathVariable long id,
            @PathVariable String action,
            Model model,
            RedirectAttributes flash) {
        if (!trade.customerAction(current(model), id, action)) {
            flash.addFlashAttribute("warning", "订单已超时取消，库存已返还。");
            return "redirect:/orders";
        }
        return success(
                flash,
                "/orders",
                switch (action) {
                    case "pay" -> "模拟付款成功，等待农户发货。";
                    case "cancel" -> "订单已取消，库存已返还。";
                    default -> "已确认收货，感谢支持本地农户。";
                });
    }
}
