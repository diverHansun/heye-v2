package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name = "favorites")
public class Favorite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "buyer_id")
    Account buyer;
    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    Product product;

    public Long getId() { return id; }
    public Account getBuyer() { return buyer; }
    public Product getProduct() { return product; }

}
