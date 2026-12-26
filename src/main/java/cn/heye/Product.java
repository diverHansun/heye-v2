package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name = "products")
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Version
    long version;
    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id")
    Account owner;
    String name;
    String origin;
    String category;
    String picture;
    String spec;
    String description;
    int priceCents;
    int stock;
    String code;
    boolean active;
    int lowStockLimit = 10;

    public Long getId() { return id; }
    public long getVersion() { return version; }
    public Account getOwner() { return owner; }
    public String getName() { return name; }
    public String getOrigin() { return origin; }
    public String getCategory() { return category; }
    public String getPicture() { return picture; }
    public String getSpec() { return spec; }
    public String getDescription() { return description; }
    public int getPriceCents() { return priceCents; }
    public int getStock() { return stock; }
    public String getCode() { return code; }
    public boolean isActive() { return active; }
    public boolean isAvailable() { return active && owner.enabled; }
    public int getLowStockLimit() { return lowStockLimit; }
    public boolean isLow() { return active && stock <= lowStockLimit; }

    public java.math.BigDecimal getPrice() { return java.math.BigDecimal.valueOf(priceCents, 2); }
    public String getImage() { return "/img/" + picture + ".webp"; }
}
