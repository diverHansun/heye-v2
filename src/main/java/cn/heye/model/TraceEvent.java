package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "trace_events")
public class TraceEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    private String eventDate;
    private String stage;
    private String detail;

    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id")
    private Account author;

    protected TraceEvent() {}

    public TraceEvent(
            Product product, Account author, String stage, String eventDate, String detail) {
        this.product = product;
        this.author = author;
        this.stage = stage;
        this.eventDate = eventDate;
        this.detail = detail;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public String getEventDate() {
        return eventDate;
    }

    public String getStage() {
        return stage;
    }

    public String getDetail() {
        return detail;
    }

    public Account getAuthor() {
        return author;
    }
}
