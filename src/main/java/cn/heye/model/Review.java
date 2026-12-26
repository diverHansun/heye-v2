package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "reviews")
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "line_id", unique = true)
    private OrderLine line;

    private int rating;
    private String content;
    private String createdAt;
    private boolean hidden;

    protected Review() {}

    public Review(OrderLine line, int rating, String content, String createdAt) {
        this.line = line;
        this.rating = rating;
        this.content = content;
        this.createdAt = createdAt;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    public Long getId() {
        return id;
    }

    public int getRating() {
        return rating;
    }

    public String getStars() {
        return "★".repeat(rating) + "☆".repeat(5 - rating);
    }

    public String getContent() {
        return content;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public boolean isHidden() {
        return hidden;
    }

    public Product getProduct() {
        return line.getProduct();
    }

    public String getAuthor() {
        return line.getPurchase().getBuyer().getNickname();
    }
}
