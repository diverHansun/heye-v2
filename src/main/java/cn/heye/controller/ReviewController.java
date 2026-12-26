package cn.heye.controller;

import static cn.heye.controller.GlobalViewAdvice.*;

import cn.heye.service.ReviewService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class ReviewController {
    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/reviews/new")
    String form(@RequestParam long line, Model model) {
        model.addAttribute("line", reviews.eligible(current(model), line));
        return "review-form";
    }

    @PostMapping("/reviews")
    String submit(
            @RequestParam long line,
            @RequestParam int rating,
            @RequestParam String content,
            Model model,
            RedirectAttributes flash) {
        reviews.submit(current(model), line, rating, content);
        return success(flash, "/reviews", "评价已发布，感谢分享！");
    }

    @GetMapping("/reviews")
    String own(Model model) {
        model.addAttribute("mine", true);
        model.addAttribute("reviews", reviews.mine(current(model)));
        return "reviews";
    }

    @GetMapping({"/farmer/reviews", "/admin/reviews"})
    String received(Model model) {
        model.addAttribute("mine", false);
        model.addAttribute("reviews", reviews.received(current(model)));
        return "reviews";
    }

    @PostMapping("/admin/reviews/{id}/visibility")
    String moderate(
            @PathVariable long id,
            @RequestParam boolean hidden,
            Model model,
            RedirectAttributes flash) {
        reviews.moderate(current(model), id, hidden);
        return success(flash, "/admin/reviews", hidden ? "评价已隐藏，不再计入评分。" : "评价已恢复公开。");
    }
}
