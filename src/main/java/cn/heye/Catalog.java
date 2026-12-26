package cn.heye;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.heye.Problem.*;

@Service
public class Catalog {
    static final List<String> CATEGORIES = List.of("时令鲜果", "田园蔬菜", "粮油杂粮", "山野风味");
    static final List<String> PICTURES = List.of("berry","orange","rice","corn","blueberry","honey","tomato","tea","millet");
    static final List<String> STAGES = List.of("生产管理", "采收记录", "品质检查", "包装入库", "出库运输", "补充说明");
    private final Products products;
    private final Events events;
    private final Favorites favorites;
    private final MarketCache cache;
    private final ApplicationEventPublisher publisher;
    private final Inbox inbox;

    public Catalog(Products products, Events events, Favorites favorites, MarketCache cache, ApplicationEventPublisher publisher, Inbox inbox) {
        this.inbox = inbox;
        this.products = products;
        this.events = events;
        this.favorites = favorites;
        this.cache = cache;
        this.publisher = publisher;
    }

    public record Card(Long id, String name, String category, String image, String origin, String spec,
                       BigDecimal price, String code, int stock, Long ownerId, String farm, boolean active) {
        static Card of(Product p) {
            return new Card(p.id,p.name,p.category,p.getImage(),p.origin,p.spec,p.getPrice(),p.code,
                p.stock,p.owner.id,p.owner.nickname,p.isAvailable());
        }
        boolean matches(String q) {
            return (name + origin + farm + category + code).toLowerCase(Locale.ROOT).contains(q);
        }
    }

    public record Step(String date, String stage, String detail, String author) {}
    public record Passport(Card product, List<Step> steps) {}

    public List<Card> search(String keyword, String category, Long farm) {
        String q = keyword.strip().toLowerCase(Locale.ROOT);
        Card[] all = cache.read("catalog", Card[].class, () -> products.findAllByOrderById().stream()
            .filter(Product::isAvailable).map(Card::of).toArray(Card[]::new));
        return Arrays.stream(all)
            .filter(card -> (farm == null || card.ownerId.equals(farm)) && card.matches(q))
            .filter(card -> category.isEmpty() || card.category.equals(category)).toList();
    }

    public Passport trace(String input) {
        String code = input.strip().toUpperCase(Locale.ROOT);
        require(code.matches("[A-Z0-9-]{4,32}"), "/trace", "请输入有效的批次溯源码。");
        return cache.read("trace:" + code, Passport.class, () -> {
            Product p = products.findByCode(code).orElseThrow(() -> new Problem("/trace", "未找到对应批次，请核对包装上的溯源码。"));
            List<Step> steps = events.findByProductIdOrderByEventDateAscIdAsc(p.id).stream()
                .map(e -> new Step(e.eventDate,e.stage,e.detail,e.author.nickname)).toList();
            return new Passport(Card.of(p), steps);
        });
    }

    public Product get(long id) { return products.findById(id).orElseThrow(Problem::missing); }

    public Product owned(long id, Account me) {
        Product p = get(id);
        if (!me.canManage(p.owner)) throw forbidden();
        return p;
    }

    public List<Product> mine(Account me) {
        return me.isAdmin() ? products.findAllByOrderById() : products.findByOwnerIdOrderByIdDesc(me.id);
    }

    public record Listing(String name, String category, String picture, String origin, String spec,
                          String description, BigDecimal price, int stock, String firstRecord, LocalDate date,
                          String firstStage) {}

    @Transactional
    public Product publish(Account farm, Listing form) {
        String back = "/manage/new";
        require(farm.enabled && "FARMER".equals(farm.role) && CATEGORIES.contains(form.category) && PICTURES.contains(form.picture),
            back, "请选择农户、分类和商品图片。");
        Product p = new Product();
        p.owner = farm;
        p.name = field(form.name,32,back);
        p.category = form.category;
        p.picture = form.picture;
        p.origin = field(form.origin,48,back);
        p.spec = field(form.spec,30,back);
        p.description = field(form.description,500,back);
        p.code = "HY-" + UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
        setOffer(p,form.price,form.stock,true,back);
        products.save(p);
        updateAlert(p);
        String firstStage = form.firstStage == null || form.firstStage.isBlank() ? "生产管理" : form.firstStage;
        append(p, farm, form.date,firstStage,form.firstRecord,back);
        return p;
    }

    @Transactional
    public void changeOffer(Account me, long id, BigDecimal price, int stock, boolean active, long version) {
        Product p = owned(id,me);
        require(p.version == version,"/manage/items/" + id,
            "商品信息或库存已变化，本次修改未保存。请核对最新库存后重新提交。");
        setOffer(p,price,stock,active,"/manage/items/" + id);
        updateAlert(p);
        publisher.publishEvent(new MarketCache.Changed());
    }

    @Transactional
    public void changeLimit(Account me, long id, int limit) {
        Product p = owned(id,me);
        require(limit>=0 && limit<=999999,"/manage/items/"+id,"预警值应为 0 至 999999 件。");
        p.lowStockLimit = limit;
        updateAlert(p);
    }

    private void updateAlert(Product p) {
        if (p.isLow()) publisher.publishEvent(Inbox.stock(p,p.stock));
        else inbox.clearStockAlert(p.id);
    }

    private void setOffer(Product p, BigDecimal price, int stock, boolean active, String back) {
        require(price != null && price.signum()>0 && price.scale()<=2 && price.compareTo(BigDecimal.valueOf(99999))<=0,
            back, "售价应为 0.01 至 99999 元，最多两位小数。");
        require(stock>=0 && stock<=999999,back,"库存应在 0 至 999999 之间。");
        p.priceCents = price.movePointRight(2).intValueExact();
        p.stock = stock;
        p.active = active;
    }

    @Transactional
    public void addStep(Account me, long id, LocalDate date, String stage, String detail) {
        append(owned(id,me),me,date,stage,detail,"/manage/items/" + id);
    }

    private void append(Product p, Account author, LocalDate date, String stage, String detail, String back) {
        require(date!=null && !date.isAfter(LocalDate.now()) && date.getYear()>=1900,back,"请填写有效日期，不能晚于今天。");
        require(stage != null && (STAGES.contains(stage) || TraceFlow.of(p).stages().contains(stage)),
            back,"请选择与该批次匹配的记录类型。");
        TraceEvent event = new TraceEvent();
        event.product = p;
        event.author = author;
        event.stage = stage;
        event.eventDate = date.toString();
        event.detail = field(detail,300,back);
        events.save(event);
        publisher.publishEvent(new MarketCache.Changed());
    }

    private static String field(String text, int max, String back) {
        require(text!=null && !text.isBlank() && text.length()<=max,back,"请填写完整信息，并检查内容长度。");
        return text.strip();
    }

    public boolean liked(long buyer, long product) {
        return favorites.findByBuyerIdAndProductId(buyer,product).isPresent();
    }

    @Transactional
    public boolean toggle(Account buyer, long product) {
        var old = favorites.findByBuyerIdAndProductId(buyer.id,product);
        if (old.isPresent()) {
            favorites.delete(old.get());
            return false;
        }
        Favorite f = new Favorite();
        f.buyer = buyer;
        f.product = get(product);
        favorites.save(f);
        return true;
    }

    public List<Card> favorites(Account buyer) {
        return favorites.findByBuyerIdOrderByIdDesc(buyer.id).stream().map(f -> Card.of(f.product)).toList();
    }
}
