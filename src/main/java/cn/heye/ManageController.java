package cn.heye;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import static cn.heye.SharedView.*;
import static cn.heye.Purchase.State.*;

@Controller
@RequestMapping("/manage")
class ManageController {
    private final Accounts accounts;
    private final TradeService trade;
    private final Catalog catalog;
    private final MarketCache cache;

    ManageController(Accounts accounts, TradeService trade, Catalog catalog, MarketCache cache) {
        this.accounts = accounts;
        this.trade = trade;
        this.catalog = catalog;
        this.cache = cache;
    }

    @GetMapping
    String dashboard(Model model) {
        var me = current(model);
        var orders = trade.sales(me);
        var products = catalog.mine(me);
        model.addAttribute("products",products);
        model.addAttribute("activeCount",products.stream().filter(Product::isAvailable).count());
        model.addAttribute("paid",orders.stream().filter(o -> o.state==PAID).count());
        model.addAttribute("done",orders.stream().filter(o -> o.state==DONE).count());
        model.addAttribute("revenue",BigDecimal.valueOf(orders.stream().filter(o -> o.state==DONE)
            .mapToLong(o -> o.totalCents).sum(),2));
        model.addAttribute("cache",cache);
        return "manage";
    }

    @GetMapping("/new")
    String form(Model model) {
        model.addAttribute("farms",accounts.findByRoleAndEnabledTrueOrderById("FARMER"));
        model.addAttribute("pictures",Catalog.PICTURES);
        model.addAttribute("flows",TraceFlow.ALL);
        model.addAttribute("stages",Catalog.STAGES);
        model.addAttribute("today",LocalDate.now());
        return "new";
    }

    @PostMapping("/new")
    String publish(@RequestParam(required=false) Long owner, Catalog.Listing listing, Model model, RedirectAttributes flash) {
        Account me = current(model);
        Account farm = me.isAdmin() && owner!=null ? accounts.findById(owner).orElseThrow(Problem::missing) : me;
        Product p = catalog.publish(farm,listing);
        return success(flash,"/manage/items/" + p.id,"商品已上架，已生成专属批次码。");
    }

    @GetMapping("/items/{id}")
    String edit(@PathVariable long id, Model model) {
        Product product = catalog.owned(id,current(model));
        model.addAttribute("p",product);
        model.addAttribute("passport",catalog.trace(product.code));
        model.addAttribute("flow",TraceFlow.of(product));
        model.addAttribute("stages",Catalog.STAGES);
        model.addAttribute("today",LocalDate.now());
        return "edit";
    }

    @PostMapping("/items/{id}")
    String offer(@PathVariable long id, @RequestParam BigDecimal price, @RequestParam int stock,
                 @RequestParam(defaultValue="false") boolean active, @RequestParam(defaultValue="0") long version,
                 Model model, RedirectAttributes flash) {
        try {
            catalog.changeOffer(current(model),id,price,stock,active,version);
        } catch (OptimisticLockingFailureException conflict) {
            throw new Problem("/manage/items/" + id,"库存刚刚发生变化，本次修改未保存。请核对后重新提交。");
        }
        return success(flash,"/manage/items/" + id,"售价、库存和上架状态已更新。");
    }

    @PostMapping("/items/{id}/events")
    String append(@PathVariable long id, @RequestParam LocalDate date, @RequestParam String stage,
                  @RequestParam String detail, Model model, RedirectAttributes flash) {
        catalog.addStep(current(model),id,date,stage,detail);
        return success(flash,"/manage/items/" + id,"溯源档案已更新。");
    }

    @PostMapping("/items/{id}/limit")
    String limit(@PathVariable long id, @RequestParam int limit, Model model, RedirectAttributes flash) {
        catalog.changeLimit(current(model),id,limit);
        return success(flash,"/manage/items/"+id,"库存预警值已保存。");
    }

    @GetMapping("/orders")
    String orders(Model model, @RequestParam(defaultValue="") String state,
                  @RequestParam(defaultValue="false") boolean today) {
        var date = LocalDate.now().toString();
        model.addAttribute("sales",true);
        model.addAttribute("todayOnly",today);
        model.addAttribute("filter",state);
        model.addAttribute("states",Purchase.State.values());
        model.addAttribute("orders",trade.sales(current(model)).stream()
            .filter(o -> !today || o.createdAt.startsWith(date))
            .filter(o -> state.isEmpty() || state.equals(o.state.name())).toList());
        return "orders";
    }

    @PostMapping("/orders/{id}/ship")
    String ship(@PathVariable long id, @RequestParam String tracking, Model model, RedirectAttributes flash) {
        trade.ship(current(model),id,tracking);
        return success(flash,"/manage/orders","物流单号已登记，订单已发货。");
    }
}
