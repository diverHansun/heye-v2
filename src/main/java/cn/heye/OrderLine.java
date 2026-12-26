package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name = "order_lines")
public class OrderLine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "purchase_id")
    Purchase purchase;
    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    Product product;
    int quantity;
    int unitCents;

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public int getQuantity() { return quantity; }
    public int getUnitCents() { return unitCents; }

    public java.math.BigDecimal getPrice() { return java.math.BigDecimal.valueOf(unitCents, 2); }
}
