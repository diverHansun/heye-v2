package cn.heye;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice(annotations = Controller.class)
class SharedView {
    private final Accounts accounts;
    private final Basket basket;
    private final Inbox inbox;

    SharedView(Accounts accounts, Basket basket, Inbox inbox) {
        this.inbox = inbox;
        this.accounts = accounts;
        this.basket = basket;
    }

    @ModelAttribute
    public void navigation(Model model, Principal user, jakarta.servlet.http.HttpServletRequest request) {
        if (user!=null) {
            Account account = accounts.findByUsername(user.getName()).orElseThrow(Problem::forbidden);
            if (!account.enabled) {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session!=null) session.invalidate();
                throw Problem.forbidden();
            }
            model.addAttribute("me",account);
            if (account.isFarmer()) model.addAttribute("badge",inbox.badge(account));
        }
        model.addAttribute("bagSize",basket.size());
        model.addAttribute("categories", Catalog.CATEGORIES);
    }

    @ExceptionHandler(Problem.class)
    public String handle(Problem problem, RedirectAttributes flash) {
        flash.addFlashAttribute("warning",problem.getMessage());
        return "redirect:" + problem.back;
    }

    static Account current(Model model) {
        Account account = (Account) model.getAttribute("me");
        if (account==null) throw Problem.forbidden();
        return account;
    }

    static String success(RedirectAttributes flash, String path, String text) {
        flash.addFlashAttribute("notice",text);
        return "redirect:" + path;
    }
}
