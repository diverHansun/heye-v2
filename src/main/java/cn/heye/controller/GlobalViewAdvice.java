package cn.heye.controller;

import cn.heye.exception.BusinessException;
import cn.heye.model.Account;
import cn.heye.service.AccountService;
import cn.heye.service.NotificationService;
import cn.heye.service.ProductService;
import cn.heye.session.ShoppingCart;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@ControllerAdvice(annotations = Controller.class)
class GlobalViewAdvice {
    private final AccountService accounts;
    private final ShoppingCart basket;
    private final NotificationService inbox;

    GlobalViewAdvice(AccountService accounts, ShoppingCart basket, NotificationService inbox) {
        this.inbox = inbox;
        this.accounts = accounts;
        this.basket = basket;
    }

    @ModelAttribute
    public void navigation(
            Model model, Principal user, jakarta.servlet.http.HttpServletRequest request) {
        if (user != null) {
            Account account = accounts.currentUser(user.getName());
            if (!account.isEnabled()) {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                throw BusinessException.forbidden();
            }
            model.addAttribute("me", account);
            if (account.isFarmer()) model.addAttribute("badge", inbox.badge(account));
        }
        model.addAttribute("bagSize", basket.size());
        model.addAttribute("categories", ProductService.CATEGORIES);
    }

    static Account current(Model model) {
        Account account = (Account) model.getAttribute("me");
        if (account == null) throw BusinessException.forbidden();
        return account;
    }

    static String success(RedirectAttributes flash, String path, String text) {
        flash.addFlashAttribute("notice", text);
        return "redirect:" + path;
    }
}
