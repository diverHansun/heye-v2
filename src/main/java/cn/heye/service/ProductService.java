package cn.heye.service;

import static cn.heye.exception.BusinessException.*;

import cn.heye.cache.ProductCatalogCache;
import cn.heye.dto.request.ProductCreateRequest;
import cn.heye.exception.BusinessException;
import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.model.Favorite;
import cn.heye.model.Product;
import cn.heye.model.TraceEvent;
import cn.heye.model.TraceFlow;
import cn.heye.repository.FavoriteRepository;
import cn.heye.repository.ProductRepository;
import cn.heye.repository.TraceEventRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ProductService {
    public static final List<String> CATEGORIES = List.of("时令鲜果", "田园蔬菜", "粮油杂粮", "山野风味");
    public static final List<String> PICTURES =
            List.of(
                    "berry",
                    "orange",
                    "rice",
                    "corn",
                    "blueberry",
                    "honey",
                    "tomato",
                    "tea",
                    "millet");
    public static final List<String> STAGES =
            List.of("生产管理", "采收记录", "品质检查", "包装入库", "出库运输", "补充说明");
    private final ProductRepository products;
    private final AccountService accounts;
    private final TraceEventRepository events;
    private final FavoriteRepository favorites;
    private final ProductCatalogCache cache;
    private final ApplicationEventPublisher publisher;
    private final NotificationService inbox;

    public ProductService(
            AccountService accounts,
            ProductRepository products,
            TraceEventRepository events,
            FavoriteRepository favorites,
            ProductCatalogCache cache,
            ApplicationEventPublisher publisher,
            NotificationService inbox) {
        this.inbox = inbox;
        this.accounts = accounts;
        this.products = products;
        this.events = events;
        this.favorites = favorites;
        this.cache = cache;
        this.publisher = publisher;
    }

    public record Card(
            Long id,
            String name,
            String category,
            String image,
            String origin,
            String spec,
            BigDecimal price,
            String code,
            int stock,
            Long ownerId,
            String farm,
            boolean active) {
        static Card of(Product p) {
            return new Card(
                    p.getId(),
                    p.getName(),
                    p.getCategory(),
                    p.getImage(),
                    p.getOrigin(),
                    p.getSpec(),
                    p.getPrice(),
                    p.getCode(),
                    p.getStock(),
                    p.getOwner().getId(),
                    p.getOwner().getNickname(),
                    p.isAvailable());
        }

        boolean matches(String q) {
            return (name + origin + farm + category + code).toLowerCase(Locale.ROOT).contains(q);
        }
    }

    public record Step(String date, String stage, String detail, String author) {}

    public record Passport(Card product, List<Step> steps) {}

    public List<Card> search(String keyword, String category, Long farm) {
        String q = keyword.strip().toLowerCase(Locale.ROOT);
        Card[] all =
                cache.read(
                        "catalog",
                        Card[].class,
                        () ->
                                products.findAllByOrderById().stream()
                                        .filter(Product::isAvailable)
                                        .map(Card::of)
                                        .toArray(Card[]::new));
        return Arrays.stream(all)
                .filter(card -> (farm == null || card.ownerId.equals(farm)) && card.matches(q))
                .filter(card -> category.isEmpty() || card.category().equals(category))
                .toList();
    }

    public Passport trace(String input) {
        String code = input.strip().toUpperCase(Locale.ROOT);
        require(code.matches("[A-Z0-9-]{4,32}"), Reason.TRACE, "请输入有效的批次溯源码。");
        return cache.read(
                "trace:" + code,
                Passport.class,
                () -> {
                    Product p =
                            products.findByCode(code)
                                    .orElseThrow(
                                            () ->
                                                    new BusinessException(
                                                            Reason.TRACE, "未找到对应批次，请核对包装上的溯源码。"));
                    List<Step> steps =
                            events.findByProductIdOrderByEventDateAscIdAsc(p.getId()).stream()
                                    .map(
                                            e ->
                                                    new Step(
                                                            e.getEventDate(),
                                                            e.getStage(),
                                                            e.getDetail(),
                                                            e.getAuthor().getNickname()))
                                    .toList();
                    return new Passport(Card.of(p), steps);
                });
    }

    public Product get(long id) {
        return products.findById(id).orElseThrow(BusinessException::missing);
    }

    public Product owned(long id, Account me) {
        Product p = get(id);
        if (!me.canManage(p.getOwner())) throw forbidden();
        return p;
    }

    public List<Product> mine(Account me) {
        return me.isAdmin()
                ? products.findAllByOrderById()
                : products.findByOwnerIdOrderByIdDesc(me.getId());
    }

    @Transactional
    public Product publish(Account actor, Long owner, ProductCreateRequest form) {
        Account farm = actor.isAdmin() && owner != null ? accounts.get(owner) : actor;
        require(
                farm.isEnabled()
                        && farm.isFarmer()
                        && form.category() != null
                        && CATEGORIES.contains(form.category())
                        && form.picture() != null
                        && PICTURES.contains(form.picture()),
                Reason.PRODUCT,
                "请选择农户、分类和商品图片。");
        Product p =
                new Product(
                        farm,
                        field(form.name(), 32),
                        form.category(),
                        form.picture(),
                        field(form.origin(), 48),
                        field(form.spec(), 30),
                        field(form.description(), 500),
                        "HY-"
                                + UUID.randomUUID()
                                        .toString()
                                        .substring(0, 8)
                                        .toUpperCase(Locale.ROOT));
        setOffer(p, form.price(), form.stock(), true);
        products.save(p);
        updateAlert(p);
        String firstStage =
                form.firstStage() == null || form.firstStage().isBlank()
                        ? "生产管理"
                        : form.firstStage();
        append(p, farm, form.date(), firstStage, form.firstRecord());
        return p;
    }

    @Transactional
    public void changeOffer(
            Account me, long id, BigDecimal price, int stock, boolean active, long version) {
        Product p = owned(id, me);
        require(p.getVersion() == version, Reason.PRODUCT, "商品信息或库存已变化，本次修改未保存。请核对最新库存后重新提交。");
        setOffer(p, price, stock, active);
        updateAlert(p);
        publisher.publishEvent(new ProductCatalogCache.Changed());
    }

    @Transactional
    public void changeLimit(Account me, long id, int limit) {
        Product p = owned(id, me);
        require(limit >= 0 && limit <= 999999, Reason.PRODUCT, "预警值应为 0 至 999999 件。");
        p.setLowStockLimit(limit);
        updateAlert(p);
    }

    private void updateAlert(Product p) {
        if (p.isLow()) publisher.publishEvent(NotificationService.stock(p, p.getStock()));
        else inbox.clearStockAlert(p.getId());
    }

    private void setOffer(Product p, BigDecimal price, int stock, boolean active) {
        require(
                price != null
                        && price.signum() > 0
                        && price.scale() <= 2
                        && price.compareTo(BigDecimal.valueOf(99999)) <= 0,
                Reason.PRODUCT,
                "售价应为 0.01 至 99999 元，最多两位小数。");
        require(stock >= 0 && stock <= 999999, Reason.PRODUCT, "库存应在 0 至 999999 之间。");
        p.changeOffer(price.movePointRight(2).intValueExact(), stock, active);
    }

    @Transactional
    public void addStep(Account me, long id, LocalDate date, String stage, String detail) {
        append(owned(id, me), me, date, stage, detail);
    }

    private void append(Product p, Account author, LocalDate date, String stage, String detail) {
        require(
                date != null && !date.isAfter(LocalDate.now()) && date.getYear() >= 1900,
                Reason.PRODUCT,
                "请填写有效日期，不能晚于今天。");
        require(
                stage != null
                        && (STAGES.contains(stage) || TraceFlow.of(p).stages().contains(stage)),
                Reason.PRODUCT,
                "请选择与该批次匹配的记录类型。");
        TraceEvent event = new TraceEvent(p, author, stage, date.toString(), field(detail, 300));
        events.save(event);
        publisher.publishEvent(new ProductCatalogCache.Changed());
    }

    private static String field(String text, int max) {
        require(
                text != null && !text.isBlank() && text.length() <= max,
                Reason.PRODUCT,
                "请填写完整信息，并检查内容长度。");
        return text.strip();
    }

    public boolean liked(long buyer, long product) {
        return favorites.findByBuyerIdAndProductId(buyer, product).isPresent();
    }

    @Transactional
    public boolean toggle(Account buyer, long product) {
        var old = favorites.findByBuyerIdAndProductId(buyer.getId(), product);
        if (old.isPresent()) {
            favorites.delete(old.get());
            return false;
        }
        Favorite f = new Favorite(buyer, get(product));
        favorites.save(f);
        return true;
    }

    public List<Card> favorites(Account buyer) {
        return favorites.findByBuyerIdOrderByIdDesc(buyer.getId()).stream()
                .map(f -> Card.of(f.getProduct()))
                .toList();
    }
}
