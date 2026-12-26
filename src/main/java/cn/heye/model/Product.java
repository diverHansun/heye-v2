package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version private long version;

    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id")
    private Account owner;

    private String name;
    private String origin;
    private String category;
    private String picture;
    private String spec;
    private String description;
    private int priceCents;
    private int stock;
    private String code;
    private boolean active;
    private int lowStockLimit = 10;

    protected Product() {}

    public Product(
            Account owner,
            String name,
            String category,
            String picture,
            String origin,
            String spec,
            String description,
            String code) {
        this.owner = owner;
        this.name = name;
        this.category = category;
        this.picture = picture;
        this.origin = origin;
        this.spec = spec;
        this.description = description;
        this.code = code;
    }

    public void changeOffer(int priceCents, int stock, boolean active) {
        this.priceCents = priceCents;
        this.stock = stock;
        this.active = active;
    }

    public void restoreStock(int quantity) {
        stock += quantity;
    }

    public void setLowStockLimit(int limit) {
        lowStockLimit = limit;
    }

    public Long getId() {
        return id;
    }

    public long getVersion() {
        return version;
    }

    public Account getOwner() {
        return owner;
    }

    public String getName() {
        return name;
    }

    public String getOrigin() {
        return origin;
    }

    public String getCategory() {
        return category;
    }

    public String getPicture() {
        return picture;
    }

    public String getSpec() {
        return spec;
    }

    public String getDescription() {
        return description;
    }

    public int getPriceCents() {
        return priceCents;
    }

    public int getStock() {
        return stock;
    }

    public String getCode() {
        return code;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isAvailable() {
        return active && owner.isEnabled();
    }

    public int getLowStockLimit() {
        return lowStockLimit;
    }

    public boolean isLow() {
        return active && stock <= lowStockLimit;
    }

    public java.math.BigDecimal getPrice() {
        return java.math.BigDecimal.valueOf(priceCents, 2);
    }

    public String getImage() {
        return "/img/" + picture + ".webp";
    }
}
