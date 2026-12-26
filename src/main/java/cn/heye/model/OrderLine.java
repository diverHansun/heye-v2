package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "order_lines")
public class OrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "purchase_id")
    private Purchase purchase;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    private int quantity;
    private int unitCents;

    protected OrderLine() {}

    OrderLine(Purchase purchase, Product product, int quantity) {
        this.purchase = purchase;
        this.product = product;
        this.quantity = quantity;
        this.unitCents = product.getPriceCents();
    }

    public Purchase getPurchase() {
        return purchase;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getUnitCents() {
        return unitCents;
    }

    public java.math.BigDecimal getPrice() {
        return java.math.BigDecimal.valueOf(unitCents, 2);
    }
}
