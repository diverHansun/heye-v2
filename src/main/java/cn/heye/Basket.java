package cn.heye;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;
import static cn.heye.Problem.require;

@Component
@SessionScope
public class Basket {
    private final Map<Long,Integer> quantities = new LinkedHashMap<>();
    private String token;
    private List<Row> quote;

    public record Row(Product product, int count) {
        public BigDecimal subtotal() { return product.getPrice().multiply(BigDecimal.valueOf(count)); }
        public boolean available() { return product.isAvailable() && product.stock >= count; }
        public boolean ownedBy(Account me) { return me != null && me.id.equals(product.owner.id); }
    }
    public record Summary(List<Row> rows, BigDecimal total, boolean valid, long farms, String token) {}

    public synchronized int size() { return quantities.values().stream().mapToInt(Integer::intValue).sum(); }

    public synchronized void change(Product p, int amount, boolean add) {
        int count = amount + (add ? quantities.getOrDefault(p.id, 0) : 0);
        if (!add && amount==0) {
            quantities.remove(p.id);
        } else {
            require(amount > 0 && count>=1 && count<=99, "/cart", "每种商品限购 1 至 99 件。");
            require(p.isAvailable() && count<=p.stock, "/cart", p.name + " 已下架或剩余库存不足。");
            quantities.put(p.id,count);
        }
        token = null;
        quote = null;
    }

    public synchronized Summary summary(Catalog catalog, boolean checkout, Account me) {
        var rows = quantities.entrySet().stream().map(e -> new Row(catalog.get(e.getKey()),e.getValue())).toList();
        // 访客购物车可能含有登录后属于本人的商品，保留移除入口，禁止一起结算。
        boolean containsOwn = rows.stream().anyMatch(row -> row.ownedBy(me));
        boolean valid = !containsOwn && !rows.isEmpty() && rows.stream().allMatch(Row::available);
        if (checkout) {
            require(!containsOwn,"/cart","不能购买自己店铺的商品，请先移除。");
            require(valid,"/cart","请先确认商品和库存。");
            quote = rows;
            token = UUID.randomUUID().toString();
        }
        return new Summary(rows, rows.stream().map(Row::subtotal).reduce(BigDecimal.ZERO,BigDecimal::add),
            valid,rows.stream().map(r -> r.product.owner.id).distinct().count(),token);
    }

    // 结算令牌只消费一次，购物车被其他标签页修改后也须重新确认。
    public synchronized List<Row> take(String submitted) {
        require(token!=null && token.equals(submitted),"/cart","结算页已过期，请重新确认购物车。");
        token = null;
        return quote;
    }

    public synchronized void purchased(List<Row> original) {
        if (quote == original) {
            quantities.clear();
            quote = null;
        }
    }
}
