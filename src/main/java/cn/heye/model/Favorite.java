package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "favorites")
public class Favorite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "buyer_id")
    private Account buyer;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    protected Favorite() {}

    public Favorite(Account buyer, Product product) {
        this.buyer = buyer;
        this.product = product;
    }

    public Long getId() {
        return id;
    }

    public Account getBuyer() {
        return buyer;
    }

    public Product getProduct() {
        return product;
    }
}
