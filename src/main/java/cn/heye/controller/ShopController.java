package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.service.AccountService;
import cn.heye.service.ProductService;
import cn.heye.service.ReviewService;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

@Controller
class ShopController {
    public record Feature(String code, String style, String place, String title, String intro) {}

    private static final java.util.List<Feature> FEATURES =
            java.util.List.of(
                    new Feature(
                            "HY202602",
                            "orange",
                            "江西 · 赣州",
                            "赣南脐橙，鲜从枝头来",
                            "树上自然熟，果园直发。每个批次都有专属溯源码。"),
                    new Feature("HY202601", "berry", "辽宁 · 丹东", "一颗草莓的清晨", "带着果萼轻轻摘下，从北溪农场一路保鲜到家。"),
                    new Feature(
                            "HY202603",
                            "rice",
                            "黑龙江 · 五常",
                            "黑土地里，长出稻香",
                            "分田收割，分仓留样。循着批次码，找到这一碗饭的来处。"));
    private final AccountService accounts;
    private final ProductService catalog;
    private final String publicUrl;
    private final ReviewService reviews;

    ShopController(
            AccountService accounts,
            ProductService catalog,
            ReviewService reviews,
            @Value("${heye.public-url}") String publicUrl) {
        this.reviews = reviews;
        this.accounts = accounts;
        this.catalog = catalog;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    @GetMapping("/")
    String home(
            Model model,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(required = false) Long farm) {
        if (farm != null) model.addAttribute("farm", accounts.activeFarmer(farm));
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        var cards = catalog.search(q, category, farm);
        model.addAttribute("cards", cards);
        var available = new java.util.HashMap<String, Long>();
        for (var card : cards) if (card.stock() > 0) available.put(card.code(), card.id());
        var features = FEATURES.stream().filter(f -> available.containsKey(f.code())).toList();
        model.addAttribute("available", available);
        model.addAttribute("features", features);
        model.addAttribute(
                "showHero",
                !features.isEmpty() && q.isBlank() && category.isEmpty() && farm == null);
        return "shop";
    }

    @GetMapping("/farms")
    String farms(Model model) {
        model.addAttribute("farms", accounts.activeFarmers());
        model.addAttribute("allCards", catalog.search("", "", null));
        return "farms";
    }

    @GetMapping("/products/{id}")
    String product(@PathVariable long id, Model model) {
        var p = catalog.get(id);
        model.addAttribute("p", p);
        model.addAttribute(
                "liked",
                model.containsAttribute("me") && catalog.liked(current(model).getId(), id));
        model.addAttribute("passport", catalog.trace(p.getCode()));
        model.addAttribute("feedback", reviews.product(id));
        return "detail";
    }

    @GetMapping("/trace")
    String trace(@RequestParam(defaultValue = "") String code, Model model) {
        if (!code.isBlank()) model.addAttribute("passport", catalog.trace(code));
        return "trace";
    }

    @GetMapping(value = "/trace/{code}/qr", produces = "image/png")
    @ResponseBody
    byte[] qr(@PathVariable String code) throws Exception {
        String batch = catalog.trace(code).product().code();
        String root =
                publicUrl.isEmpty()
                        ? ServletUriComponentsBuilder.fromCurrentContextPath().toUriString()
                        : publicUrl;
        var matrix =
                new QRCodeWriter()
                        .encode(root + "/trace?code=" + batch, BarcodeFormat.QR_CODE, 300, 300);
        var image = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 300; x++)
            for (int y = 0; y < 300; y++)
                image.setRGB(x, y, matrix.get(x, y) ? 0x103d2e : 0xffffff);
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @GetMapping("/favorites")
    String favorites(Model model) {
        model.addAttribute("cards", catalog.favorites(current(model)));
        return "favorites";
    }

    @PostMapping("/favorites/{id}")
    String favorite(@PathVariable long id, Model model, RedirectAttributes flash) {
        boolean added = catalog.toggle(current(model), id);
        return success(flash, "/products/" + id, added ? "已加入我的收藏。" : "已取消收藏。");
    }
}
