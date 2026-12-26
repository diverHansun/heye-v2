package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name="reviews")
public class Review {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    Long id;
    @OneToOne(optional=false) @JoinColumn(name="line_id",unique=true)
    OrderLine line;
    int rating;
    String content;
    String createdAt;
    boolean hidden;

    public Long getId() { return id; }
    public int getRating() { return rating; }
    public String getStars() { return "★".repeat(rating) + "☆".repeat(5-rating); }
    public String getContent() { return content; }
    public String getCreatedAt() { return createdAt; }
    public boolean isHidden() { return hidden; }
    public Product getProduct() { return line.product; }
    public String getAuthor() { return line.purchase.buyer.nickname; }
}
