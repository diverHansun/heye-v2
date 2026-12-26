package cn.heye;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import static cn.heye.Problem.*;
import static cn.heye.SharedView.*;

@Controller
@RequestMapping("/admin")
class DirectoryController {
    private final Accounts accounts;
    private final BCryptPasswordEncoder passwords;
    private final ApplicationEventPublisher events;

    DirectoryController(Accounts accounts, BCryptPasswordEncoder passwords, ApplicationEventPublisher events) {
        this.accounts=accounts;
        this.passwords=passwords;
        this.events=events;
    }

    @GetMapping("/{group:users|farmers}")
    String list(@PathVariable String group, @RequestParam(defaultValue="") String q, Model model) {
        boolean farms=group.equals("farmers");
        String term=q.strip().toLowerCase(Locale.ROOT);
        var rows=accounts.findByRoleOrderById(farms?"FARMER":"BUYER").stream()
            .filter(a->(a.username+" "+a.nickname).toLowerCase(Locale.ROOT).contains(term)).toList();
        model.addAttribute("farms",farms);
        model.addAttribute("q",q);
        model.addAttribute("rows",rows);
        return "directory";
    }

    @Transactional
    @PostMapping("/accounts/{id}/status")
    public String status(@PathVariable long id, @RequestParam boolean enabled, RedirectAttributes flash) {
        var target=accounts.findById(id).orElseThrow(Problem::missing);
        if (target.isAdmin()) throw forbidden();
        target.enabled=enabled;
        if (target.isFarmer()) events.publishEvent(new MarketCache.Changed());
        return success(flash,target.isFarmer()?"/admin/farmers":"/admin/users",
            target.nickname + (enabled?" 已启用。":" 已停用，已有订单和历史记录保留。"));
    }

    @Transactional
    @PostMapping("/farmers")
    public String add(@RequestParam String username,@RequestParam String password,
                      @RequestParam String nickname,@RequestParam String intro,RedirectAttributes flash) {
        String back="/admin/farmers";
        require(username.matches("[A-Za-z0-9_]{4,20}") && accounts.findByUsername(username).isEmpty(),
            back,"账号已存在或格式错误，请使用 4 至 20 位字母、数字或下划线。");
        require(!password.isBlank() && password.length()>=8 && password.getBytes(StandardCharsets.UTF_8).length<=72,
            back,"密码至少 8 个字符，且不超过 72 字节。");
        var farm=new Account();
        farm.role="FARMER";
        farm.username=username;
        farm.passwordHash=passwords.encode(password);
        profile(farm,nickname,intro,back);
        accounts.save(farm);
        return success(flash,back,"已开通农户账号，可以登录发布商品。");
    }

    @Transactional
    @PostMapping("/farmers/{id}")
    public String update(@PathVariable long id,@RequestParam String nickname,@RequestParam String intro,
                         RedirectAttributes flash) {
        Account farm=accounts.findById(id).orElseThrow(Problem::missing);
        if (!farm.isFarmer()) throw forbidden();
        profile(farm,nickname,intro,"/admin/farmers");
        events.publishEvent(new MarketCache.Changed());
        return success(flash,"/admin/farmers","农户资料已保存。");
    }

    static void profile(Account farm,String name,String intro,String back) {
        require(!name.isBlank() && name.length()<=24 && !intro.isBlank() && intro.length()<=500,
            back,"请填写农户名称（最多 24 字）与介绍（最多 500 字）。");
        farm.nickname=name.strip();
        farm.intro=intro.strip();
    }
}
