package cn.heye;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import static cn.heye.SharedView.current;

@Controller
@RequestMapping("/notifications")
class NotificationController {
    private final Inbox inbox;
    NotificationController(Inbox inbox) { this.inbox = inbox; }

    @GetMapping
    String list(@RequestParam(defaultValue="false") boolean unread, Model model) {
        model.addAttribute("unread",unread);
        model.addAttribute("messages",inbox.messages(current(model),unread,-1));
        return "notifications";
    }

    @GetMapping("/unread")
    @ResponseBody
    Inbox.Badge unread(Model model) { return (Inbox.Badge)model.getAttribute("badge"); }

    @PostMapping("/{id}/open")
    String open(@PathVariable long id, Model model) {
        return "redirect:" + inbox.read(current(model),id);
    }

    @PostMapping("/{id}/read")
    String read(@PathVariable long id, Model model) {
        inbox.read(current(model),id);
        return "redirect:/notifications";
    }

    @PostMapping("/read-all")
    String readAll(Model model) {
        inbox.readAll(current(model));
        return "redirect:/notifications";
    }
}
