package cn.heye;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import static cn.heye.Purchase.State.*;
import static cn.heye.SharedView.*;

@Controller
class DashboardController {
    private final Catalog catalog;
    private final TradeService trade;
    private final MarketCache cache;
    private final Inbox inbox;
    private final Accounts accounts;
    private final ApplicationEventPublisher events;

    DashboardController(Catalog catalog, TradeService trade, MarketCache cache, Inbox inbox,
                        Accounts accounts, ApplicationEventPublisher events) {
        this.catalog=catalog;
        this.trade=trade;
        this.cache=cache;
        this.inbox=inbox;
        this.accounts=accounts;
        this.events=events;
    }

    public record Day(String date, long count, BigDecimal amount) {}
    public record Rank(String name, long value) {}
    public record Slice(String name, long value) {}
    private static boolean paid(Purchase o) { return o.state == PAID || o.state == SHIPPED || o.state == DONE; }
    private static BigDecimal amount(List<Purchase> orders) {
        return BigDecimal.valueOf(orders.stream().filter(DashboardController::paid).mapToLong(o->o.totalCents).sum(),2);
    }
    private static List<Rank> ranking(Map<String,Long> data) {
        return data.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()
            .thenComparing(Map.Entry.comparingByKey())).limit(5).map(e->new Rank(e.getKey(),e.getValue())).toList();
    }

    // 金额按下单日归集，只统计已付款且未取消的订单。始终使用下单时的金额快照。
    private void charts(Model model,List<Purchase> all, LocalDate date,int days,boolean admin) {
        String from=date.minusDays(days-1).toString();
        var inRange=all.stream().filter(o->o.createdAt.compareTo(from)>=0 && o.createdAt.substring(0,10).compareTo(date.toString())<=0).toList();
        var groups=inRange.stream().collect(Collectors.groupingBy(o->o.createdAt.substring(0,10)));
        var series=IntStream.range(0,days).mapToObj(i->date.minusDays(days-1-i).toString()).map(day->{
            var orders=groups.getOrDefault(day,List.of());
            return new Day(day,orders.size(),amount(orders));
        }).toList();
        var states=Arrays.stream(Purchase.State.values())
            .map(s->new Slice(s.getLabel(),inRange.stream().filter(o->o.state==s).count())).toList();
        Map<String,Long> products=new HashMap<>(), farms=new HashMap<>();
        for (var o:inRange) if (paid(o)) {
            if (admin) farms.merge(o.seller.nickname+" · "+o.seller.username,o.totalCents,Long::sum);
            for (var line:o.lines)
                products.merge(line.product.name+" · "+line.product.code,(long)line.quantity,Long::sum);
        }
        model.addAttribute("chartDays",days);
        model.addAttribute("series",series);
        model.addAttribute("states",states);
        model.addAttribute("periodAmount",amount(inRange));
        model.addAttribute("periodCount",inRange.size());
        model.addAttribute("productsTop",ranking(products));
        model.addAttribute("farmsTop",ranking(farms));
    }

    @GetMapping({"/admin/dashboard","/farmer/dashboard"})
    String dashboard(Model model) {
        var me=current(model);
        LocalDate date=LocalDate.now();
        var orders=trade.sales(me);
        var today=orders.stream().filter(o->o.createdAt.startsWith(date.toString())).toList();
        var items=catalog.mine(me);
        model.addAttribute("today",date);
        model.addAttribute("todayRows",today);
        model.addAttribute("todayAmount",amount(today));
        model.addAttribute("waiting",orders.stream().filter(o->o.state==PAID).count());
        model.addAttribute("low",items.stream().filter(Product::isLow).toList());
        model.addAttribute("listed",items.stream().filter(Product::isAvailable).count());
        if (me.isAdmin()) {
            model.addAttribute("cache",cache);
            model.addAttribute("buyerCount",accounts.findByRoleOrderById("BUYER").size());
            model.addAttribute("farmCount",accounts.findByRoleOrderById("FARMER").size());
        } else {
            model.addAttribute("recent",inbox.messages(me,false,4));
        }
        charts(model,orders,date,7,me.isAdmin());
        return "dashboard";
    }

    @GetMapping({"/admin/statistics","/farmer/statistics"})
    String statistics(@RequestParam(defaultValue="7") int days,Model model) {
        Account me=current(model);
        charts(model,trade.sales(me),LocalDate.now(),days==30?30:7,me.isAdmin());
        return "statistics";
    }

    @GetMapping("/farmer/profile")
    String profile() { return "farm-profile"; }

    @Transactional
    @PostMapping("/farmer/profile")
    public String update(@RequestParam String nickname,@RequestParam String intro,Model model,RedirectAttributes flash) {
        Account farm=accounts.findById(current(model).id).orElseThrow(Problem::missing);
        DirectoryController.profile(farm,nickname,intro,"/farmer/profile");
        events.publishEvent(new MarketCache.Changed());
        return success(flash,"/farmer/profile","农户资料已更新。");
    }
}
