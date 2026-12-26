package cn.heye;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import static cn.heye.Problem.require;
import static cn.heye.SharedView.*;

@Controller
class AccountController {
    private final Accounts accounts;
    private final BCryptPasswordEncoder encoder;
    private final Basket basket;
    @Value("${heye.demo-accounts:false}")
    private boolean showDemos;
    @Value("${server.address:}")
    private String address;

    AccountController(Accounts accounts, BCryptPasswordEncoder encoder, Basket basket) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.basket = basket;
    }

    @GetMapping({"/login","/register"})
    String form(jakarta.servlet.http.HttpServletRequest request, Model model) {
        if (model.containsAttribute("me")) return "redirect:/";
        boolean register=request.getRequestURI().endsWith("/register");
        model.addAttribute("register",register);
        if (!register && showDemos && loopback(address) && loopback(request.getRemoteAddr())) {
            addDemoAccounts(model);
        }
        return "login";
    }

    private static boolean loopback(String host) {
        return "127.0.0.1".equals(host) || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host);
    }

    // 只展示 data.sql 预置的课堂账号。表单照常提交给 Spring Security 验证。
    public record Demo(String username, String password, String label, String icon, String farm) {}
    private static final List<String> SEEDS = List.of("buyer","farmer","field","grain","garden","admin");

    private void addDemoAccounts(Model model) {
        var primary = new ArrayList<Demo>();
        var merchants = new ArrayList<Demo>();
        Demo admin=null;
        for (var account : accounts.findAllById(List.of(1L,2L,3L,4L,5L,6L))) {
            int index = account.id.intValue()-1;
            if (!account.enabled || !account.username.equals(SEEDS.get(index))) continue;
            if (index==0 && "BUYER".equals(account.role))
                primary.add(new Demo("buyer","buyer123","用户","user",""));
            else if (index==5 && account.isAdmin())
                admin=new Demo("admin","admin123","管理员","shield","");
            else if (index>=1 && index<=4 && account.isFarmer())
                merchants.add(new Demo(account.username,"farm1234","商户","farm",account.nickname));
        }
        merchants.sort(java.util.Comparator.comparingInt(a -> SEEDS.indexOf(a.username())));
        if (!merchants.isEmpty()) primary.add(merchants.remove(0));
        if (admin!=null) primary.add(admin);
        model.addAttribute("demos",primary);
        model.addAttribute("otherFarms",merchants);
    }

    @GetMapping("/welcome")
    String welcome(Model model) {
        if (!model.containsAttribute("me")) return "redirect:/login";
        if (current(model).isManager()) return "redirect:" + current(model).getDashboard();
        return basket.size()>0 ? "redirect:/cart" : "redirect:/";
    }

    @PostMapping("/register")
    String register(@RequestParam String username, @RequestParam String nickname, @RequestParam String password,
                    RedirectAttributes flash) {
        require(username.matches("[A-Za-z0-9_]{4,20}"),"/register","账号须为 4 至 20 位字母、数字或下划线。");
        require(!nickname.isBlank() && nickname.length()<=20,"/register","请填写 1 至 20 个字的昵称。");
        require(password.length()>=8 && !password.isBlank() && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=72,
            "/register","密码至少 8 个字符，且不超过 72 字节。");
        Account buyer = new Account();
        buyer.username = username;
        buyer.nickname = nickname.strip();
        buyer.role = "BUYER";
        buyer.intro = "";
        buyer.passwordHash = encoder.encode(password);
        try {
            accounts.save(buyer);
        } catch (DataIntegrityViolationException e) {
            throw new Problem("/register","该账号已被使用，请换一个账号。");
        }
        return success(flash,"/login","注册成功，请登录。");
    }
}
