package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.service.AccountService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
class AdminAccountController {
    private final AccountService accounts;

    AdminAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/{group:users|farmers}")
    String list(
            @PathVariable String group, @RequestParam(defaultValue = "") String q, Model model) {
        boolean farms = group.equals("farmers");
        var rows = accounts.search(farms, q);
        model.addAttribute("farms", farms);
        model.addAttribute("q", q);
        model.addAttribute("rows", rows);
        return "directory";
    }

    @PostMapping("/accounts/{id}/status")
    public String status(
            @PathVariable long id, @RequestParam boolean enabled, RedirectAttributes flash) {
        var target = accounts.setEnabled(id, enabled);
        return success(
                flash,
                target.isFarmer() ? "/admin/farmers" : "/admin/users",
                target.getNickname() + (enabled ? " 已启用。" : " 已停用，已有订单和历史记录保留。"));
    }

    @PostMapping("/farmers")
    public String add(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam String nickname,
            @RequestParam String intro,
            RedirectAttributes flash) {
        accounts.createFarmer(username, password, nickname, intro);
        return success(flash, "/admin/farmers", "已开通农户账号，可以登录发布商品。");
    }

    @PostMapping("/farmers/{id}")
    public String update(
            @PathVariable long id,
            @RequestParam String nickname,
            @RequestParam String intro,
            RedirectAttributes flash) {
        accounts.updateFarmer(id, nickname, intro);
        return success(flash, "/admin/farmers", "农户资料已保存。");
    }
}
