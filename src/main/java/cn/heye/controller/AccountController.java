package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.service.AccountService;
import cn.heye.session.ShoppingCart;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;

@Controller
class AccountController {
    private final AccountService accounts;
    private final ShoppingCart basket;

    @Value("${heye.demo-accounts:false}")
    private boolean showDemos;

    @Value("${heye.docker-demo:false}")
    private boolean dockerDemo;

    @Value("${server.address:}")
    private String address;

    AccountController(AccountService accounts, ShoppingCart basket) {
        this.accounts = accounts;
        this.basket = basket;
    }

    @GetMapping({"/login", "/register"})
    String form(jakarta.servlet.http.HttpServletRequest request, Model model) {
        if (model.containsAttribute("me")) return "redirect:/";
        boolean register = request.getRequestURI().endsWith("/register");
        model.addAttribute("register", register);
        if (!register && showDemos && demoAccess(address, request.getRemoteAddr(),
                request.getServerName(), dockerDemo)) {
            addDemoAccounts(model);
        }
        return "login";
    }

    static boolean demoAccess(String bind, String peer, String host, boolean dockerDemo) {
        if (loopback(bind)) return loopback(peer);
        // 容器内看不到宿主机端口映射。安全边界是 Compose 的回环绑定，不能仅信任 Host。
        return dockerDemo && "0.0.0.0".equals(bind)
                && ("localhost".equalsIgnoreCase(host) || loopback(host));
    }

    private static boolean loopback(String host) {
        return "127.0.0.1".equals(host) || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host);
    }

    // 只展示 data.sql 预置的课堂账号。表单照常提交给 Spring Security 验证。
    public record Demo(String username, String password, String label, String icon, String farm) {}

    private void addDemoAccounts(Model model) {
        var primary = new ArrayList<Demo>();
        var merchants = new ArrayList<Demo>();
        Demo admin = null;
        for (var account : accounts.demoAccounts()) {
            if ("buyer".equals(account.getUsername()) && "BUYER".equals(account.getRole()))
                primary.add(new Demo("buyer", "buyer123", "用户", "user", ""));
            else if ("admin".equals(account.getUsername()) && account.isAdmin())
                admin = new Demo("admin", "admin123", "管理员", "shield", "");
            else if (account.isFarmer()
                    && !"buyer".equals(account.getUsername())
                    && !"admin".equals(account.getUsername()))
                merchants.add(
                        new Demo(
                                account.getUsername(),
                                "farm1234",
                                "商户",
                                "farm",
                                account.getNickname()));
        }
        if (!merchants.isEmpty()) primary.add(merchants.remove(0));
        if (admin != null) primary.add(admin);
        model.addAttribute("demos", primary);
        model.addAttribute("otherFarms", merchants);
    }

    @GetMapping("/welcome")
    String welcome(Model model) {
        if (!model.containsAttribute("me")) return "redirect:/login";
        if (current(model).isManager()) return "redirect:" + current(model).getDashboard();
        return basket.size() > 0 ? "redirect:/cart" : "redirect:/";
    }

    @PostMapping("/register")
    String register(
            @RequestParam String username,
            @RequestParam String nickname,
            @RequestParam String password,
            RedirectAttributes flash) {
        accounts.register(username, nickname, password);
        return success(flash, "/login", "注册成功，请登录。");
    }
}
