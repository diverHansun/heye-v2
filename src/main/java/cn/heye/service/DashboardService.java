package cn.heye.service;

import static cn.heye.model.Purchase.State.*;

import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.model.Purchase;
import cn.heye.repository.AccountRepository;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class DashboardService {
    private final ProductService catalog;
    private final OrderService trade;
    private final AccountRepository accounts;

    public DashboardService(
            ProductService catalog, OrderService trade, AccountRepository accounts) {
        this.catalog = catalog;
        this.trade = trade;
        this.accounts = accounts;
    }

    public record Charts(
            int days,
            List<Day> series,
            List<Slice> states,
            BigDecimal amount,
            int count,
            List<Rank> products,
            List<Rank> farms) {}

    public record Overview(
            LocalDate date,
            List<Purchase> today,
            BigDecimal amount,
            long waiting,
            List<Product> low,
            long listed,
            Charts charts) {}

    public record Management(
            List<Product> products, long active, long paid, long done, BigDecimal revenue) {}

    public Overview overview(Account me) {
        LocalDate date = LocalDate.now();
        var orders = trade.sales(me);
        var today =
                orders.stream().filter(o -> o.getCreatedAt().startsWith(date.toString())).toList();
        var items = catalog.mine(me);
        return new Overview(
                date,
                today,
                amount(today),
                orders.stream().filter(o -> o.getState() == PAID).count(),
                items.stream().filter(Product::isLow).toList(),
                items.stream().filter(Product::isAvailable).count(),
                charts(orders, date, 7, me.isAdmin()));
    }

    public Management management(Account me) {
        var orders = trade.sales(me);
        var products = catalog.mine(me);
        var done = orders.stream().filter(o -> o.getState() == DONE).toList();
        return new Management(
                products,
                products.stream().filter(Product::isAvailable).count(),
                orders.stream().filter(o -> o.getState() == PAID).count(),
                done.size(),
                amount(done));
    }

    public long buyerCount() {
        return accounts.countByRole("BUYER");
    }

    public long farmCount() {
        return accounts.countByRole("FARMER");
    }

    public Charts statistics(Account me, int days) {
        return charts(trade.sales(me), LocalDate.now(), days == 30 ? 30 : 7, me.isAdmin());
    }

    public record Day(String date, long count, BigDecimal amount) {}

    public record Rank(String name, long value) {}

    public record Slice(String name, long value) {}

    private static boolean paid(Purchase o) {
        return o.getState() == PAID || o.getState() == SHIPPED || o.getState() == DONE;
    }

    private static BigDecimal amount(List<Purchase> orders) {
        return BigDecimal.valueOf(
                orders.stream()
                        .filter(DashboardService::paid)
                        .mapToLong(o -> o.getTotalCents())
                        .sum(),
                2);
    }

    private static List<Rank> ranking(Map<String, Long> data) {
        return data.entrySet().stream()
                .sorted(
                        Map.Entry.<String, Long>comparingByValue()
                                .reversed()
                                .thenComparing(Map.Entry.comparingByKey()))
                .limit(5)
                .map(e -> new Rank(e.getKey(), e.getValue()))
                .toList();
    }

    // 金额按下单日归集，只统计已付款且未取消的订单。始终使用下单时的金额快照。
    private Charts charts(List<Purchase> all, LocalDate date, int days, boolean admin) {
        String from = date.minusDays(days - 1).toString();
        var inRange =
                all.stream()
                        .filter(
                                o ->
                                        o.getCreatedAt().compareTo(from) >= 0
                                                && o.getCreatedAt()
                                                                .substring(0, 10)
                                                                .compareTo(date.toString())
                                                        <= 0)
                        .toList();
        var groups =
                inRange.stream()
                        .collect(Collectors.groupingBy(o -> o.getCreatedAt().substring(0, 10)));
        var series =
                IntStream.range(0, days)
                        .mapToObj(i -> date.minusDays(days - 1 - i).toString())
                        .map(
                                day -> {
                                    var orders = groups.getOrDefault(day, List.of());
                                    return new Day(day, orders.size(), amount(orders));
                                })
                        .toList();
        var states =
                Arrays.stream(Purchase.State.values())
                        .map(
                                s ->
                                        new Slice(
                                                s.getLabel(),
                                                inRange.stream()
                                                        .filter(o -> o.getState() == s)
                                                        .count()))
                        .toList();
        Map<String, Long> products = new HashMap<>(), farms = new HashMap<>();
        for (var o : inRange)
            if (paid(o)) {
                if (admin)
                    farms.merge(
                            o.getSeller().getNickname() + " · " + o.getSeller().getUsername(),
                            o.getTotalCents(),
                            Long::sum);
                for (var line : o.getLines())
                    products.merge(
                            line.getProduct().getName() + " · " + line.getProduct().getCode(),
                            (long) line.getQuantity(),
                            Long::sum);
            }
        return new Charts(
                days,
                series,
                states,
                amount(inRange),
                inRange.size(),
                ranking(products),
                ranking(farms));
    }
}
