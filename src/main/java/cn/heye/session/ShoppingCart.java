package cn.heye.session;

import static cn.heye.exception.BusinessException.require;

import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.service.ProductService;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

import java.math.BigDecimal;
import java.util.*;

@Component
@SessionScope
public class ShoppingCart {
    private final Map<Long, Integer> quantities = new LinkedHashMap<>();
    private String token;
    private List<Row> quote;

    public record Row(Product product, int count) {
        public BigDecimal subtotal() {
            return product.getPrice().multiply(BigDecimal.valueOf(count));
        }

        public boolean available() {
            return product.isAvailable() && product.getStock() >= count;
        }

        public boolean ownedBy(Account me) {
            return me != null && me.getId().equals(product.getOwner().getId());
        }
    }

    public record Summary(
            List<Row> rows, BigDecimal total, boolean valid, long farms, String token) {}

    public synchronized int size() {
        return quantities.values().stream().mapToInt(Integer::intValue).sum();
    }

    public synchronized void change(Product p, int amount, boolean add, Account me) {
        require(
                me == null || !me.getId().equals(p.getOwner().getId()) || (!add && amount == 0),
                Reason.CART,
                "不能购买自己店铺的商品。");
        int count = amount + (add ? quantities.getOrDefault(p.getId(), 0) : 0);
        if (!add && amount == 0) {
            quantities.remove(p.getId());
        } else {
            require(amount > 0 && count >= 1 && count <= 99, Reason.CART, "每种商品限购 1 至 99 件。");
            require(
                    p.isAvailable() && count <= p.getStock(),
                    Reason.CART,
                    p.getName() + " 已下架或剩余库存不足。");
            quantities.put(p.getId(), count);
        }
        token = null;
        quote = null;
    }

    public synchronized Summary summary(ProductService catalog, boolean checkout, Account me) {
        var rows =
                quantities.entrySet().stream()
                        .map(e -> new Row(catalog.get(e.getKey()), e.getValue()))
                        .toList();
        // 访客购物车可能含有登录后属于本人的商品，保留移除入口，禁止一起结算。
        boolean containsOwn = rows.stream().anyMatch(row -> row.ownedBy(me));
        boolean valid = !containsOwn && !rows.isEmpty() && rows.stream().allMatch(Row::available);
        if (checkout) {
            require(!containsOwn, Reason.CART, "不能购买自己店铺的商品，请先移除。");
            require(valid, Reason.CART, "请先确认商品和库存。");
            quote = rows;
            token = UUID.randomUUID().toString();
        }
        return new Summary(
                rows,
                rows.stream().map(Row::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                valid,
                rows.stream().map(r -> r.product().getOwner().getId()).distinct().count(),
                token);
    }

    // 结算令牌只消费一次，购物车被其他标签页修改后也须重新确认。
    public synchronized List<Row> take(String submitted) {
        require(token != null && token.equals(submitted), Reason.CART, "结算页已过期，请重新确认购物车。");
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
